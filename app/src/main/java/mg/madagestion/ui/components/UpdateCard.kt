package mg.madagestion.ui.components

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mg.madagestion.domain.update.UpdateInfo
import mg.madagestion.ui.theme.Muted
import mg.madagestion.ui.theme.Navy

/** Annonce une nouvelle version et ouvre son téléchargement ; l'installation reste faite par l'utilisateur. */
@Composable
fun UpdateCard(info: UpdateInfo, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    SurfaceCard(modifier = modifier) {
        Text("Nouvelle version ${info.version} disponible", fontWeight = FontWeight.Bold, color = Navy)
        if (info.notes.isNotBlank()) Text(info.notes.take(300), color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        PrimaryButton("Télécharger la mise à jour", {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.downloadUrl)))
            } catch (e: ActivityNotFoundException) {
                // Aucun navigateur : rien à faire, l'application continue de fonctionner.
            }
        }, Modifier.fillMaxWidth())
        Text(
            "Ouvrez ensuite le fichier téléchargé pour l'installer par-dessus : vos données sont conservées. " +
                "Faites une sauvegarde avant si vous avez un doute.",
            color = Muted, fontSize = 11.sp
        )
    }
}
