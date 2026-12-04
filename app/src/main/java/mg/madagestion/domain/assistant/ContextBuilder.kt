package mg.madagestion.domain.assistant

import androidx.room.withTransaction
import java.math.BigDecimal
import java.text.Normalizer
import java.time.LocalDate
import mg.madagestion.core.Money
import mg.madagestion.core.sumBd
import mg.madagestion.data.AppDatabase
import mg.madagestion.data.model.ThirdPartyType
import mg.madagestion.domain.control.Controls
import mg.madagestion.domain.party.PartyAccountService
import mg.madagestion.domain.report.BalanceRow
import mg.madagestion.domain.report.Reports
import org.json.JSONArray
import org.json.JSONObject

/**
 * Prépare, en LECTURE SEULE, l'extrait de données de l'entreprise envoyé à l'assistant.
 *
 * Règles :
 *  - aucun calcul nouveau : tout vient de [Reports], [PartyAccountService] et [Controls], tels quels ;
 *  - jamais de coordonnées (téléphone, e-mail, NIF, adresse), de textes libres ni de lignes d'écriture brutes ;
 *  - les clients et fournisseurs sont remplacés par des codes ([Pseudonymizer]) ;
 *  - seules les parties utiles à la question sont incluses, avec des plafonds de taille.
 */
class ContextBuilder(
    private val db: AppDatabase,
    private val reports: Reports,
    private val partyAccounts: PartyAccountService,
    private val controls: Controls
) {
    enum class Section { RESULT, PARTIES, STOCK, CONTROLS }

    companion object {
        const val SCHEMA_VERSION = 1
        private const val TOP_ACCOUNTS = 15
        private const val TOP_PARTIES = 10
        private const val TOP_PRODUCTS = 30
        private const val TOP_ZERO_STOCK = 20

        private val KEYWORDS: Map<Section, List<String>> = mapOf(
            Section.RESULT to listOf("charge", "resultat", "benefice", "perte", "marge", "rentab", "mois", "evolu", "precedent", "compar", "vente", "chiffre", "activite"),
            Section.PARTIES to listOf("client", "fournisseur", "dette", "creance", "impay", "retard", "doit", "tiers", "echeance"),
            Section.STOCK to listOf("stock", "produit", "article", "rupture", "marchandise", "inventaire"),
            Section.CONTROLS to listOf("anomal", "incoh", "erreur", "controle", "verif", "probleme", "decision", "situation")
        )

        /** Consignes de lecture transmises avec les données (elles décrivent les limites de MadaGestion). */
        private val NOTES = listOf(
            "Montants en ariary (Ar), arrondis à l'unité. Les chiffres viennent du moteur de MadaGestion : ne les recalcule pas.",
            "chiffre_affaires_annee = somme nette des comptes de produits 70x de l'exercice, comme affiché sur l'accueil de MadaGestion.",
            "Les comptes 607 (achats de marchandises) et 6037 (variation de stock) se compensent : ne les lis pas isolément comme des charges.",
            "MadaGestion ne calcule ni marge, ni rentabilité par produit, ni seuil de rupture : dis-le si on te le demande, sans inventer de chiffre.",
            "Les tiers sont désignés par des codes ([C1] client, [F1] fournisseur) : reprends ces codes tels quels.",
            "Les sections absentes n'ont pas été transmises pour cette question : demande à l'utilisateur de préciser s'il te manque une donnée."
        )
    }

    private fun normalize(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    /** Sections utiles à la question ; toutes si rien ne correspond. */
    fun sectionsFor(question: String): Set<Section> {
        val q = normalize(question)
        val found = KEYWORDS.filter { (_, words) -> words.any { q.contains(it) } }.keys
        return if (found.isEmpty()) Section.values().toSet() else found
    }

    private fun ar(v: BigDecimal): Long = Money.ar(v).toLong()

    private fun rowsJson(rows: List<BalanceRow>, revenue: Boolean, alias: Pseudonymizer): JSONArray {
        val arr = JSONArray()
        rows.map { it to (if (revenue) it.credit.subtract(it.debit) else it.debit.subtract(it.credit)) }
            .sortedByDescending { it.second.abs() }
            .take(TOP_ACCOUNTS)
            .forEach { (row, value) ->
                arr.put(
                    JSONObject()
                        .put("compte", row.account.code)
                        .put("libelle", alias.hide(row.account.label))
                        .put("montant", ar(value))
                )
            }
        return arr
    }

    /** Lit toutes les tables dans une même transaction : l'extrait est cohérent même si l'utilisateur saisit en parallèle. */
    suspend fun build(
        companyId: String,
        question: String,
        alias: Pseudonymizer,
        today: LocalDate = LocalDate.now()
    ): JSONObject = db.withTransaction {
        val sections = sectionsFor(question)
        val year = today.year
        val parties = db.thirdPartyDao().list(companyId)
        alias.register(parties)

        val root = JSONObject()
            .put("schema", SCHEMA_VERSION)
            .put("devise", "Ar")
            .put("date_du_jour", today.toString())
            .put("exercice", year)
            .put("sections_transmises", JSONArray(sections.map { it.name.lowercase() }))
            .put("notes", JSONArray(NOTES))

        val d = reports.dashboard(companyId, year)
        root.put(
            "indicateurs",
            JSONObject()
                .put("chiffre_affaires_annee", ar(d.revenue))
                .put("resultat_annee", ar(d.result))
                .put("creances_clients", ar(d.receivables))
                .put("dettes_fournisseurs", ar(d.payables))
                .put("tresorerie", ar(d.treasury))
                .put("valeur_stock", ar(d.stockValue))
                .put("tva_a_payer", ar(d.vatToPay))
        )

        if (Section.RESULT in sections) {
            val yearly = reports.result(companyId, LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))
            root.put(
                "resultat_exercice",
                JSONObject()
                    .put("total_produits", ar(yearly.totalRevenue))
                    .put("total_charges", ar(yearly.totalExpense))
                    .put("resultat", ar(yearly.result))
                    .put("principaux_produits", rowsJson(yearly.revenues, true, alias))
                    .put("principales_charges", rowsJson(yearly.expenses, false, alias))
            )
            val monthStart = today.withDayOfMonth(1)
            val previousStart = monthStart.minusMonths(1)
            val previousEnd = monthStart.minusDays(1)
            suspend fun period(label: String, from: LocalDate, to: LocalDate): JSONObject {
                val r = reports.result(companyId, from, to)
                return JSONObject()
                    .put("periode", label)
                    .put("du", from.toString()).put("au", to.toString())
                    .put("total_produits", ar(r.totalRevenue))
                    .put("total_charges", ar(r.totalExpense))
                    .put("resultat", ar(r.result))
            }
            root.put(
                "comparaison_mensuelle",
                JSONArray()
                    .put(period("mois_en_cours", monthStart, today))
                    .put(period("mois_precedent", previousStart, previousEnd))
            )
        }

        if (Section.PARTIES in sections) {
            val balances = partyAccounts.balances(companyId)
            fun side(type: ThirdPartyType): JSONObject {
                val owing = parties.filter { it.type == type }
                    .mapNotNull { p -> balances[p.id]?.takeIf { it.signum() > 0 }?.let { p to it } }
                    .sortedByDescending { it.second }
                val top = JSONArray()
                owing.take(TOP_PARTIES).forEach { (p, v) ->
                    top.put(JSONObject().put("tiers", alias.alias(p)).put("solde", ar(v)))
                }
                return JSONObject()
                    .put("nombre_de_tiers", owing.size)
                    .put("total", ar(owing.sumBd { it.second }))
                    .put("principaux", top)
            }
            root.put("clients_debiteurs", side(ThirdPartyType.CUSTOMER))
            root.put("fournisseurs_a_payer", side(ThirdPartyType.SUPPLIER))
        }

        if (Section.STOCK in sections) {
            val stocked = db.productDao().list(companyId).filter { it.active && it.isStocked }
            val items = JSONArray()
            stocked.sortedByDescending { it.stockValue }.take(TOP_PRODUCTS).forEach { p ->
                items.put(
                    JSONObject()
                        .put("article", alias.hide(p.name))
                        .put("unite", p.unit)
                        .put("quantite", p.qtyOnHand.stripTrailingZeros().toPlainString())
                        .put("valeur_stock", ar(p.stockValue))
                        .put("prix_vente_reference", ar(p.salePrice))
                        .put("prix_achat_reference", ar(p.purchasePrice))
                )
            }
            val empty = JSONArray()
            stocked.filter { it.qtyOnHand.signum() <= 0 }.take(TOP_ZERO_STOCK).forEach { empty.put(alias.hide(it.name)) }
            root.put(
                "stock",
                JSONObject()
                    .put("nombre_articles_stockes", stocked.size)
                    .put("articles_les_plus_valorises", items)
                    .put("articles_a_quantite_nulle", empty)
            )
        }

        if (Section.CONTROLS in sections) {
            val list = JSONArray()
            // Titre, gravité et résumé seulement : les « détails » citent des noms de tiers et des numéros de pièces.
            controls.runAll(companyId).forEach { c ->
                list.put(
                    JSONObject()
                        .put("controle", alias.hide(c.title))
                        .put("gravite", c.severity.name)
                        .put("resume", alias.hide(c.summary))
                )
            }
            root.put("controles", list)
        }
        root
    }
}
