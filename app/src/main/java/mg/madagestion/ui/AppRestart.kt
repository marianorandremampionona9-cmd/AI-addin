package mg.madagestion.ui

import android.content.Context
import android.content.Intent

object AppRestart {
    /** Relance l'application depuis le début puis arrête le processus actuel (les données restaurées sont alors chargées). */
    fun relaunchAndExit(context: Context) {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            context.startActivity(intent)
        }
        Runtime.getRuntime().exit(0)
    }
}
