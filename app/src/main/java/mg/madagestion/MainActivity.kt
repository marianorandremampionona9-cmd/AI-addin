package mg.madagestion

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import mg.madagestion.ads.Ads
import mg.madagestion.ui.MadaGestionRoot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ads.start(this)
        setContent { MadaGestionRoot() }
    }
}
