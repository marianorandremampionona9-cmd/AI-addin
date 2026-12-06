package mg.madagestion.domain.closing

import androidx.room.withTransaction
import java.math.BigDecimal
import java.time.LocalDate
import mg.madagestion.core.BusinessException
import mg.madagestion.core.Money
import mg.madagestion.core.newId
import mg.madagestion.data.AppDatabase
import mg.madagestion.data.model.JournalEntry
import mg.madagestion.data.model.JournalType
import mg.madagestion.domain.accounting.Accounting
import mg.madagestion.domain.accounting.EntrySource
import mg.madagestion.domain.accounting.LineInput
import mg.madagestion.domain.accounting.accountClass

/**
 * Régularisations courantes de fin d'exercice. [accountClass] est la classe du compte que l'utilisateur choisit ;
 * le compte de contrepartie ([counterCode]) est fixe. Les quatre premières s'extournent au 01/01 suivant.
 */
enum class RegularizationKind(
    val label: String,
    val help: String,
    val counterCode: String,
    val counterLabel: String,
    val accountClass: Char,
    val accountHint: String,
    val reversible: Boolean
) {
    ACCRUED_EXPENSE(
        "Charge à payer (facture non encore reçue)",
        "Dépense de l'exercice dont la facture n'est pas encore arrivée. Débit : compte de charge choisi ; crédit : 408.",
        "408", "Fournisseurs, factures non parvenues", '6', "Compte de charge (classe 6)", true
    ),
    ACCRUED_INCOME(
        "Produit à recevoir (non encore facturé)",
        "Vente ou service de l'exercice pas encore facturé. Débit : 418 ; crédit : compte de produit choisi.",
        "418", "Clients, produits non encore facturés", '7', "Compte de produit (classe 7)", true
    ),
    PREPAID_EXPENSE(
        "Charge constatée d'avance",
        "Dépense payée cette année qui concerne l'exercice suivant. Débit : 486 ; crédit : compte de charge choisi.",
        "486", "Charges constatées d'avance", '6', "Compte de charge (classe 6)", true
    ),
    DEFERRED_INCOME(
        "Produit constaté d'avance",
        "Somme encaissée cette année pour l'exercice suivant. Débit : compte de produit choisi ; crédit : 487.",
        "487", "Produits constatés d'avance", '7', "Compte de produit (classe 7)", true
    ),
    DEPRECIATION(
        "Dotation aux amortissements",
        "Amortissement de l'exercice, à calculer avec votre expert-comptable. Débit : 681 ; crédit : compte d'amortissement choisi (28…).",
        "681", "Dotations aux amortissements", '2', "Compte d'amortissement (28…)", false
    )
}

class RegularizationService(private val db: AppDatabase, private val accounting: Accounting) {

    /** Régularisations enregistrées, de la plus récente à la plus ancienne. */
    suspend fun list(c: String): List<JournalEntry> =
        db.entryDao().bySource(c, EntrySource.REGULARIZATION).filter { it.reversalOfId == null }

    /**
     * Passe une régularisation à la [date] (en général le 31/12). Si [autoReverse] (et si la régularisation s'extourne),
     * l'écriture inverse est passée au 01/01 suivant : elle annule l'effet de la régularisation sur l'exercice suivant.
     */
    suspend fun post(
        c: String,
        date: LocalDate,
        kind: RegularizationKind,
        accountId: String,
        amount: BigDecimal,
        label: String,
        autoReverse: Boolean
    ): String = db.withTransaction {
        val amt = Money.ar(amount)
        if (amt.signum() <= 0) throw BusinessException("Le montant doit être positif.")
        val account = db.accountDao().get(accountId)?.takeIf { it.companyId == c } ?: throw BusinessException("Compte introuvable.")
        if (account.accountClass() != kind.accountClass || (kind == RegularizationKind.DEPRECIATION && !account.code.startsWith("28"))) {
            throw BusinessException("Choisissez un compte adapté : ${kind.accountHint}.")
        }
        val counter = db.ensureAccount(c, kind.counterCode, kind.counterLabel)
        val text = if (label.isBlank()) kind.label else "${kind.label} — ${label.trim()}"
        val lines = when (kind) {
            RegularizationKind.ACCRUED_EXPENSE -> listOf(
                LineInput(accountId = accountId, label = text, debit = amt), LineInput(accountId = counter, label = text, credit = amt)
            )
            RegularizationKind.ACCRUED_INCOME -> listOf(
                LineInput(accountId = counter, label = text, debit = amt), LineInput(accountId = accountId, label = text, credit = amt)
            )
            RegularizationKind.PREPAID_EXPENSE -> listOf(
                LineInput(accountId = counter, label = text, debit = amt), LineInput(accountId = accountId, label = text, credit = amt)
            )
            RegularizationKind.DEFERRED_INCOME -> listOf(
                LineInput(accountId = accountId, label = text, debit = amt), LineInput(accountId = counter, label = text, credit = amt)
            )
            RegularizationKind.DEPRECIATION -> listOf(
                LineInput(accountId = counter, label = text, debit = amt), LineInput(accountId = accountId, label = text, credit = amt)
            )
        }
        val journal = accounting.journalOfType(c, JournalType.MISC)
        val id = accounting.post(c, journal.id, date, "Régularisation", text, lines, EntrySource.REGULARIZATION, newId())
        if (autoReverse && kind.reversible) {
            accounting.ensureYear(c, date.year + 1)
            accounting.reverse(id, LocalDate.of(date.year + 1, 1, 1), allowSource = true)
        }
        accounting.audit(c, "REGULARIZATION_POST", "ENTRY", id, "${kind.name} ${amt.toPlainString()}")
        id
    }
}
