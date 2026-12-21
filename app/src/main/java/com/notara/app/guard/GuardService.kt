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
import com.notara.app.data.BlockMatcher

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
    private var lastScreenCheck = 0L
    private var browsersLoadedAt = 0L
    private val adultCache = HashMap<String, java.util.Optional<BlockMatcher.Hit>>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        browsers = loadBrowsers()
        browsersLoadedAt = SystemClock.uptimeMillis()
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
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (pkg in GuardPrefs.blockedApps(this)) {
                act(pkg, GuardActivity.MODE_BLOCKED_APP, home = true, reason = "aplikasi ini ada di daftar yang kamu kunci")
                return
            }
            // v2.4: aplikasi yang jelas aplikasi dewasa (dari nama paket / namanya) selalu ditutup.
            adultApp(pkg)?.let { hit ->
                act(pkg, GuardActivity.MODE_BLOCKED_APP, home = true, reason = hit.describe())
                return
            }
        }
        if (now - browsersLoadedAt > 10 * 60_000L) {
            browsers = loadBrowsers()
            browsersLoadedAt = now
        }
        val isBrowser = pkg in browsers || pkg in KnownBrowsers
        val matcher = BlockList.matcher(this)
        when (type) {
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> {
                // v2.4: kolom cari di aplikasi apa pun (X, TikTok, Telegram, Instagram, dll.), bukan hanya browser.
                val searchy = isBrowser || pkg in SearchApps || pkg in ContentApps || isSearchField(event)
                if (!searchy) return
                val text = event.text?.joinToString(" ")
                matcher.textHit(text)?.let { act(pkg, GuardActivity.MODE_BLOCKED_PAGE, home = false, reason = it.describe() + " di kolom cari") }
            }
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                if (isBrowser && (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || now - lastUrlCheck >= 400)) {
                    lastUrlCheck = now
                    val url = readUrlBar(pkg)
                    if (url != null) matcher.textHit(url)?.let {
                        act(pkg, GuardActivity.MODE_BLOCKED_PAGE, home = false, reason = it.describe())
                        return
                    }
                }
                if (!GuardPrefs.screenScan(this)) return
                // v2.4: baca teks di layar (judul halaman, hasil cari, nama kanal/grup) dengan jeda.
                val known = isBrowser || pkg in ContentApps || pkg in SearchApps
                val gap = if (known) 1_200L else 3_000L
                if (type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED && now - lastScreenCheck < gap) return
                lastScreenCheck = now
                val texts = collectScreen(onlyWebViews = !known) ?: return
                matcher.screenHit(texts)?.let { act(pkg, GuardActivity.MODE_BLOCKED_PAGE, home = false, reason = it.describe()) }
            }
        }
    }

    /** v2.4: hasil cek aplikasi dewasa per paket (disimpan agar tidak dicek berulang). */
    private fun adultApp(pkg: String): BlockMatcher.Hit? {
        adultCache[pkg]?.let { return it.orElse(null) }
        val label = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        }.getOrNull()
        val hit = BlockList.matcher(this).appHit(pkg, label)
        if (adultCache.size > 300) adultCache.clear()
        adultCache[pkg] = java.util.Optional.ofNullable(hit)
        return hit
    }

    /** True bila sumber kejadian ketik adalah kolom cari / kolom alamat. */
    private fun isSearchField(event: AccessibilityEvent): Boolean {
        val node = runCatching { event.source }.getOrNull() ?: return false
        return try {
            val id = node.viewIdResourceName?.lowercase().orEmpty()
            val hint = (if (android.os.Build.VERSION.SDK_INT >= 26) node.hintText?.toString() else null).orEmpty().lowercase()
            val cls = node.className?.toString().orEmpty()
            SearchHints.any { id.contains(it) || hint.contains(it) } ||
                (cls.contains("SearchView") || cls.contains("SearchAutoComplete"))
        } finally {
            @Suppress("DEPRECATION")
            runCatching { node.recycle() }
        }
    }

    /**
     * Kumpulkan teks yang tampil di jendela aktif (dibatasi jumlah simpul supaya ringan).
     * [onlyWebViews] = untuk aplikasi yang tidak dikenal: hanya isi halaman web di dalamnya.
     */
    private fun collectScreen(onlyWebViews: Boolean): List<CharSequence>? {
        val root = rootInActiveWindow ?: return null
        val out = ArrayList<CharSequence>(64)
        try {
            walk(root, 0, IntArray(1), out, insideWeb = !onlyWebViews)
        } finally {
            @Suppress("DEPRECATION")
            runCatching { root.recycle() }
        }
        return out.takeIf { it.isNotEmpty() }
    }

    private fun walk(node: AccessibilityNodeInfo, depth: Int, visited: IntArray, out: MutableList<CharSequence>, insideWeb: Boolean) {
        if (depth > 40 || visited[0] > MAX_NODES || out.size > 160) return
        visited[0]++
        val web = insideWeb || node.className?.toString()?.contains("WebView") == true
        if (web) {
            node.text?.takeIf { it.isNotBlank() }?.let { out += it }
            node.contentDescription?.takeIf { it.isNotBlank() && it.length < 300 }?.let { out += it }
        }
        for (i in 0 until node.childCount) {
            val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
            try {
                walk(child, depth + 1, visited, out, web)
            } finally {
                @Suppress("DEPRECATION")
                runCatching { child.recycle() }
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

    private fun act(pkg: String, mode: String, home: Boolean, reason: String = "") {
        lastAction = SystemClock.uptimeMillis()
        lastActionPkg = pkg
        val label = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)
        if (mode != GuardActivity.MODE_FOCUS) GuardPrefs.recordBlocked(this, label, reason)
        // Halaman: kembali dulu (keluar dari halaman/hasil cari), lalu layar Notara menutupinya.
        performGlobalAction(if (home) GLOBAL_ACTION_HOME else GLOBAL_ACTION_BACK)
        GuardActivity.launch(this, mode, appLabel = label, reason = reason)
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
        val SearchApps = setOf(
            "com.google.android.googlequicksearchbox", "com.google.android.youtube", "com.google.android.apps.youtube.music",
            "com.microsoft.bing", "com.google.android.apps.searchlite", "com.pinterest"
        )

        /**
         * v2.4: aplikasi sosial/konten yang sering jadi jalan pintas (browser di dalam aplikasi,
         * kanal/grup, pencarian). Kolom cari dan isi layarnya ikut dicek.
         */
        val ContentApps = setOf(
            "org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus", "org.thunderdog.challegram",
            "tw.nekomimi.nekogram", "com.twitter.android", "com.reddit.frontpage", "com.instagram.android",
            "com.instagram.lite", "com.facebook.katana", "com.facebook.lite", "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill", "com.zhiliaoapp.musically.go", "com.discord", "com.tumblr", "com.snapchat.android",
            "jp.naver.line.android", "sg.bigo.live", "com.michatapp.im", "com.p1.mobile.putong", "com.litmatchapp",
            "tv.danmaku.bili", "com.bstar.intl", "video.like", "com.kwai.bulldog", "com.kwai.video", "com.snackvideo",
            "com.lemon.lvoverseas", "com.vk.android", "com.vkontakte.android", "com.bsky.app", "org.joinmastodon.android",
            "com.quora.android", "com.whisper.app", "com.imgur.mobile", "com.lazyswipe", "com.opera.app.news",
            "com.mi.globalbrowser.mini", "com.vivo.browser", "com.yandex.searchapp", "com.yandex.browser"
        )

        private val SearchHints = listOf("search", "query", "url", "omnibox", "omnibar", "cari", "telusuri", "find")
        private const val MAX_NODES = 700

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
