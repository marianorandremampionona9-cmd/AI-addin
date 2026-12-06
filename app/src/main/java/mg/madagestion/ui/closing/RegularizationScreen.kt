package mg.madagestion.ui.closing

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import mg.madagestion.data.model.JournalEntry
import mg.madagestion.domain.accounting.accountClass
import mg.madagestion.domain.closing.RegularizationKind
import mg.madagestion.ui.AppViewModel
import mg.madagestion.ui.components.AccountField
import mg.madagestion.ui.components.AmountField
import mg.madagestion.ui.components.DateField
import mg.madagestion.ui.components.DropdownField
import mg.madagestion.ui.components.EmptyHint
import mg.madagestion.ui.components.FormPage
import mg.madagestion.ui.components.PrimaryButton
import mg.madagestion.ui.components.SectionTitle
import mg.madagestion.ui.components.SurfaceCard
import mg.madagestion.ui.format.parseDecimal
import mg.madagestion.ui.theme.Muted
import mg.madagestion.ui.theme.Navy

/** Régularisations de fin d'exercice : charges à payer, produits à recevoir, constatés d'avance, amortissements. */
@Composable
fun RegularizationScreen(vm: AppViewModel) {
    val company by vm.company.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val entries by vm.entries.collectAsState()
    val now = LocalDate.now()
    var kind by remember { mutableStateOf(RegularizationKind.ACCRUED_EXPENSE) }
    var date by remember { mutableStateOf(if (now.monthValue == 12) LocalDate.of(now.year, 12, 31) else LocalDate.of(now.year - 1, 12, 31)) }
    var accountId by remember { mutableStateOf<String?>(null) }
    var amount by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var autoReverse by remember { mutableStateOf(true) }
    var existing by remember { mutableStateOf<List<JournalEntry>>(emptyList()) }

    LaunchedEffect(company?.id, entries) {
        val c = company?.id ?: return@LaunchedEffect
        existing = vm.safely { vm.regularization.list(c) } ?: emptyList()
    }

    val choices = accounts.filter {
        it.active && it.accountClass() == kind.accountClass && (kind != RegularizationKind.DEPRECIATION || it.code.startsWith("28"))
    }

    FormPage("Régularisations", { vm.nav.pop() }) {
        Text(
            "À passer avant la clôture, à la date de fin d'exercice. Les montants et comptes sont à valider avec votre expert-comptable.",
            color = Muted, fontSize = 12.sp
        )
        DropdownField(
            "Type de régularisation",
            RegularizationKind.values().map { it to it.label },
            kind,
            { kind = it; accountId = null; autoReverse = it.reversible },
            Modifier.fillMaxWidth()
        )
        Text(kind.help, color = Muted, fontSize = 12.sp)
        DateField("Date", date, { date = it }, Modifier.fillMaxWidth())
        AccountField(kind.accountHint, choices, accountId, { accountId = it }, Modifier.fillMaxWidth())
        AmountField("Montant (Ar)", amount, { amount = it }, Modifier.fillMaxWidth())
        OutlinedTextField(
            value = label, onValueChange = { label = it }, label = { Text("Libellé (ex. facture JIRAMA de décembre)") },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        if (kind.reversible) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = autoReverse, onCheckedChange = { autoReverse = it })
                Text("  Extourner automatiquement au 01/01/${date.year + 1}", color = Navy, fontSize = 13.sp)
            }
        }
        PrimaryButton("Enregistrer la régularisation", {
            val id = accountId
            vm.act<String>("Régularisation enregistrée.", onDone = { amount = ""; label = "" }) {
                vm.regularization.post(
                    vm.requireCompany(), date, kind, id ?: throw mg.madagestion.core.BusinessException("Choisissez un compte."),
                    parseDecimal(amount), label, autoReverse
                )
            }
        }, Modifier.fillMaxWidth())

        SectionTitle("Régularisations enregistrées")
        if (existing.isEmpty()) EmptyHint("Aucune régularisation.")
        existing.forEach { e ->
            SurfaceCard(onClick = { vm.nav.push(mg.madagestion.ui.navigation.Screen.EcritureDetail(e.id)) }) {
                Text(e.number ?: "", fontWeight = FontWeight.SemiBold, color = Navy)
                Text(e.label, color = Muted, fontSize = 12.sp)
                Text("${e.date}" + if (e.reversedById != null) " · extournée" else "", color = Muted, fontSize = 11.sp)
            }
        }
    }
}
