package mg.madagestion.domain.assistant

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import mg.madagestion.core.BusinessException
import mg.madagestion.core.newId
import mg.madagestion.data.AppDatabase
import mg.madagestion.domain.control.Controls
import mg.madagestion.domain.party.PartyAccountService
import mg.madagestion.domain.report.Reports

enum class ChatRole { USER, ASSISTANT, ERROR }

/** [display] est ce que voit l'utilisateur (vrais noms) ; [wire] est ce qui circule (codes à la place des noms). */
data class ChatMessage(val role: ChatRole, val display: String, val wire: String)

/**
 * Assistant en lecture seule : n'écrit JAMAIS dans la base.
 * Tout ce qui peut échouer (hors ligne, pas d'accord, serveur coupé) devient un message dans la conversation :
 * le reste de l'application n'est jamais touché.
 */
class AssistantService(
    context: Context,
    db: AppDatabase,
    reports: Reports,
    partyAccounts: PartyAccountService,
    controls: Controls,
    private val gatewayOverride: AssistantGateway? = null
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("assistant", Context.MODE_PRIVATE)
    private val builder = ContextBuilder(db, reports, partyAccounts, controls)
    private var pseudonymizer = Pseudonymizer()

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun isConfigured(): Boolean = gatewayOverride != null || AssistantConfig.ENDPOINT_URL.isNotBlank()

    /** Accord explicite de l'utilisateur pour l'envoi d'un extrait de ses chiffres (distinct d'Analytics). */
    fun hasConsent(): Boolean = prefs.getBoolean("consent_v1", false)

    fun setConsent(value: Boolean) {
        prefs.edit().putBoolean("consent_v1", value).apply()
        if (!value) clear()
    }

    fun isOnline(): Boolean {
        val cm = appContext.getSystemService(ConnectivityManager::class.java) ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun clear() {
        _messages.value = emptyList()
        pseudonymizer = Pseudonymizer()
    }

    private fun installId(): String =
        prefs.getString("install_id", null) ?: newId().also { prefs.edit().putString("install_id", it).apply() }

    private fun gateway(): AssistantGateway =
        gatewayOverride ?: HttpAssistantGateway(AssistantConfig.ENDPOINT_URL, AssistantConfig.APP_KEY, installId())

    private fun add(m: ChatMessage) {
        _messages.value = _messages.value + m
    }

    /** Pose une question. Ne lève jamais d'erreur d'affichage : elles deviennent des messages. */
    suspend fun ask(companyId: String, rawQuestion: String) {
        if (_busy.value) return
        val question = rawQuestion.trim()
        if (question.isEmpty()) return
        if (question.length > AssistantConfig.MAX_QUESTION_CHARS) {
            add(ChatMessage(ChatRole.ERROR, "La question est trop longue (${AssistantConfig.MAX_QUESTION_CHARS} caractères au plus).", ""))
            return
        }
        _busy.value = true
        try {
            if (!isConfigured()) throw BusinessException("L'assistant n'est pas encore configuré dans cette version.")
            if (!hasConsent()) throw BusinessException("Acceptez d'abord l'envoi d'un extrait de vos chiffres à l'assistant.")
            if (!isOnline()) throw BusinessException("Pas de connexion Internet : l'assistant en a besoin. Le reste de MadaGestion fonctionne hors ligne.")

            // Les codes de tiers doivent exister avant de masquer la question.
            val context = builder.build(companyId, question, pseudonymizer)
            val json = context.toString()
            if (json.length > AssistantConfig.MAX_CONTEXT_CHARS) throw BusinessException("Les données à envoyer sont trop volumineuses.")

            val hidden = pseudonymizer.hide(question)
            val history = _messages.value.filter { it.role != ChatRole.ERROR && it.wire.isNotEmpty() }
                .takeLast(AssistantConfig.MAX_HISTORY * 2)
                .map { WireTurn(it.role == ChatRole.USER, it.wire) }

            add(ChatMessage(ChatRole.USER, question, hidden))
            val answer = gateway().ask(hidden, context, history)
            add(ChatMessage(ChatRole.ASSISTANT, pseudonymizer.restore(answer), answer))
        } catch (e: CancellationException) {
            throw e
        } catch (e: BusinessException) {
            add(ChatMessage(ChatRole.ERROR, e.message ?: "Opération refusée.", ""))
        } catch (e: Exception) {
            add(ChatMessage(ChatRole.ERROR, "L'assistant n'a pas pu répondre : ${e.message ?: e.javaClass.simpleName}", ""))
        } finally {
            _busy.value = false
        }
    }
}
