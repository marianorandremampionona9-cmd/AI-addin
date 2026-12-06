package mg.madagestion.ui.closing

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import mg.madagestion.domain.closing.ClosingPreview
import mg.madagestion.domain.control.Severity
import mg.madagestion.ui.AppViewModel
import mg.madagestion.ui.components.ChipRow
import mg.madagestion.ui.components.ConfirmDialog
import mg.madagestion.ui.components.DangerButton
import mg.madagestion.ui.components.FormPage
import mg.madagestion.ui.components.PrimaryButton
import mg.madagestion.ui.components.SecondaryButton
import mg.madagestion.ui.components.SectionTitle
import mg.madagestion.ui.components.StatusPill
import mg.madagestion.ui.components.SurfaceCard
import mg.madagestion.ui.components.TotalRow
import mg.madagestion.ui.navigation.Screen
import mg.madagestion.ui.theme.Danger
import mg.madagestion.ui.theme.Good
import mg.madagestion.ui.theme.Muted
import mg.madagestion.ui.theme.Navy
import mg.madagestion.ui.theme.Warning

private fun severityColor(s: Severity): Color = when (s) {
    Severity.OK -> Good
    Severity.INFO -> Muted
    Severity.WARN -> Warning
    Severity.ERROR -> Danger
}

/** Clôture d'exercice : résultat, contrôles, puis clôture, report à nouveau ou annulation. */
@Composable
fun ClosingScreen(vm: AppViewModel) {
    val company by vm.company.collectAsState()
    val periods by vm.periods.collectAsState()
    val entries by vm.entries.collectAsState()
    val years = remember(periods) { periods.map { it.startDate.year }.distinct().sorted() }
    val now = LocalDate.now()
    val lastFinished = if (now.monthValue == 12) now.year else now.year - 1
    val default = years.lastOrNull { it <= lastFinished } ?: years.lastOrNull() ?: now.year
    var picked by remember { mutableStateOf<Int?>(null) }
    val year = picked ?: default
    var preview by remember { mutableStateOf<ClosingPreview?>(null) }
    var confirm by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(company?.id, year, entries, periods) {
        val c = company?.id ?: return@LaunchedEffect
        preview = vm.safely { vm.closing.preview(c, year) }
    }

    FormPage("Clôture de l'exercice", { vm.nav.pop() }) {
        if (years.size > 1) ChipRow(years.map { it to it.toString() }, year) { picked = it }
        Text(
            "Clôturer un exercice solde ses charges et ses produits dans le résultat, puis verrouille ses périodes. " +
                "Faites une sauvegarde avant, et faites valider ces écritures par votre expert-comptable.",
            color = Muted, fontSize = 12.sp
        )
        val p = preview
        if (p == null) {
            Text("Analyse en cours…", color = Muted)
        } else {
            SectionTitle("Exercice ${p.year}")
            SurfaceCard {
                TotalRow("Produits (classe 7)", p.revenue)
                TotalRow("Charges (classe 6)", p.expense)
                val profit = p.result.signum() >= 0
                TotalRow(if (profit) "Résultat : bénéfice" else "Résultat : perte", p.result, bold = true, color = if (profit) Good else Danger)
            }
            if (p.alreadyClosed) StatusPill(if (p.carriedForward) "Clôturé, résultat reporté à nouveau" else "Clôturé", Muted)

            SectionTitle("Contrôles")
            p.checks.forEach { ctrl ->
                SurfaceCard {
                    Text(ctrl.title, fontWeight = FontWeight.SemiBold, color = Navy)
                    Text(ctrl.summary, color = severityColor(ctrl.severity), fontSize = 12.sp)
                    ctrl.details.forEach { Text("• $it", color = Muted, fontSize = 11.sp) }
                }
            }

            SectionTitle("Étapes")
            if (!p.alreadyClosed) {
                SecondaryButton("1. Inventaire de fin d'année", { vm.nav.push(Screen.Inventaire) }, Modifier.fillMaxWidth())
                SecondaryButton("2. Régularisations", { vm.nav.push(Screen.Regularisations) }, Modifier.fillMaxWidth())
                PrimaryButton("3. Clôturer l'exercice ${p.year}", { confirm = "close" }, Modifier.fillMaxWidth(), enabled = p.canClose)
            } else {
                if (!p.carriedForward) {
                    PrimaryButton("4. Reporter le résultat à nouveau", { confirm = "carry" }, Modifier.fillMaxWidth())
                } else {
                    Text("Le résultat est reporté à nouveau au 01/01/${p.year + 1}.", color = Good, fontSize = 12.sp)
                }
                DangerButton("Annuler la clôture", { confirm = "reopen" }, Modifier.fillMaxWidth())
            }
        }
    }

    when (confirm) {
        "close" -> ConfirmDialog(
            "Clôturer l'exercice $year ?",
            "Les charges et produits de $year seront soldés dans le résultat (compte 120 ou 129) et les périodes de $year seront verrouillées. " +
                "Vous pourrez annuler la clôture ensuite.",
            "Clôturer",
            { confirm = null; vm.act<Unit>("Exercice $year clôturé.") { vm.closing.close(vm.requireCompany(), year) } },
            { confirm = null }
        )
        "carry" -> ConfirmDialog(
            "Reporter le résultat de $year à nouveau ?",
            "Une écriture au 01/01/${year + 1} affecte le résultat au report à nouveau (compte 110 ou 119). " +
                "Si une partie doit être distribuée ou mise en réserve, demandez conseil à votre expert-comptable avant.",
            "Reporter",
            { confirm = null; vm.act<Unit>("Résultat reporté à nouveau.") { vm.closing.carryForward(vm.requireCompany(), year) } },
            { confirm = null }
        )
        "reopen" -> ConfirmDialog(
            "Annuler la clôture de $year ?",
            "Les écritures de clôture (et de report à nouveau) sont contrepassées et les périodes de $year sont rouvertes.",
            "Annuler la clôture",
            { confirm = null; vm.act<Unit>("Clôture de $year annulée.") { vm.closing.reopen(vm.requireCompany(), year) } },
            { confirm = null }
        )
    }
}
