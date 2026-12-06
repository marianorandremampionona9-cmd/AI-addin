package mg.madagestion.domain.stock

import androidx.room.withTransaction
import java.math.BigDecimal
import java.time.LocalDate
import mg.madagestion.core.BusinessException
import mg.madagestion.core.Money
import mg.madagestion.data.AppDatabase
import mg.madagestion.domain.accounting.Accounting

/** Quantité réellement comptée pour un article ; [unitCost] n'est utile que pour un article sans stock valorisé. */
data class InventoryLine(val productId: String, val counted: BigDecimal, val unitCost: BigDecimal? = null)

/**
 * Inventaire physique : compare la quantité comptée au stock théorique et passe les écarts en ajustements de stock
 * (mouvement + écriture en OD), tout ou rien. Un écart positif entre au coût moyen pondéré de l'article.
 */
class InventoryService(
    private val db: AppDatabase,
    private val accounting: Accounting,
    private val stock: StockService
) {
    /** @return le nombre d'ajustements passés (les articles sans écart ne génèrent rien). */
    suspend fun record(companyId: String, date: LocalDate, lines: List<InventoryLine>): Int = db.withTransaction {
        if (lines.isEmpty()) throw BusinessException("Aucune quantité comptée.")
        accounting.requireOpenPeriod(companyId, date)
        var adjustments = 0
        for (line in lines) {
            val product = db.productDao().get(line.productId) ?: throw BusinessException("Article introuvable.")
            if (!product.isStocked) throw BusinessException("« ${product.name} » n'est pas géré en stock.")
            val counted = Money.qty(line.counted)
            if (counted.signum() < 0) throw BusinessException("« ${product.name} » : la quantité comptée ne peut pas être négative.")
            val delta = Money.qty(counted.subtract(product.qtyOnHand))
            if (delta.signum() == 0) continue
            if (delta.signum() > 0 && product.qtyOnHand.signum() <= 0 && line.unitCost == null) {
                throw BusinessException("« ${product.name} » : indiquez un coût unitaire (l'article n'a pas de stock valorisé).")
            }
            stock.adjust(companyId, product.id, date, delta, line.unitCost, "Inventaire du $date")
            adjustments++
        }
        accounting.audit(companyId, "INVENTORY_RECORD", "INVENTORY", date.toString(), "$adjustments ajustement(s)")
        adjustments
    }
}
