package mg.madagestion.domain.update

import android.content.Context
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mg.madagestion.BuildConfig
import org.json.JSONObject

/** Une version plus récente que celle installée. */
data class UpdateInfo(val version: String, val notes: String, val downloadUrl: String)

/** Comparaison de numéros de version du type « v0.5.1 » ou « 0.10.0 ». */
object Versions {
    fun parse(v: String): List<Int> =
        v.trim().trimStart('v', 'V').substringBefore('-').substringBefore('+')
            .split('.').map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }

    fun isNewer(remote: String, local: String): Boolean {
        val r = parse(remote)
        val l = parse(local)
        for (i in 0 until maxOf(r.size, l.size)) {
            val a = r.getOrElse(i) { 0 }
            val b = l.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }
}

/**
 * Cherche la dernière Release publique du dépôt GitHub. Ne télécharge ni n'installe rien :
 * l'utilisateur est simplement dirigé vers le fichier APK, qu'il ouvre lui-même.
 * Seule information envoyée : la requête HTTPS vers api.github.com (comme tout accès web).
 */
class UpdateChecker(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("updates", Context.MODE_PRIVATE)

    /** Dernière version trouvée lors d'une vérification précédente, si elle est encore plus récente que celle installée. */
    fun cached(): UpdateInfo? {
        val v = prefs.getString("version", null) ?: return null
        val url = prefs.getString("url", null) ?: return null
        if (!Versions.isNewer(v, BuildConfig.VERSION_NAME)) return null
        return UpdateInfo(v, prefs.getString("notes", "").orEmpty(), url)
    }

    /** Vérification automatique : au plus toutes les 12 heures. */
    fun isDue(): Boolean = System.currentTimeMillis() - prefs.getLong("last_check", 0L) > CHECK_INTERVAL_MS

    /** @return la mise à jour disponible, ou null si l'application est à jour. @throws IOException si la vérification échoue. */
    suspend fun fetch(): UpdateInfo? = withContext(Dispatchers.IO) {
        val conn = URL(LATEST_URL).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "MadaGestion-Android")
            val code = conn.responseCode
            if (code == 404) { // aucune Release publiée pour l'instant
                save(null)
                return@withContext null
            }
            if (code !in 200..299) throw IOException("HTTP $code")
            val json = JSONObject(conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
            val tag = json.optString("tag_name", "")
            if (tag.isBlank() || !Versions.isNewer(tag, BuildConfig.VERSION_NAME)) {
                save(null)
                return@withContext null
            }
            val assets = json.optJSONArray("assets")
            var apk = ""
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                        apk = a.optString("browser_download_url", "")
                        break
                    }
                }
            }
            val url = apk.ifBlank { json.optString("html_url", "") }
            // On n'ouvre que des adresses du dépôt MadaGestion.
            if (!url.startsWith(TRUSTED_PREFIX)) {
                save(null)
                return@withContext null
            }
            val info = UpdateInfo(tag.trimStart('v', 'V'), json.optString("body", "").trim(), url)
            save(info)
            info
        } finally {
            conn.disconnect()
        }
    }

    private fun save(info: UpdateInfo?) {
        prefs.edit().apply {
            putLong("last_check", System.currentTimeMillis())
            if (info == null) { remove("version"); remove("notes"); remove("url") }
            else { putString("version", info.version); putString("notes", info.notes); putString("url", info.downloadUrl) }
        }.apply()
    }

    companion object {
        private const val REPO = "marianorandremampionona9-cmd/AI-addin"
        private const val LATEST_URL = "https://api.github.com/repos/$REPO/releases/latest"
        private const val TRUSTED_PREFIX = "https://github.com/$REPO/"
        private const val CHECK_INTERVAL_MS = 12L * 60 * 60 * 1000
    }
}
