package mg.madagestion.domain.assistant

/**
 * Réglages de l'assistant. Tant que [ENDPOINT_URL] est vide, l'assistant est « non configuré » :
 * l'écran l'indique et rien ne sort de l'appareil. Le reste de MadaGestion n'en dépend pas.
 *
 * [APP_KEY] est une clé d'application légère, extractible de l'APK : elle ne remplace pas
 * les quotas du serveur. Ne mettez JAMAIS la clé Gemini ici.
 */
object AssistantConfig {
    /** Adresse HTTPS du point d'accès (voir assistant-backend/). Exemple : https://assistant-xxxx.a.run.app/ask */
    const val ENDPOINT_URL = "https://ai-addin.onrender.com/ask"

    const val APP_KEY = "c554902d07d8778adbbf046bfc1c670d199ff3ee23e35c94"

    /** Nombre maximal d'échanges précédents renvoyés avec la question. */
    const val MAX_HISTORY = 6

    const val MAX_QUESTION_CHARS = 500

    /** Au-delà, le contexte est refusé plutôt qu'envoyé. */
    const val MAX_CONTEXT_CHARS = 60_000
}
