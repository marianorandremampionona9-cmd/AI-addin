package mg.madagestion.domain.closing

import java.math.BigDecimal
import mg.madagestion.domain.accounting.LineInput
import org.junit.Assert.assertEquals
import org.junit.Test

class ClosingMathTest {
    private fun b(id: String, cls: Char, debit: Long, credit: Long) =
        ClosingBalance(id, cls, BigDecimal(debit), BigDecimal(credit))

    private fun sameAmount(expected: Long, actual: BigDecimal) = assertEquals(0, BigDecimal(expected).compareTo(actual))

    private fun assertBalanced(lines: List<LineInput>) {
        val d = lines.fold(BigDecimal.ZERO) { acc, l -> acc.add(l.debit) }
        val c = lines.fold(BigDecimal.ZERO) { acc, l -> acc.add(l.credit) }
        assertEquals(0, d.compareTo(c))
    }

    @Test fun profitGoesToProfitAccount() {
        val lines = ClosingMath.lines(listOf(b("707", '7', 0, 1000), b("607", '6', 600, 0)), "P", "L", "x")
        assertEquals(3, lines.size)
        sameAmount(1000, lines.first { it.accountId == "707" }.debit)
        sameAmount(600, lines.first { it.accountId == "607" }.credit)
        sameAmount(400, lines.first { it.accountId == "P" }.credit)
        assertBalanced(lines)
    }

    @Test fun lossGoesToLossAccount() {
        val lines = ClosingMath.lines(listOf(b("707", '7', 0, 300), b("607", '6', 500, 0)), "P", "L", "x")
        sameAmount(200, lines.first { it.accountId == "L" }.debit)
        assertBalanced(lines)
    }

    @Test fun balanceSheetAccountsAreIgnoredAndZeroNetSkipped() {
        val lines = ClosingMath.lines(
            listOf(b("512", '5', 900, 0), b("707", '7', 100, 100), b("607", '6', 50, 0)), "P", "L", "x"
        )
        assertEquals(2, lines.size) // 607 soldé + perte ; ni 512 (bilan) ni 707 (net nul)
        sameAmount(50, lines.first { it.accountId == "L" }.debit)
        assertBalanced(lines)
    }
}
