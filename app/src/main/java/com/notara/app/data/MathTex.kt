package com.notara.app.data

/** Potongan rumus. Bentuknya dihitung dan digambar MathPainter. */
sealed interface MathNode {
    enum class Kind { VAR, NUM, BIN, REL, PUNCT, OPEN, CLOSE, TEXT, FN, BIG, ORD }

    data class Row(val items: List<MathNode>) : MathNode
    data class Sym(val text: String, val kind: Kind, val bold: Boolean = false, val limits: Boolean = false) : MathNode
    data class Frac(val top: MathNode, val bottom: MathNode, val line: Boolean = true) : MathNode
    data class Root(val body: MathNode, val index: MathNode?) : MathNode
    data class Script(val base: MathNode, val sup: MathNode?, val sub: MathNode?) : MathNode
    data class Fence(val open: String, val body: MathNode, val close: String) : MathNode
    data class Accent(val mark: String, val body: MathNode) : MathNode
    data class Grid(val rows: List<List<MathNode>>, val left: Boolean) : MathNode
    /** Sela dalam seperdelapan belas em. */
    data class Space(val mu: Int) : MathNode
}

/**
 * v3.0: pembaca rumus LaTeX buatan sendiri, untuk bagian yang dipakai di sekolah dan kuliah awal:
 * pecahan, akar, pangkat dan indeks, huruf Yunani, limit, jumlah, integral, matriks, dan sistem persamaan.
 * Perintah yang tidak dikenal tidak membuat rumus gagal; namanya ditampilkan dan dicatat di [Result.unknown].
 */
object MathTex {
    class Result(val node: MathNode.Row, val unknown: List<String>, val broken: Boolean)

    private val greek = mapOf(
        "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ", "epsilon" to "ϵ", "varepsilon" to "ε", "zeta" to "ζ", "eta" to "η",
        "theta" to "θ", "vartheta" to "ϑ", "iota" to "ι", "kappa" to "κ", "lambda" to "λ", "mu" to "μ", "nu" to "ν", "xi" to "ξ", "pi" to "π",
        "rho" to "ρ", "sigma" to "σ", "tau" to "τ", "upsilon" to "υ", "phi" to "ϕ", "varphi" to "φ", "chi" to "χ", "psi" to "ψ", "omega" to "ω"
    )
    private val upper = mapOf(
        "Gamma" to "Γ", "Delta" to "Δ", "Theta" to "Θ", "Lambda" to "Λ", "Xi" to "Ξ", "Pi" to "Π", "Sigma" to "Σ", "Phi" to "Φ", "Psi" to "Ψ", "Omega" to "Ω",
        "infty" to "∞", "partial" to "∂", "nabla" to "∇", "forall" to "∀", "exists" to "∃", "emptyset" to "∅", "varnothing" to "∅", "hbar" to "ℏ", "ell" to "ℓ",
        "angle" to "∠", "triangle" to "△", "circ" to "∘", "degree" to "°", "prime" to "′", "ldots" to "…", "dots" to "…", "cdots" to "⋯", "vdots" to "⋮",
        "therefore" to "∴", "because" to "∵", "Re" to "ℜ", "Im" to "ℑ", "square" to "□"
    )
    private val binary = mapOf(
        "times" to "×", "div" to "÷", "pm" to "±", "mp" to "∓", "cdot" to "⋅", "ast" to "∗", "star" to "⋆", "cup" to "∪", "cap" to "∩", "setminus" to "∖",
        "wedge" to "∧", "land" to "∧", "vee" to "∨", "lor" to "∨", "oplus" to "⊕", "otimes" to "⊗", "bullet" to "∙"
    )
    private val relation = mapOf(
        "le" to "≤", "leq" to "≤", "ge" to "≥", "geq" to "≥", "ne" to "≠", "neq" to "≠", "approx" to "≈", "equiv" to "≡", "sim" to "∼", "simeq" to "≃", "cong" to "≅",
        "propto" to "∝", "in" to "∈", "notin" to "∉", "ni" to "∋", "subset" to "⊂", "subseteq" to "⊆", "supset" to "⊃", "supseteq" to "⊇", "to" to "→", "rightarrow" to "→",
        "leftarrow" to "←", "Rightarrow" to "⇒", "Leftarrow" to "⇐", "leftrightarrow" to "↔", "Leftrightarrow" to "⇔", "iff" to "⇔", "implies" to "⇒", "mapsto" to "↦",
        "perp" to "⊥", "parallel" to "∥", "mid" to "∣", "ll" to "≪", "gg" to "≫", "rightleftharpoons" to "⇌", "uparrow" to "↑", "downarrow" to "↓", "longrightarrow" to "⟶"
    )
    private val big = mapOf(
        "sum" to "∑", "prod" to "∏", "coprod" to "∐", "int" to "∫", "iint" to "∬", "iiint" to "∭", "oint" to "∮", "bigcup" to "⋃", "bigcap" to "⋂"
    )
    private val functions = setOf(
        "sin", "cos", "tan", "cot", "sec", "csc", "arcsin", "arccos", "arctan", "sinh", "cosh", "tanh", "log", "ln", "lg", "exp", "det", "dim", "ker", "deg", "gcd", "arg", "mod"
    )
    private val limits = setOf("lim", "max", "min", "sup", "inf", "limsup", "liminf")
    private val spaces = mapOf("," to 3, ":" to 4, ";" to 5, "!" to -3, " " to 5, "quad" to 18, "qquad" to 36)
    private val accents = mapOf("bar" to "¯", "overline" to "‾", "hat" to "ˆ", "widehat" to "ˆ", "vec" to "→", "overrightarrow" to "→", "dot" to "˙", "ddot" to "¨", "tilde" to "˜", "underline" to "_")
    private val fences = mapOf(
        "{" to "{", "}" to "}", "lbrace" to "{", "rbrace" to "}", "langle" to "⟨", "rangle" to "⟩", "|" to "‖", "vert" to "|", "Vert" to "‖",
        "lfloor" to "⌊", "rfloor" to "⌋", "lceil" to "⌈", "rceil" to "⌉"
    )
    private val matrices = mapOf("matrix" to ("" to ""), "pmatrix" to ("(" to ")"), "bmatrix" to ("[" to "]"), "vmatrix" to ("|" to "|"), "Bmatrix" to ("{" to "}"), "cases" to ("{" to ""), "aligned" to ("" to ""), "array" to ("" to ""))

    fun parse(source: String): Result = Reader(source.trim().trim('$')).run {
        val row = row { false }
        Result(row, unknown.distinct(), broken || at < s.length)
    }

    private class Reader(val s: String) {
        var at = 0
        var broken = false
        val unknown = ArrayList<String>()
        private var bold = false

        private fun peek(): Char = if (at < s.length) s[at] else '\u0000'
        private fun skip() { while (at < s.length && s[at].isWhitespace()) at++ }
        private fun command(): String {
            at++
            if (at >= s.length) { broken = true; return "" }
            if (!s[at].isLetter()) return s[at++].toString()
            val from = at
            while (at < s.length && s[at].isLetter()) at++
            return s.substring(from, at)
        }
        private fun ahead(): String { val keep = at; return (if (peek() == '\\') command() else "").also { at = keep } }

        /** Baca sampai [stop], '}' penutup, atau habis. */
        fun row(stop: () -> Boolean): MathNode.Row {
            val out = ArrayList<MathNode>()
            while (true) {
                skip()
                if (at >= s.length || peek() == '}' || stop()) break
                if (peek() == '&' || ahead() == "\\") break
                val c = peek()
                if (c == '^' || c == '_' || c == '\'') { out += script(out.removeLastOrNull() ?: MathNode.Row(emptyList())); continue }
                out += atom() ?: continue
            }
            return MathNode.Row(out)
        }

        private fun script(base: MathNode): MathNode {
            var sup: MathNode? = null
            var sub: MathNode? = null
            while (true) {
                skip()
                when (peek()) {
                    '^' -> { at++; val a = argument(); sup = if (sup == null) a else MathNode.Row(listOf(sup, a)) }
                    '_' -> { at++; sub = argument() }
                    '\'' -> { var n = 0; while (peek() == '\'') { n++; at++ }; val p = MathNode.Sym("′".repeat(n), MathNode.Kind.ORD); sup = if (sup == null) p else MathNode.Row(listOf(p, sup)) }
                    else -> return MathNode.Script(base, sup, sub)
                }
            }
        }

        private fun argument(): MathNode {
            skip()
            if (peek() == '{') return group()
            if (at >= s.length) { broken = true; return MathNode.Row(emptyList()) }
            // Seperti LaTeX: tanpa kurung kurawal, hanya satu angka yang diambil (\frac12 = setengah).
            if (peek().isDigit()) return sym(s[at++].toString(), MathNode.Kind.NUM)
            return atom() ?: MathNode.Row(emptyList())
        }

        private fun group(): MathNode.Row {
            at++
            val r = row { false }
            if (peek() == '}') at++ else broken = true
            return r
        }

        private fun raw(): String {
            skip()
            if (peek() != '{') return ""
            val from = ++at
            var depth = 1
            while (at < s.length) { if (s[at] == '{') depth++; if (s[at] == '}' && --depth == 0) break; at++ }
            val t = s.substring(from, at.coerceAtMost(s.length))
            if (at < s.length) at++ else broken = true
            return t
        }

        private fun fence(): String {
            skip()
            if (at >= s.length) { broken = true; return "" }
            if (peek() == '\\') { val n = command(); return fences[n] ?: "" }
            return s[at++].toString().let { if (it == ".") "" else it }
        }

        private fun sym(t: String, k: MathNode.Kind, limits: Boolean = false) = MathNode.Sym(t, k, bold, limits)

        private fun atom(): MathNode? {
            val c = peek()
            if (c == '{') return group()
            if (c != '\\') {
                at++
                // Pasangan karakter pelengkap (emoji) dijaga utuh.
                if (c.isHighSurrogate() && at < s.length) return sym("$c${s[at++]}", MathNode.Kind.ORD)
                return when {
                    c.isDigit() -> { val from = at - 1; while (at < s.length && (s[at].isDigit() || (s[at] in ".," && at + 1 < s.length && s[at + 1].isDigit()))) at++; sym(s.substring(from, at), MathNode.Kind.NUM) }
                    c.isLetter() -> sym(c.toString(), MathNode.Kind.VAR)
                    c == '-' -> sym("−", MathNode.Kind.BIN)
                    c == '*' -> sym("∗", MathNode.Kind.BIN)
                    c in "+" -> sym("+", MathNode.Kind.BIN)
                    c in "=<>:≤≥≠≈→" -> sym(c.toString(), MathNode.Kind.REL)
                    c in ",;" -> sym(c.toString(), MathNode.Kind.PUNCT)
                    c in "([" -> sym(c.toString(), MathNode.Kind.OPEN)
                    c in ")]" -> sym(c.toString(), MathNode.Kind.CLOSE)
                    c == '~' -> MathNode.Space(5)
                    else -> sym(c.toString(), MathNode.Kind.ORD)
                }
            }
            val name = command()
            greek[name]?.let { return sym(it, MathNode.Kind.VAR) }
            upper[name]?.let { return sym(it, MathNode.Kind.ORD) }
            binary[name]?.let { return sym(it, MathNode.Kind.BIN) }
            relation[name]?.let { return sym(it, MathNode.Kind.REL) }
            big[name]?.let { return sym(it, MathNode.Kind.BIG, limits = !it.contains(Regex("[∫∬∭∮]"))) }
            if (name in functions) return sym(name, MathNode.Kind.FN)
            if (name in limits) return sym(name, MathNode.Kind.FN, limits = true)
            spaces[name]?.let { return MathNode.Space(it) }
            accents[name]?.let { return MathNode.Accent(it, argument()) }
            return when (name) {
                "frac", "dfrac", "tfrac", "cfrac" -> { val a = argument(); MathNode.Frac(a, argument()) }
                "binom" -> { val a = argument(); MathNode.Fence("(", MathNode.Frac(a, argument(), line = false), ")") }
                "sqrt" -> {
                    skip()
                    var index: MathNode? = null
                    if (peek() == '[') { at++; index = row { peek() == ']' }; if (peek() == ']') at++ else broken = true }
                    MathNode.Root(argument(), index)
                }
                "left" -> {
                    val open = fence()
                    val body = row { ahead() == "right" }
                    if (ahead() == "right") { command(); MathNode.Fence(open, body, fence()) } else { broken = true; MathNode.Fence(open, body, "") }
                }
                "right" -> { broken = true; fence(); null }
                "text", "mathrm", "textrm", "operatorname", "mbox" -> sym(raw(), MathNode.Kind.TEXT)
                "mathbf", "textbf", "boldsymbol" -> { val was = bold; bold = true; argument().also { bold = was } }
                "mathbb" -> sym(raw().map { "ℕℤℚℝℂℙ".getOrNull("NZQRCP".indexOf(it)) ?: it }.joinToString(""), MathNode.Kind.ORD)
                "displaystyle", "textstyle", "limits", "nolimits", "big", "Big", "bigg", "Bigg" -> null
                "begin" -> matrix(raw())
                "end" -> { broken = true; raw(); null }
                "%", "$", "#", "&", "_" -> sym(name, MathNode.Kind.ORD)
                "" -> null
                else -> fences[name]?.let { sym(it, if (name in setOf("}", "rbrace", "rangle", "rfloor", "rceil")) MathNode.Kind.CLOSE else MathNode.Kind.OPEN) }
                    ?: run { unknown += name; sym("\\$name", MathNode.Kind.TEXT) }
            }
        }

        private fun matrix(name: String): MathNode {
            val kind = name.trimEnd('*')
            if (kind == "array") raw()
            val rows = ArrayList<ArrayList<MathNode>>().apply { add(ArrayList()) }
            while (true) {
                rows.last() += row { ahead() == "end" }
                skip()
                when {
                    peek() == '&' -> at++
                    ahead() == "\\" -> { command(); rows += ArrayList<MathNode>() }
                    ahead() == "end" -> { command(); raw(); break }
                    else -> { broken = true; if (peek() == '}') at++ else break }
                }
                if (at >= s.length) { broken = true; break }
            }
            // "\\" di akhir baris terakhir tidak membuat baris kosong.
            if (rows.size > 1 && rows.last().all { it is MathNode.Row && it.items.isEmpty() }) rows.removeAt(rows.size - 1)
            val n = rows.maxOf { it.size }
            val grid = MathNode.Grid(rows.map { r -> r + List(n - r.size) { MathNode.Row(emptyList()) } }, left = kind == "cases" || kind == "aligned")
            val (open, close) = matrices[kind] ?: ("" to "").also { unknown += name }
            return if (open.isEmpty() && close.isEmpty()) grid else MathNode.Fence(open, grid, close)
        }
    }
}
