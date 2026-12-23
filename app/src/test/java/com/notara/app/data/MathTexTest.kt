package com.notara.app.data

import com.notara.app.data.MathNode.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MathTexTest {
    private fun show(n: MathNode): String = when (n) {
        is MathNode.Row -> n.items.joinToString("") { show(it) }
        is MathNode.Sym -> n.text
        is MathNode.Frac -> "(${show(n.top)}/${show(n.bottom)})"
        is MathNode.Root -> "√${n.index?.let { "[${show(it)}]" }.orEmpty()}(${show(n.body)})"
        is MathNode.Script -> show(n.base) + (n.sub?.let { "_{${show(it)}}" } ?: "") + (n.sup?.let { "^{${show(it)}}" } ?: "")
        is MathNode.Fence -> "<${n.open}${show(n.body)}${n.close}>"
        is MathNode.Accent -> "${show(n.body)}${n.mark}"
        is MathNode.Grid -> n.rows.joinToString(";") { r -> r.joinToString(",") { show(it) } }
        is MathNode.Space -> " "
    }

    @Test
    fun schoolFormulas() {
        fun ok(tex: String, want: String) {
            val r = MathTex.parse(tex)
            assertEquals(want, show(r.node))
            assertFalse(tex, r.broken)
            assertTrue(tex, r.unknown.isEmpty())
        }
        ok("x = \\frac{-b \\pm \\sqrt{b^2-4ac}}{2a}", "x=(−b±√(b^{2}−4ac)/2a)")
        ok("\\int_0^\\infty e^{-x^2} dx", "∫_{0}^{∞}e^{−x^{2}}dx")
        ok("\\sum_{i=1}^{n} i = \\frac{n(n+1)}{2}", "∑_{i=1}^{n}i=(n(n+1)/2)")
        ok("\\lim_{x \\to 0} \\frac{\\sin x}{x} = 1", "lim_{x→0}(sinx/x)=1")
        ok("\\begin{pmatrix} 1 & 2 \\\\ 3 & 4 \\end{pmatrix}", "<(1,2;3,4)>")
        ok("f(x)=\\begin{cases} x & \\text{jika } x>0 \\\\ -x & \\text{lainnya} \\end{cases}", "f(x)=<{x,jika x>0;−x,lainnya>")
        ok("\\sqrt[3]{27} = 3,5", "√[3](27)=3,5")
        ok("\\left( \\frac12 \\right)^2", "<((1/2))>^{2}")
        ok("f''(x) + \\vec{v}", "f^{′′}(x)+v→")
        ok("$2H_2 + O_2 \\rightarrow 2H_2O$", "2H_{2}+O_{2}→2H_{2}O")
    }

    @Test
    fun spacingKindsAndUnknown() {
        val r = MathTex.parse("a \\zzz b")
        assertEquals(listOf("zzz"), r.unknown)
        assertEquals(Kind.BIN, (MathTex.parse("a+b").node.items[1] as MathNode.Sym).kind)
        assertTrue(MathTex.parse("\\frac{1}{").broken)
        assertTrue(MathTex.parse("a}b").broken)
    }

    @Test
    fun neverHangsOrCrashes() {
        val rnd = Random(9)
        val bits = listOf("\\frac", "{", "}", "^", "_", "\\sqrt", "[", "]", "\\left(", "\\right)", "\\begin{matrix}", "\\end{matrix}", "&", "\\\\", "x", "1", "\\", "'", " ", "\\text{a", "\\sum")
        repeat(20_000) { MathTex.parse(List(rnd.nextInt(12)) { bits[rnd.nextInt(bits.size)] }.joinToString("")) }
    }
}
