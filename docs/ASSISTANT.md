# Assistant Gemini (extension facultative)

Ajout **en lecture seule** : il n'écrit jamais dans la base et ne modifie aucune règle comptable.
Sans configuration (`AssistantConfig.ENDPOINT_URL` vide), il est inactif et rien ne sort de l'appareil.

- `domain/assistant/ContextBuilder` : prépare l'extrait de chiffres à partir de `Reports`, `PartyAccountService`, `Controls` (aucun calcul nouveau).
- `domain/assistant/Pseudonymizer` : remplace les noms de tiers par des codes avant l'envoi, les remet à l'affichage.
- `domain/assistant/AssistantGateway` : seul appel réseau, vers `assistant-backend/` (HTTPS, aucune clé Gemini dans l'APK).
- `domain/assistant/AssistantService` : accord de l'utilisateur, test de connexion, conversation locale.
- `ui/assistant/AssistantScreen` : écran, accessible depuis l'accueil (carte « Assistant »).
- `assistant-backend/` : serveur sans état qui détient la clé Gemini et limite l'usage.

Jamais envoyés : coordonnées (téléphone, e-mail, NIF, adresse), notes et libellés libres, lignes d'écriture, détails des contrôles.
Analytics reste en place et n'est pas utilisé par l'assistant.
