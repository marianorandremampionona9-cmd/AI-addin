package mg.madagestion.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import mg.madagestion.data.BackupService

/**
 * Point d'entrée de l'interface. Tant qu'aucune base n'existe (premier lancement), l'écran de bienvenue
 * propose de reprendre une sauvegarde : l'application n'ouvre et ne crée la base qu'ensuite.
 */
@Composable
fun MadaGestionRoot() {
    val context = LocalContext.current
    var welcome by rememberSaveable { mutableStateOf(!BackupService.databaseExists(context)) }
    if (welcome) WelcomeScreen(onStart = { welcome = false }) else MadaGestionApp()
}
