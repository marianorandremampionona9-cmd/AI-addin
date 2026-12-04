package mg.madagestion.domain.assistant

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mg.madagestion.core.BusinessException
import org.json.JSONArray
import org.json.JSONObject

/** Un échange précédent, tel qu'envoyé (donc déjà pseudonymisé). */
data class WireTurn(val fromUser: Boolean, val text: String)

/** Seul point de l'application qui parle au réseau pour l'assistant. */
interface AssistantGateway {
    /** @throws BusinessException avec un message prêt à afficher. */
    suspend fun ask(question: String, context: JSONObject, history: List<WireTurn>): String
}

/** Appelle le point d'accès sécurisé décrit dans assistant-backend/ (HTTPS obligatoire, aucune clé Gemini ici). */
class HttpAssistantGateway(
    private val endpoint: String,
    private val appKey: String,
    private val installId: String
) : AssistantGateway {

    override suspend fun ask(question: String, context: JSONObject, history: List<WireTurn>): String =
        withContext(Dispatchers.IO) {
            if (!endpoint.startsWith("https://")) throw BusinessException("L'adresse de l'assistant doit être en HTTPS.")
            val body = JSONObject()
                .put("question", question)
                .put("context", context)
                .put(
                    "history",
                    JSONArray(history.map { JSONObject().put("role", if (it.fromUser) "user" else "assistant").put("text", it.text) })
                )
                .toString()

            val conn = URL(endpoint).openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 15_000
                conn.readTimeout = 60_000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.setRequestProperty("X-App-Key", appKey)
                conn.setRequestProperty("X-Install-Id", installId)
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (code !in 200..299) throw BusinessException(messageFor(code))
                val answer = try {
                    JSONObject(text).optString("answer", "")
                } catch (e: Exception) {
                    ""
                }
                if (answer.isBlank()) throw BusinessException("L'assistant n'a pas renvoyé de réponse. Réessayez.")
                answer
            } catch (e: IOException) {
                throw BusinessException("Connexion à l'assistant impossible. Vérifiez votre connexion Internet.")
            } finally {
                conn.disconnect()
            }
        }

    private fun messageFor(code: Int): String = when (code) {
        400, 413 -> "La demande a été refusée par l'assistant (question ou données trop volumineuses)."
        401, 403 -> "Accès à l'assistant refusé pour cette installation."
        429 -> "Limite d'utilisation de l'assistant atteinte. Réessayez plus tard."
        else -> "L'assistant est momentanément indisponible (erreur $code). Le reste de MadaGestion n'est pas affecté."
    }
}
