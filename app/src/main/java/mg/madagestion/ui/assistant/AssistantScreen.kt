package mg.madagestion.ui.assistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mg.madagestion.domain.assistant.ChatMessage
import mg.madagestion.domain.assistant.ChatRole
import mg.madagestion.ui.AppViewModel
import mg.madagestion.ui.components.PrimaryButton
import mg.madagestion.ui.components.ScreenHeader
import mg.madagestion.ui.components.SectionTitle
import mg.madagestion.ui.components.SurfaceCard
import mg.madagestion.ui.theme.Danger
import mg.madagestion.ui.theme.Muted
import mg.madagestion.ui.theme.Navy

/** Assistant de questions sur les chiffres de l'entreprise (lecture seule, nécessite Internet). */
@Composable
fun AssistantScreen(vm: AppViewModel) {
    val svc = vm.assistant
    val messages by svc.messages.collectAsState()
    val busy by svc.busy.collectAsState()
    var consent by remember { mutableStateOf(svc.hasConsent()) }
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Assistant", onBack = { vm.nav.pop() }, actions = {
            if (consent && messages.isNotEmpty()) TextButton(onClick = { svc.clear() }) { Text("Effacer", color = Navy) }
        })

        when {
            !svc.isConfigured() -> Box(Modifier.padding(16.dp)) {
                SurfaceCard {
                    SectionTitle("Assistant non configuré")
                    Text(
                        "L'assistant n'est pas encore activé dans cette version. Tout le reste de MadaGestion fonctionne normalement.",
                        color = Muted, fontSize = 13.sp
                    )
                }
            }

            !consent -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SurfaceCard {
                    SectionTitle("Avant de commencer")
                    Text(
                        "Pour répondre, l'assistant reçoit, via Internet, un extrait de vos chiffres : indicateurs, résultat, " +
                            "soldes, stock et contrôles.",
                        fontSize = 13.sp, color = Navy
                    )
                    Text(
                        "Les noms de vos clients et fournisseurs sont remplacés par des codes avant l'envoi. Vos coordonnées, " +
                            "NIF, notes et écritures détaillées ne sont jamais envoyés. Rien n'est enregistré sur le serveur.",
                        fontSize = 13.sp, color = Muted, modifier = Modifier.padding(top = 6.dp)
                    )
                    Text(
                        "L'assistant lit vos données mais ne modifie rien. Il nécessite Internet ; sans connexion, MadaGestion " +
                            "reste utilisable. Vous pouvez retirer cet accord à tout moment ici.",
                        fontSize = 13.sp, color = Muted, modifier = Modifier.padding(top = 6.dp)
                    )
                }
                PrimaryButton("J'accepte", { svc.setConsent(true); consent = true }, Modifier.fillMaxWidth())
            }

            else -> {
                Text(
                    "Nécessite Internet · lecture seule · ne modifie aucune donnée",
                    fontSize = 11.sp, color = Muted, modifier = Modifier.padding(horizontal = 16.dp)
                )
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (messages.isEmpty()) {
                        item {
                            Text(
                                "Exemples : « Quel est mon chiffre d'affaires cette année ? », « Quels clients me doivent de l'argent ? », " +
                                    "« Quels articles sont à zéro en stock ? », « Y a-t-il des anomalies à regarder ? »",
                                fontSize = 13.sp, color = Muted
                            )
                        }
                    }
                    items(messages) { Bubble(it) }
                    if (busy) item { Text("L'assistant réfléchit…", fontSize = 13.sp, color = Muted) }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = input, onValueChange = { input = it },
                        label = { Text("Votre question") }, modifier = Modifier.weight(1f), maxLines = 3
                    )
                    PrimaryButton("Envoyer", {
                        val q = input
                        input = ""
                        vm.act<Unit> { svc.ask(vm.requireCompany(), q) }
                    }, enabled = !busy && input.isNotBlank())
                }
                TextButton(onClick = { svc.setConsent(false); consent = false }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text("Retirer mon accord", fontSize = 12.sp, color = Muted)
                }
            }
        }
    }
}

@Composable
private fun Bubble(m: ChatMessage) {
    val (bg, fg, align) = when (m.role) {
        ChatRole.USER -> Triple(Color(0xFFE7F3F2), Navy, Alignment.End)
        ChatRole.ASSISTANT -> Triple(Color.White, Navy, Alignment.Start)
        ChatRole.ERROR -> Triple(Color(0xFFFEECEB), Danger, Alignment.Start)
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = if (align == Alignment.End) Alignment.CenterEnd else Alignment.CenterStart) {
        Card(colors = CardDefaults.cardColors(containerColor = bg), shape = RoundedCornerShape(14.dp)) {
            Text(m.display, color = fg, fontSize = 14.sp, modifier = Modifier.padding(12.dp))
        }
    }
}
