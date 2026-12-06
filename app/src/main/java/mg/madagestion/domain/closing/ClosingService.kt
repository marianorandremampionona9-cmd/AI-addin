package mg.madagestion.domain.closing

import androidx.room.withTransaction
import java.math.BigDecimal
import java.time.LocalDate
import mg.madagestion.core.BusinessException
import mg.madagestion.core.Money
import mg.madagestion.core.fmt
import mg.madagestion.core.newId
import mg.madagestion.core.sameAs
import mg.madagestion.core.sumBd
import mg.madagestion.data.AppDatabase
import mg.madagestion.data.model.JournalEntry
import mg.madagestion.data.model.JournalType
import mg.madagestion.data.model.StockMoveType
import mg.madagestion.domain.accounting.Accounting
import mg.madagestion.domain.accounting.EntrySource
import mg.madagestion.domain.accounting.LineInput
import mg.madagestion.domain.accounting.MappingKey
import mg.madagestion.domain.accounting.accountClass
import mg.madagestion.domain.control.Control
import mg.madagestion.domain.control.Severity

/** Total débit et crédit d'un compte pour un exercice (hors écritures de clôture). */
data class ClosingBalance(val accountId: String, val cls: Char, val debit: BigDecimal, val credit: BigDecimal)

/** Calcul pur de l'écriture de clôture : facile à tester, sans base de données. */
object ClosingMath {
    /**
     * Solde les comptes de classe 6 et 7 : chaque compte est ramené à zéro, la différence va au compte de résultat
     * ([profitAccountId] = 120 en cas de bénéfice, [lossAccountId] = 129 en cas de perte).
     */
    fun lines(balances: List<ClosingBalance>, profitAccountId: String, lossAccountId: String, label: String): List<LineInput> {
        val out = mutableListOf<LineInput>()
        for (b in balances) {
            if (b.cls != '6' && b.cls != '7') continue
            val net = Money.ar(b.debit).subtract(Money.ar(b.credit)) // > 0 : solde débiteur
            if (net.signum() > 0) out += LineInput(accountId = b.accountId, label = label, credit = net)
            else if (net.signum() < 0) out += LineInput(accountId = b.accountId, label = label, debit = net.negate())
        }
        val debit = out.sumBd { it.debit }
        val credit = out.sumBd { it.credit }
        val diff = debit.subtract(credit) // > 0 : les produits dépassent les charges = bénéfice
        if (diff.signum() > 0) out += LineInput(accountId = profitAccountId, label = label, credit = diff)
        else if (diff.signum() < 0) out += LineInput(accountId = lossAccountId, label = label, debit = diff.negate())
        return out
    }
}

data class ClosingPreview(
    val year: Int,
    val revenue: BigDecimal,
    val expense: BigDecimal,
    val checks: List<Control>,
    val alreadyClosed: Boolean,
    val carriedForward: Boolean
) {
    val result: BigDecimal get() = revenue.subtract(expense)
    val canClose: Boolean get() = !alreadyClosed && checks.none { it.severity == Severity.ERROR }
}

/**
 * Clôture d'exercice (année civile) :
 *  1. écriture de clôture au 31/12 (journal OD) : solde les comptes 6 et 7 vers 120 (bénéfice) ou 129 (perte) ;
 *  2. verrouillage des 12 périodes de l'exercice ;
 *  3. à part, affectation du résultat au report à nouveau (110 ou 119) au 01/01 suivant, journal des à-nouveaux.
 *
 * L'écriture de clôture est exclue du compte de résultat de l'exercice (voir Reports).
 * Le bilan est calculé en cumul depuis le début : les soldes des comptes 1 à 5 se reportent d'eux-mêmes.
 * La répartition d'un bénéfice (dividendes, réserves) relève de l'assemblée et de l'expert-comptable.
 */
class ClosingService(private val db: AppDatabase, private val accounting: Accounting) {

    private suspend fun yearBalances(c: String, year: Int): List<ClosingBalance> {
        val entries = db.entryDao().validated(c)
            .filter { it.date.year == year && it.sourceType != EntrySource.CLOSING }
            .associateBy { it.id }
        val accounts = db.accountDao().list(c).associateBy { it.id }
        return db.entryDao().validatedLines(c)
            .filter { entries.containsKey(it.entryId) }
            .groupBy { it.accountId }
            .mapNotNull { (id, ls) ->
                accounts[id]?.let { ClosingBalance(id, it.accountClass(), ls.sumBd { l -> l.debit }, ls.sumBd { l -> l.credit }) }
            }
    }

    /** Écriture de clôture en vigueur pour [year] (ni contrepassée, ni elle-même une contrepassation). */
    private suspend fun activeClosing(c: String, year: Int): JournalEntry? =
        db.entryDao().bySource(c, EntrySource.CLOSING)
            .firstOrNull { it.date.year == year && it.reversalOfId == null && it.reversedById == null }

    private suspend fun activeCarry(c: String, year: Int): JournalEntry? =
        db.entryDao().bySource(c, EntrySource.CARRY_FORWARD)
            .firstOrNull { it.date == LocalDate.of(year + 1, 1, 1) && it.reversalOfId == null && it.reversedById == null }

    /** Résultat de l'exercice et contrôles à faire avant de clôturer. Ne modifie rien. */
    suspend fun preview(c: String, year: Int): ClosingPreview {
        val balances = yearBalances(c, year)
        val revenue = balances.filter { it.cls == '7' }.sumBd { it.credit.subtract(it.debit) }
        val expense = balances.filter { it.cls == '6' }.sumBd { it.debit.subtract(it.credit) }
        val closing = activeClosing(c, year)
        val carried = activeCarry(c, year)
        val checks = mutableListOf<Control>()

        val result = revenue.subtract(expense)
        checks += Control(
            "Résultat de l'exercice",
            Severity.INFO,
            (if (result.signum() >= 0) "Bénéfice de " else "Perte de ") + result.abs().fmt() + " Ar"
        )
        if (balances.none { (it.cls == '6' || it.cls == '7') && !it.debit.sameAs(it.credit) }) {
            checks += Control("Écritures à solder", Severity.ERROR, "Aucune charge ni produit en $year : il n'y a rien à clôturer.")
        }

        if (closing == null) {
            val drafts = db.entryDao().draftCountBetween(c, LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))
            checks += if (drafts > 0) Control("Brouillons", Severity.ERROR, "$drafts brouillon(s) en $year : validez-les ou supprimez-les.")
            else Control("Brouillons", Severity.OK, "Aucun brouillon en $year.")

            val dec = db.periodDao().forDate(c, LocalDate.of(year, 12, 31))
            if (dec?.closed == true) {
                checks += Control(
                    "Période de décembre", Severity.ERROR,
                    "La période ${dec.label} est clôturée : rouvrez-la (Comptabilité > Périodes) pour passer l'écriture de clôture."
                )
            }
        }

        val allEntries = db.entryDao().validated(c)
        val prevHasEntries = allEntries.any { it.date.year == year - 1 && it.sourceType != EntrySource.CLOSING }
        if (prevHasEntries && activeClosing(c, year - 1) == null) {
            checks += Control("Exercice précédent", Severity.WARN, "L'exercice ${year - 1} n'est pas clôturé.")
        }

        val lines = db.entryDao().validatedLines(c)
        val d = lines.sumBd { it.debit }
        val k = lines.sumBd { it.credit }
        checks += if (d.sameAs(k)) Control("Équilibre des écritures", Severity.OK, "Total débit = total crédit.")
        else Control("Équilibre des écritures", Severity.ERROR, "Total débit ${d.fmt()} ≠ total crédit ${k.fmt()}.")

        val products = db.productDao().list(c).filter { it.isStocked }
        if (products.isNotEmpty()) {
            val inventories = db.stockDao().list(c).any {
                it.type == StockMoveType.ADJUSTMENT && it.date.year == year && it.note.startsWith("Inventaire")
            }
            checks += if (inventories) Control("Inventaire physique", Severity.OK, "Un inventaire a été enregistré en $year.")
            else Control("Inventaire physique", Severity.WARN, "Aucun inventaire enregistré en $year : comptez le stock avant de clôturer.")

            val stockAccount = accounting.mappingIdOrNull(c, MappingKey.STOCK)
            if (stockAccount != null) {
                val accounting311 = accounting.accountNet(c, stockAccount)
                val articles = products.sumBd { it.stockValue }
                checks += if (accounting311.sameAs(articles)) Control("Stock", Severity.OK, "Stock comptable = valeur des articles (${articles.fmt()} Ar).")
                else Control(
                    "Stock", Severity.WARN,
                    "Stock comptable ${accounting311.fmt()} Ar ≠ valeur des articles ${articles.fmt()} Ar : à expliquer avant de clôturer."
                )
            }
        }

        db.accountDao().byCode(c, "471")?.let { waiting ->
            val net = accounting.accountNet(c, waiting.id)
            if (!net.sameAs(BigDecimal.ZERO)) {
                checks += Control("Compte d'attente 471", Severity.WARN, "Solde de ${net.fmt()} Ar à affecter avant de clôturer.")
            }
        }

        return ClosingPreview(year, revenue, expense, checks, closing != null, carried != null)
    }

    /** Passe l'écriture de clôture au 31/12 puis verrouille les périodes de l'exercice. */
    suspend fun close(c: String, year: Int): Unit = db.withTransaction {
        val p = preview(c, year)
        if (p.alreadyClosed) throw BusinessException("L'exercice $year est déjà clôturé.")
        p.checks.firstOrNull { it.severity == Severity.ERROR }?.let { throw BusinessException("${it.title} : ${it.summary}") }
        accounting.ensureYear(c, year)

        val profit = db.ensureAccount(c, "120", "Résultat de l'exercice (bénéfice)")
        val loss = db.ensureAccount(c, "129", "Résultat de l'exercice (perte)")
        val label = "Clôture de l'exercice $year"
        val lines = ClosingMath.lines(yearBalances(c, year), profit, loss, label)
        val journal = accounting.journalOfType(c, JournalType.MISC)
        accounting.post(
            companyId = c,
            journalId = journal.id,
            date = LocalDate.of(year, 12, 31),
            reference = "Clôture $year",
            label = label,
            lines = lines,
            sourceType = EntrySource.CLOSING,
            sourceId = newId()
        )
        for (period in db.periodDao().list(c)) {
            if (period.startDate.year == year && !period.closed) accounting.setPeriodClosed(period.id, true)
        }
        accounting.audit(c, "FISCAL_YEAR_CLOSE", "FISCAL_YEAR", year.toString(), p.result.toPlainString())
    }

    /** Affecte le résultat clôturé au report à nouveau (110 si bénéfice, 119 si perte), au 01/01 de l'exercice suivant. */
    suspend fun carryForward(c: String, year: Int): Unit = db.withTransaction {
        val closing = activeClosing(c, year) ?: throw BusinessException("Clôturez d'abord l'exercice $year.")
        if (activeCarry(c, year) != null) throw BusinessException("Le résultat de $year est déjà reporté à nouveau.")
        accounting.ensureYear(c, year + 1)

        val profit = db.ensureAccount(c, "120", "Résultat de l'exercice (bénéfice)")
        val loss = db.ensureAccount(c, "129", "Résultat de l'exercice (perte)")
        val carryCredit = db.ensureAccount(c, "110", "Report à nouveau (solde créditeur)")
        val carryDebit = db.ensureAccount(c, "119", "Report à nouveau (solde débiteur)")

        val closingLines = db.entryDao().lines(closing.id)
        val profitAmount = closingLines.filter { it.accountId == profit }.sumBd { it.credit.subtract(it.debit) }
        val lossAmount = closingLines.filter { it.accountId == loss }.sumBd { it.debit.subtract(it.credit) }
        val label = "Affectation du résultat $year au report à nouveau"
        val lines = when {
            profitAmount.signum() > 0 -> listOf(
                LineInput(accountId = profit, label = label, debit = profitAmount),
                LineInput(accountId = carryCredit, label = label, credit = profitAmount)
            )
            lossAmount.signum() > 0 -> listOf(
                LineInput(accountId = carryDebit, label = label, debit = lossAmount),
                LineInput(accountId = loss, label = label, credit = lossAmount)
            )
            else -> throw BusinessException("Le résultat de $year est nul : il n'y a rien à reporter.")
        }
        val journal = accounting.journalOfType(c, JournalType.OPENING)
        accounting.post(
            companyId = c,
            journalId = journal.id,
            date = LocalDate.of(year + 1, 1, 1),
            reference = "Report à nouveau $year",
            label = label,
            lines = lines,
            sourceType = EntrySource.CARRY_FORWARD,
            sourceId = newId()
        )
        accounting.audit(c, "RESULT_CARRY_FORWARD", "FISCAL_YEAR", year.toString())
    }

    /** Annule la clôture : contrepasse le report à nouveau puis l'écriture de clôture, et rouvre les périodes. */
    suspend fun reopen(c: String, year: Int): Unit = db.withTransaction {
        val closing = activeClosing(c, year) ?: throw BusinessException("L'exercice $year n'est pas clôturé.")
        if (activeClosing(c, year + 1) != null) throw BusinessException("Annulez d'abord la clôture de l'exercice ${year + 1}.")
        activeCarry(c, year)?.let { accounting.reverse(it.id, it.date, allowSource = true) }
        for (period in db.periodDao().list(c)) {
            if (period.startDate.year == year && period.closed) accounting.setPeriodClosed(period.id, false)
        }
        accounting.reverse(closing.id, closing.date, allowSource = true)
        accounting.audit(c, "FISCAL_YEAR_REOPEN", "FISCAL_YEAR", year.toString())
    }
}
