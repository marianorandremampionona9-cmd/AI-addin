# Point d'accès de l'assistant MadaGestion

Serveur minimal **sans état** entre l'application et Gemini. Il garde la clé Gemini, vérifie l'installation,
limite l'usage et ne conserve rien (ni données, ni questions, ni réponses ; journaux sans contenu).

## Variables d'environnement

| Variable | Rôle |
| --- | --- |
| `GEMINI_API_KEY` | Clé Gemini (à stocker comme secret, jamais dans le dépôt) |
| `GEMINI_MODEL` | Nom du modèle à utiliser (à choisir selon la documentation Google en vigueur) |
| `APP_KEY` | Même valeur que `AssistantConfig.APP_KEY` dans l'application |
| `DAILY_LIMIT` | Questions par installation et par jour (30 par défaut) |

## Lancer en local

    GEMINI_API_KEY=... GEMINI_MODEL=... APP_KEY=... node index.js

## Déployer (exemple Cloud Run)

    gcloud run deploy madagestion-assistant --source . --region <region> \
      --set-secrets GEMINI_API_KEY=gemini-key:latest --set-env-vars GEMINI_MODEL=<modele>,APP_KEY=<cle>

Puis renseigner l'URL `https://…/ask` dans `AssistantConfig.ENDPOINT_URL`.

## Limites à connaître

- Les quotas sont en mémoire : chaque instance a ses propres compteurs et ils sont remis à zéro à chaque
  redémarrage. Pour la production, utilisez un compteur partagé ou une passerelle d'API avec quotas.
- `APP_KEY` est dans l'APK donc extractible : elle ne protège que contre l'usage occasionnel.
  La vraie protection est le quota par installation et le plafond de dépense côté Google Cloud.
- Vérifiez les conditions d'utilisation des données de l'offre Gemini choisie (conservation, entraînement, région).
