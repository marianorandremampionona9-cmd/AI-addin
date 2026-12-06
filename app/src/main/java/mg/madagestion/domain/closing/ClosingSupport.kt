package mg.madagestion.domain.closing

import mg.madagestion.core.BusinessException
import mg.madagestion.core.newId
import mg.madagestion.data.AppDatabase
import mg.madagestion.data.model.Account

/** Retourne l'identifiant du compte [code], en le créant s'il n'existe pas encore (entreprises créées avant l'ajout de ce compte). */
internal suspend fun AppDatabase.ensureAccount(companyId: String, code: String, label: String): String {
    val existing = accountDao().byCode(companyId, code)
    if (existing != null) {
        if (!existing.active) throw BusinessException("Le compte $code est désactivé : réactivez-le dans le plan comptable.")
        return existing.id
    }
    val id = newId()
    accountDao().insert(Account(id = id, companyId = companyId, code = code, label = label))
    return id
}
