package mg.madagestion.ads

import android.app.Activity
import android.content.Context
import com.google.android.gms.ads.MobileAds
import mg.madagestion.BuildConfig
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Publicité AdMob. Les pubs ne sont demandées qu'après le message de consentement (UMP) lorsque la loi l'exige.
 * Sans connexion, ou si le consentement est refusé, rien ne s'affiche et l'application n'est pas affectée.
 *
 * Les versions de test (debug) utilisent les identifiants de TEST de Google : aucune vraie pub, aucun risque
 * pour le compte AdMob. Seule la version publiée (release) utilise les vrais identifiants.
 */
object Ads {
    /** Test en debug, réel en release : défini dans app/build.gradle.kts. */
    val BANNER_UNIT_ID: String = BuildConfig.ADMOB_BANNER_ID

    private val initStarted = AtomicBoolean(false)
    private val started = AtomicBoolean(false)
    private val _ready = MutableStateFlow(false)

    /** Vrai quand le SDK est initialisé et que l'on a le droit de demander des pubs. */
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    fun start(activity: Activity) {
        if (!started.compareAndSet(false, true)) return
        val info = UserMessagingPlatform.getConsentInformation(activity)
        info.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                    if (info.canRequestAds()) initialize(activity)
                }
            },
            {
                // Échec du message (hors ligne par exemple) : on n'affiche des pubs que si un accord existe déjà.
                if (info.canRequestAds()) initialize(activity)
            }
        )
        // Accord déjà obtenu lors d'un lancement précédent : on peut démarrer tout de suite.
        if (info.canRequestAds()) initialize(activity)
    }

    private fun initialize(context: Context) {
        if (!initStarted.compareAndSet(false, true)) return
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            MobileAds.initialize(app) { _ready.value = true }
        }
    }
}
