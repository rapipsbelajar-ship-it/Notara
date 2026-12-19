package com.notara.app.guard

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.notara.app.CrashReporter

/**
 * v2.1: layanan Aksesibilitas Notara ("Notara: fokus & pemblokir").
 *
 * - Selama timer fokus berjalan: aplikasi yang dipilih langsung ditutup (kembali ke
 *   layar utama) dan muncul layar "Lagi fokus".
 * - Bila pemblokir menyala: kolom alamat browser dan kolom pencarian (browser, Google,
 *   YouTube) dicek terhadap daftar blokir; aplikasi yang dipilih selalu ditutup.
 *
 * Semua dicek di HP. Tidak ada yang dicatat atau dikirim selain jumlah blokir.
 * Pengguna tetap bisa mematikan layanan ini dari Pengaturan HP › Aksesibilitas.
 */
class GuardService : AccessibilityService() {

    private var browsers: Set<String> = emptySet()
    private var lastUrlCheck = 0L
    private var lastAction = 0L
    private var lastActionPkg = ""

    override fun onServiceConnected() {
        super.onServiceConnected()
        browsers = loadBrowsers()
        CrashReporter.log(this, "Layanan fokus & pemblokir aktif (${browsers.size} browser)")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName || pkg in IgnoredPackages) return
        try {
            handle(event, pkg)
        } catch (e: Exception) {
            // Satu kejadian aneh tidak boleh mematikan layanan.
            CrashReporter.logError(this, "Layanan pemblokir: kejadian gagal dicek", e)
        }
    }

    private fun handle(event: AccessibilityEvent, pkg: String) {
        val type = event.eventType
        val now = SystemClock.uptimeMillis()
        // Jangan memicu berulang saat layar blokir sedang dibuka.
        if (now - lastAction < 1_500 && pkg == lastActionPkg) return

        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (GuardPrefs.focusActive(this) && pkg in GuardPrefs.focusApps(this)) {
                act(pkg, GuardActivity.MODE_FOCUS, home = true)
                return
            }
        }
        if (!GuardPrefs.blockerOn(this)) return
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && pkg in GuardPrefs.blockedApps(this)) {
            act(pkg, GuardActivity.MODE_BLOCKED_APP, home = true)
            return
        }
        val isBrowser = pkg in browsers || pkg in KnownBrowsers
        if (!isBrowser && pkg !in SearchApps) return
        val matcher = BlockList.matcher(this)
        when (type) {
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> {
                val text = event.text?.joinToString(" ")
                if (matcher.isBlockedText(text)) act(pkg, GuardActivity.MODE_BLOCKED_PAGE, home = false)
            }
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                if (!isBrowser) return
                if (type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED && now - lastUrlCheck < 400) return
                lastUrlCheck = now
                val url = readUrlBar(pkg) ?: return
                if (matcher.isBlockedText(url)) act(pkg, GuardActivity.MODE_BLOCKED_PAGE, home = false)
            }
        }
    }

    /** Baca isi kolom alamat browser (id yang dikenal dulu, lalu cari kolom bernama url/alamat). */
    private fun readUrlBar(pkg: String): String? {
        val root = rootInActiveWindow ?: return null
        try {
            val ids = (UrlBarIds[pkg].orEmpty() + GenericUrlIds.map { "$pkg:id/$it" }).distinct()
            for (id in ids) {
                val nodes = runCatching { root.findAccessibilityNodeInfosByViewId(id) }.getOrNull().orEmpty()
                val text = nodes.firstNotNullOfOrNull { it.text?.toString()?.takeIf { t -> t.isNotBlank() } }
                if (text != null) return text
            }
            // Cadangan: telusuri sedikit pohon tampilan untuk kolom yang namanya berbau alamat.
            return findUrlLike(root, 0, IntArray(1))
        } finally {
            @Suppress("DEPRECATION")
            runCatching { root.recycle() }
        }
    }

    private fun findUrlLike(node: AccessibilityNodeInfo, depth: Int, visited: IntArray): String? {
        if (depth > 12 || visited[0] > 250) return null
        visited[0]++
        val id = node.viewIdResourceName?.lowercase()
        if (id != null && UrlHints.any { id.contains(it) }) {
            node.text?.toString()?.takeIf { it.isNotBlank() }?.let { return it }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findUrlLike(child, depth + 1, visited)
            if (found != null) return found
        }
        return null
    }

    private fun act(pkg: String, mode: String, home: Boolean) {
        lastAction = SystemClock.uptimeMillis()
        lastActionPkg = pkg
        if (mode != GuardActivity.MODE_FOCUS) GuardPrefs.recordBlocked(this)
        // Halaman: kembali dulu (keluar dari halaman/hasil cari), lalu layar Notara menutupinya.
        performGlobalAction(if (home) GLOBAL_ACTION_HOME else GLOBAL_ACTION_BACK)
        val label = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)
        GuardActivity.launch(this, mode, appLabel = label)
    }

    private fun loadBrowsers(): Set<String> = runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
        val flags = PackageManager.MATCH_ALL
        @Suppress("DEPRECATION")
        packageManager.queryIntentActivities(intent, flags).map { it.activityInfo.packageName }.toSet()
    }.getOrDefault(emptySet()) - packageName

    override fun onInterrupt() {}

    companion object {
        /** True bila layanan ini dinyalakan di Pengaturan HP › Aksesibilitas. */
        fun isEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            val component = ComponentName(context, GuardService::class.java)
            val full = component.flattenToString()
            val short = component.flattenToShortString()
            return enabled.split(':').any { it.equals(full, true) || it.equals(short, true) }
        }

        fun settingsIntent(): Intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        private val IgnoredPackages = setOf("com.android.systemui", "android")

        val KnownBrowsers = setOf(
            "com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary",
            "com.brave.browser", "com.microsoft.emmx", "com.kiwibrowser.browser", "com.vivaldi.browser",
            "com.opera.browser", "com.opera.mini.native", "com.opera.gx", "org.mozilla.firefox",
            "org.mozilla.firefox_beta", "org.mozilla.focus", "com.sec.android.app.sbrowser",
            "com.UCMobile.intl", "com.uc.browser.en", "com.mi.globalbrowser", "com.android.browser",
            "com.duckduckgo.mobile.android", "com.yandex.browser", "com.heytap.browser",
            "com.coloros.browser", "com.transsion.phoenix", "com.hihonor.baidu.browser",
            "com.huawei.browser", "com.vivo.browser", "com.cloudmosa.puffinFree"
        )

        /** Aplikasi pencarian yang kolom cari-nya ikut dicek. */
        val SearchApps = setOf("com.google.android.googlequicksearchbox", "com.google.android.youtube")

        private val UrlBarIds: Map<String, List<String>> = mapOf(
            "com.android.chrome" to listOf("com.android.chrome:id/url_bar"),
            "com.chrome.beta" to listOf("com.chrome.beta:id/url_bar"),
            "com.brave.browser" to listOf("com.brave.browser:id/url_bar"),
            "com.microsoft.emmx" to listOf("com.microsoft.emmx:id/url_bar"),
            "com.kiwibrowser.browser" to listOf("com.kiwibrowser.browser:id/url_bar"),
            "com.vivaldi.browser" to listOf("com.vivaldi.browser:id/url_bar"),
            "com.opera.browser" to listOf("com.opera.browser:id/url_field"),
            "com.opera.mini.native" to listOf("com.opera.mini.native:id/url_field"),
            "org.mozilla.firefox" to listOf("org.mozilla.firefox:id/mozac_browser_toolbar_url_view", "org.mozilla.firefox:id/url_bar_title"),
            "org.mozilla.focus" to listOf("org.mozilla.focus:id/mozac_browser_toolbar_url_view", "org.mozilla.focus:id/display_url"),
            "com.sec.android.app.sbrowser" to listOf("com.sec.android.app.sbrowser:id/location_bar_edit_text"),
            "com.mi.globalbrowser" to listOf("com.mi.globalbrowser:id/url"),
            "com.android.browser" to listOf("com.android.browser:id/url"),
            "com.duckduckgo.mobile.android" to listOf("com.duckduckgo.mobile.android:id/omnibarTextInput"),
            "com.yandex.browser" to listOf("com.yandex.browser:id/bro_omnibar_address_title_text")
        )

        private val GenericUrlIds = listOf("url_bar", "url_field", "url", "address_bar", "search_box_text")
        private val UrlHints = listOf("url", "address", "omnibox", "omnibar", "location_bar")
    }
}
