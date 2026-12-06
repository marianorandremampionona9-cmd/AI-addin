# MadaGestion

Application Android de gestion et de comptabilité pour PME malgaches. Elle fonctionne hors ligne : les données restent sur le téléphone (Room / SQLite). Une version Windows existe dans le dépôt `GGPC` et utilise le même moteur comptable.

![Logo](docs/logo.png)

## Version 0.6.0

Clôture d'exercice. Toutes les écritures sont passées dans le journal des opérations diverses (OD), sauf le report à nouveau (journal d'à-nouveaux).

| Fonction | Où la trouver | Écriture générée |
| --- | --- | --- |
| Inventaire physique : on saisit la quantité comptée, seuls les écarts sont passés en ajustements de stock (coût moyen pondéré) | Comptabilité > Clôture > Inventaire | Écart positif : D 311 / C 6037 · Écart négatif : D 6037 / C 311 |
| Charge à payer (facture non parvenue) | Clôture > Régularisations | D compte de charge (classe 6) / C 408 |
| Produit à recevoir (non encore facturé) | Clôture > Régularisations | D 418 / C compte de produit (classe 7) |
| Charge constatée d'avance | Clôture > Régularisations | D 486 / C compte de charge (classe 6) |
| Produit constaté d'avance | Clôture > Régularisations | D compte de produit (classe 7) / C 487 |
| Dotation aux amortissements (montant saisi à la main) | Clôture > Régularisations | D 681 / C compte 28… |
| Extourne automatique des quatre régularisations ci-dessus, au 01/01 suivant (case cochée par défaut) | Clôture > Régularisations | Écriture inverse au 01/01 |
| Clôture de l'exercice : solde des classes 6 et 7, puis verrouillage des périodes de l'année | Comptabilité > Clôture | Chaque produit débité, chaque charge créditée ; bénéfice : C 120 · perte : D 129 |
| Report à nouveau, au 01/01 suivant | Clôture > Reporter le résultat | Bénéfice : D 120 / C 110 · Perte : D 119 / C 129 |
| Annulation de la clôture : contrepassation des écritures de clôture et de report, réouverture des périodes | Clôture > Annuler la clôture | Écritures inverses |

Contrôles avant la clôture : écritures en brouillon, compte d'attente 471 non soldé, balance équilibrée. Un contrôle en erreur bloque la clôture.

Règles :
- L'écriture de clôture est exclue du compte de résultat de l'exercice, qui continue d'afficher les produits et les charges de l'année. Le compte de résultat repart donc à zéro chaque année.
- Le bilan place toujours les comptes de classe 1 au passif : une perte (119 ou 129 débiteur) y apparaît en négatif.
- Les comptes 408, 418, 486, 487, 120, 129, 110 et 119 sont créés automatiquement s'ils manquent.
- Les montants des régularisations sont saisis à la main : l'application ne détecte pas les factures manquantes ni les charges qui chevauchent deux exercices.
- Pas de base de données modifiée : la base reste en version 2.

## Version 0.5.1

| Fonction | Détail |
| --- | --- |
| Publicité AdMob (bannière) | APK de test (debug) : identifiants de test Google. APK publié (release) : vrais identifiants. Les identifiants sont définis par type de compilation dans `app/build.gradle.kts` |
| Vérification des mises à jour | Au lancement (au plus une fois toutes les 12 h) et dans Paramètres. Interroge la dernière Release GitHub du dépôt `AI-addin`, compare les numéros de version et propose le téléchargement. L'installation reste manuelle |
| Signature de l'APK publié | Clé privée, hors du dépôt, fournie au workflow par les secrets GitHub |

## Version 0.5.0

| Fonction | Où la trouver |
| --- | --- |
| Restauration d'une sauvegarde (téléphone ou PC Windows) avec copie de sécurité automatique | Paramètres > Restauration |
| Écran de bienvenue au premier lancement : reprendre une sauvegarde ou commencer à vide | Premier lancement |

La base reste en version 2 : une sauvegarde de la 0.4.0 ou de MadaGestion pour Windows se restaure telle quelle.
Changer d'appareil : sauvegarder, déplacer le fichier `.db`, restaurer. Un seul appareil actif à la fois.

## Version 0.4.0

| Fonction | Écriture générée |
| --- | --- |
| Transport et frais annexes saisis sur la facture, avec « Qui a payé ces frais ? » (celui qui a payé en est crédité) | Vente, payé par l'entreprise : D 624 / C 53 · Vente, payé par le client : D 624, déduit du D 411 · Achat, facturé par le fournisseur : D 624, ajouté au C 401 · Achat, payé par l'entreprise : D 624 / C 53 |
| Avance d'un client ou à un fournisseur : la part d'un règlement non imputée | Encaissement : D 53 / C 419 · Décaissement : D 409 / C 53 |
| Avance déduite à la validation de la facture (interrupteur « Déduire l'avance ») | Vente : D 411 + D 419 / C 707 · Achat : D 607 / C 401 + C 409 |
| Avance imputée plus tard depuis le règlement | D 419 / C 411, ou D 401 / C 409 |
| Achats de marchandises stockées | D 607 / C 401, et entrée en stock D 311 / C 6037 |
| Avoir avec retour des marchandises : imputé d'office sur sa facture, qui devient « Soldée » | Retour client : D 707 / C 411 et D 311 / C 6037 · Retour fournisseur : D 401 / C 607 et D 6037 / C 311 |

Le solde d'un tiers réunit son compte collectif et ses avances (411 + 419, 401 + 409).
La base passe en version 2 : les données de la 0.3.0 sont conservées (colonnes ajoutées par migration). Le schéma est exporté dans `app/schemas/`.

## Version 0.3.0

| Fonction | Où la trouver |
| --- | --- |
| Situation initiale (bilan d'ouverture : comptes, créances, dettes, stock) | Accueil > Situation initiale, ou Paramètres |
| Frais (transport, manutention…) et ristournes rattachés à un client ou à un fournisseur | Tiers > fiche du tiers > « + Frais » / « + Ristourne » |
| Compte du tiers : facturé, frais, ristournes, déjà réglé, solde exact | Tiers > fiche du tiers |
| Avance d'un client ou à un fournisseur | Fiche du tiers > « Encaisser un règlement ou une avance » |
| Paiement au comptant à la validation d'une vente ou d'un achat | Facture > « Réglé au comptant » |
| Factures et avoirs dans des onglets séparés | Ventes et Achats |
| Export Excel des rapports (balance, résultat, bilan, grand livre, tiers) | Rapports > « Exporter Excel » |
| Logo de l'application | Icône du lanceur |

Fonctions déjà présentes : écritures équilibrées et verrouillées, périodes clôturables, numérotation sans trou, contrepassation, factures et avoirs, règlements imputés, stock au CUMP, 12 contrôles d'intégrité, sauvegarde de la base.

## Organisation du code

```
app/src/main/java/mg/madagestion
├── MainActivity.kt
├── core/            Montants exacts (BigDecimal), identifiants, erreur métier
├── data/
│   ├── model/       Entités Room (tables)
│   ├── dao/         Accès aux tables
│   └── AppDatabase.kt, Converters.kt
├── domain/          Règles métier, sans dépendance à l'interface
│   ├── accounting/  Moteur comptable, plan comptable, situation initiale
│   ├── invoicing/   Factures et avoirs, règlement au comptant
│   ├── payment/     Règlements et imputations
│   ├── party/       Compte des tiers, frais et ristournes
│   ├── stock/       Stock au coût moyen pondéré, inventaire physique
│   ├── closing/     Clôture d'exercice, report à nouveau, régularisations
│   ├── report/      Rapports, export CSV et Excel
│   ├── control/     Contrôles d'intégrité
│   ├── update/      Vérification des mises à jour (Releases GitHub)
│   └── assistant/   Assistant IA (appelle un serveur, la clé Gemini n'est jamais dans l'application)
└── ui/              Écrans Jetpack Compose
    ├── components/  Composants partagés (pages, champs, boutons, dialogues)
    ├── navigation/  Écrans et pile de navigation
    ├── theme/, format/
    └── un dossier par module : dashboard, invoice, payment, party, stock, accounting,
                                closing, report, control, assistant, settings
```

Les dépendances vont dans un seul sens : `ui` → `domain` → `data` → `core`.
Toute règle comptable est appliquée dans `domain`, jamais dans un écran.

## Compiler l'APK

- **GitHub** : chaque envoi sur la branche `main` lance la compilation (`.github/workflows/main.yml`). Les APK se téléchargent dans l'onglet Actions :
  - APK de test (debug, publicités de test) : `MadaGestion-<version>-test.apk` ;
  - APK publié (release, signé, vraies publicités) : `MadaGestion-<version>.apk`.
- **Publier une version** : mettre à jour `versionCode` et `versionName` dans `app/build.gradle.kts`, puis créer un tag `v<version>` (par exemple `v0.6.0`). Le workflow crée alors une Release GitHub avec l'APK signé : c'est elle que le vérificateur de mises à jour interroge.
- **Android Studio** : ouvrir le dossier, puis Build > Build APK(s).
- **Terminal** : `gradle assembleDebug`. L'APK est dans `app/build/outputs/apk/debug/`.

Tests unitaires : `gradle testDebugUnitTest`.

### Signature

- Les APK de test sont signés avec la clé `app/debug.keystore`, fournie dans le projet : un nouvel APK de test s'installe par-dessus le précédent en conservant les données.
- L'APK publié est signé avec une clé privée qui n'est **jamais** dans le dépôt. Le workflow la lit dans les secrets GitHub (Settings > Secrets and variables > Actions) : `KEYSTORE_BASE64` (le fichier `.jks` encodé en base64), `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
- Sauvegarder la clé et ses mots de passe à plusieurs endroits sûrs : sans elle, plus aucune mise à jour ne peut s'installer par-dessus les versions déjà distribuées.
- Un APK de test et un APK publié n'ont pas la même signature : on ne les installe pas l'un par-dessus l'autre sans désinstaller.

## Base de données

Le schéma n'a pas changé depuis la 0.4.0 (version 2) : une base existante s'ouvre telle quelle.
Au premier lancement de la 0.3.0, les deux nouveaux rôles comptables (frais refacturés aux clients, frais accessoires sur achats) sont ajoutés automatiquement, avec le compte 624 s'il manque.

## Limites connues

- Frais et ristournes sur tiers enregistrés sans TVA.
- Le bilan est une situation simplifiée (soldes des classes 1 à 5), pas un bilan légal.
- Une situation initiale qui a fait entrer du stock ne s'annule pas en un geste : elle se corrige par ajustements de stock et écriture d'opérations diverses.
- Clôture : les montants des charges à payer, produits à recevoir et charges ou produits constatés d'avance sont saisis à la main. Les amortissements ne sont pas calculés automatiquement, et il n'y a ni provisions, ni calcul de l'impôt sur les bénéfices, ni affectation du résultat en réserves ou dividendes (seul le report à nouveau est prévu).
- Les données ne sont pas chiffrées sur le téléphone : le verrouillage de l'application et le chiffrement de la base sont à venir.
- Mise à jour : l'installation d'une nouvelle version reste manuelle (téléchargement puis installation de l'APK).

Faire valider le paramétrage comptable, le bilan d'ouverture et les écritures de clôture par un expert-comptable avant une tenue réelle. Faire une sauvegarde avant chaque clôture.
