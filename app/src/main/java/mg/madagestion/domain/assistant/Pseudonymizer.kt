package mg.madagestion.domain.assistant

import mg.madagestion.data.model.ThirdParty
import mg.madagestion.data.model.ThirdPartyType

/**
 * Remplace les noms de clients et de fournisseurs par des codes ([C1], [F2]…) avant tout envoi,
 * et remet les vrais noms dans la réponse. La table de correspondance ne quitte jamais l'appareil.
 */
class Pseudonymizer {
    private val aliasById = LinkedHashMap<String, String>()
    private val nameByAlias = LinkedHashMap<String, String>()
    private var customers = 0
    private var suppliers = 0

    /** Attribue un code à chaque tiers (stable pendant la conversation). */
    fun register(parties: List<ThirdParty>) {
        parties.forEach { alias(it) }
    }

    fun alias(party: ThirdParty): String = aliasById.getOrPut(party.id) {
        val code = if (party.type == ThirdPartyType.CUSTOMER) "[C${++customers}]" else "[F${++suppliers}]"
        nameByAlias[code] = party.name
        code
    }

    /** Remplace dans [text] tout nom de tiers connu (mots entiers, sans tenir compte de la casse) par son code. */
    fun hide(text: String): String {
        var out = text
        for ((alias, name) in nameByAlias.entries.sortedByDescending { it.value.length }) {
            if (name.trim().length < 2) continue
            val rx = Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(name.trim()) + "(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
            out = rx.replace(out) { alias }
        }
        return out
    }

    /** Remet les noms réels à la place des codes. */
    fun restore(text: String): String {
        var out = text
        for ((alias, name) in nameByAlias) out = out.replace(alias, name)
        return out
    }
}
