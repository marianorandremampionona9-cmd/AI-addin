package mg.madagestion.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mg.madagestion.core.BusinessException
import mg.madagestion.data.BackupService
import mg.madagestion.ui.components.PrimaryButton
import mg.madagestion.ui.components.SecondaryButton
import mg.madagestion.ui.theme.Canvas
import mg.madagestion.ui.theme.Danger
import mg.madagestion.ui.theme.Muted
import mg.madagestion.ui.theme.Navy
import mg.madagestion.ui.theme.Teal

/** Premier lancement : démarrer à vide, ou reprendre les données d'une sauvegarde (téléphone ou PC). */
@Composable
fun WelcomeScreen(onStart: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            busy = true
            message = null
            scope.launch {
                val error: String? = withContext(Dispatchers.IO) {
                    try {
                        val cached = BackupService.copyToCache(context, uri)
                        val problem = BackupService.check(cached)
                        if (problem == null) BackupService.install(context, cached)
                        cached.delete()
                        problem
                    } catch (e: BusinessException) {
                        e.message
                    } catch (e: Exception) {
                        "Restauration impossible : ${e.message ?: e.javaClass.simpleName}"
                    }
                }
                busy = false
                if (error == null) onStart() else message = error
            }
        }
    }

    MaterialTheme(colorScheme = lightColorScheme(primary = Navy, secondary = Teal, background = Canvas)) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Bienvenue dans MadaGestion", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Navy)
                Text(
                    "Vous utilisez déjà MadaGestion sur un autre appareil ? Reprenez vos données à partir d'une sauvegarde " +
                        "(fichier .db). Sinon, commencez avec une entreprise vide.",
                    color = Muted, fontSize = 14.sp
                )
                PrimaryButton(
                    if (busy) "Restauration en cours…" else "Restaurer une sauvegarde",
                    { picker.launch(arrayOf("*/*")) },
                    Modifier.fillMaxWidth(),
                    enabled = !busy
                )
                SecondaryButton("Commencer avec une nouvelle entreprise", { if (!busy) onStart() }, Modifier.fillMaxWidth())
                message?.let { Text(it, color = Danger, fontSize = 13.sp) }
            }
        }
    }
}
