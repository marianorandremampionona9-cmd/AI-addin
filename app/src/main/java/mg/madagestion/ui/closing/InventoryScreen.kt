package mg.madagestion.ui.closing

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import mg.madagestion.core.Money
import mg.madagestion.core.fmt
import mg.madagestion.core.fmtQty
import mg.madagestion.domain.stock.InventoryLine
import mg.madagestion.ui.AppViewModel
import mg.madagestion.ui.components.AmountField
import mg.madagestion.ui.components.ConfirmDialog
import mg.madagestion.ui.components.DateField
import mg.madagestion.ui.components.EmptyHint
import mg.madagestion.ui.components.FormPage
import mg.madagestion.ui.components.PrimaryButton
import mg.madagestion.ui.components.SectionTitle
import mg.madagestion.ui.components.SurfaceCard
import mg.madagestion.ui.format.lenientDecimal
import mg.madagestion.ui.format.parseDecimal
import mg.madagestion.ui.theme.Danger
import mg.madagestion.ui.theme.Good
import mg.madagestion.ui.theme.Muted
import mg.madagestion.ui.theme.Navy

/** Inventaire physique : on saisit la quantité comptée, les écarts sont passés en ajustements de stock. */
@Composable
fun InventoryScreen(vm: AppViewModel) {
    val products by vm.products.collectAsState()
    val stocked = remember(products) { products.filter { it.isStocked && it.active }.sortedBy { it.name.lowercase() } }
    val now = LocalDate.now()
    var date by remember { mutableStateOf(if (now.monthValue == 12) LocalDate.of(now.year, 12, 31) else LocalDate.of(now.year - 1, 12, 31)) }
    val counts = remember { mutableStateMapOf<String, String>() }
    val costs = remember { mutableStateMapOf<String, String>() }
    var confirm by remember { mutableStateOf(false) }

    val counted = stocked.filter { !counts[it.id].isNullOrBlank() }
    val gaps = counted.count { Money.qty(lenientDecimal(counts[it.id].orEmpty()).subtract(it.qtyOnHand)).signum() != 0 }

    FormPage("Inventaire de fin d'année", { vm.nav.pop() }) {
        Text(
            "Comptez le stock réel, saisissez la quantité de chaque article, puis enregistrez : les écarts deviennent des ajustements de stock " +
                "avec leur écriture comptable. Les articles laissés vides ne sont pas modifiés.",
            color = Muted, fontSize = 12.sp
        )
        DateField("Date de l'inventaire", date, { date = it }, Modifier.fillMaxWidth())
        if (stocked.isEmpty()) EmptyHint("Aucun article géré en stock.")
        stocked.forEach { p ->
            SurfaceCard {
                Text(p.name, fontWeight = FontWeight.SemiBold, color = Navy)
                Text("Stock théorique : ${p.qtyOnHand.fmtQty()} ${p.unit} · valeur ${p.stockValue.fmt()} Ar", color = Muted, fontSize = 12.sp)
                AmountField("Quantité comptée", counts[p.id].orEmpty(), { counts[p.id] = it }, Modifier.fillMaxWidth())
                val text = counts[p.id].orEmpty()
                if (text.isNotBlank()) {
                    val delta = Money.qty(lenientDecimal(text).subtract(p.qtyOnHand))
                    when {
                        delta.signum() > 0 -> Text("Écart : +${delta.fmtQty()} ${p.unit} (entrée en stock)", color = Good, fontSize = 12.sp)
                        delta.signum() < 0 -> Text("Écart : ${delta.fmtQty()} ${p.unit} (manquant)", color = Danger, fontSize = 12.sp)
                        else -> Text("Aucun écart", color = Muted, fontSize = 12.sp)
                    }
                    if (delta.signum() > 0 && p.qtyOnHand.signum() <= 0) {
                        AmountField("Coût unitaire (Ar)", costs[p.id].orEmpty(), { costs[p.id] = it }, Modifier.fillMaxWidth())
                    }
                }
            }
        }
        SectionTitle("Résumé")
        Text("${counted.size} article(s) compté(s), $gaps écart(s).", color = Navy)
        PrimaryButton("Enregistrer l'inventaire", { confirm = true }, Modifier.fillMaxWidth(), enabled = counted.isNotEmpty())
    }

    if (confirm) {
        ConfirmDialog(
            "Enregistrer l'inventaire du $date ?",
            "$gaps écart(s) seront passés en ajustements de stock avec leurs écritures comptables.",
            "Enregistrer",
            {
                confirm = false
                val snapshot = counts.toMap()
                val costSnapshot = costs.toMap()
                vm.act<Int>("Inventaire enregistré.", onDone = { counts.clear(); costs.clear() }) {
                    val lines = stocked.mapNotNull { p ->
                        snapshot[p.id]?.takeIf { it.isNotBlank() }?.let { text ->
                            InventoryLine(
                                p.id,
                                parseDecimal(text, "Quantité de « ${p.name} »"),
                                costSnapshot[p.id]?.takeIf { it.isNotBlank() }?.let { c -> parseDecimal(c, "Coût de « ${p.name} »") }
                            )
                        }
                    }
                    vm.inventory.record(vm.requireCompany(), date, lines)
                }
            },
            { confirm = false }
        )
    }
}
