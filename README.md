# Test gilets CNPA — application Android native

Portage Kotlin natif de la web app « Test gilets CNPA — saisie au bac ».
Conforme au cahier des charges « Scope — Application Android native ».

## Contraintes imposées (cahier des charges)

- `applicationId` : **fr.ydel.gilets** — ne jamais changer.
- Nom visible : **Test gilets**.
- **Hors ligne** : aucune permission Internet, aucun Play Services.
- Scan code-barres : **zxing-android-embedded** (gilets Silh — le code scanné
  est recherché en correspondance exacte OU comme contenu de la valeur lue ;
  l'ID club, ex. 55-25, matche aussi).
- Téléphone de test : **Crosscall Core-X7** (depuis le 12/12/2026, remplace le
  Core-Z5 : Android 16, écran 800 nits, tactile mouillé/ganté, 4 boutons
  physiques) → UI très contrastée, gros boutons, jamais
  d'information portée par la couleur seule (symboles ✓/✗ + mots OK/HS).
- **Keystore à générer et conserver dès le PREMIER build signé.**

## Deux modes de protocole

- **Banc poulie** (défaut) : la lecture peson (kg) EST la flottabilité → N = kg × 9,8.
- **Ancien protocole** : flottabilité = (Lest − Test) × 9,8, Test = lecture en ×100 g.
- Boutons **HS sans lecture** : « HS — coule » en mode poulie, « HS — flotte »
  en ancien → « - » dans la colonne Test, non conforme d'office.

## Feuille de campagne

- **Plus de CSV embarqué** (décision 12/12/2026) : la feuille vient de
  **Stagadon** — bouton « Feuille de campagne gilets » sur la page flotte
  catégorie gilets (`/export/campagne-gilets.csv`), générée depuis la base
  (gilets actifs, Lest pré-rempli à 110, colonnes de test vides).
- Importer cette feuille dans l'app (bouton IMPORTER — sélecteur de
  fichiers SAF). **L'APK n'est jamais recompilé** pour une nouvelle campagne.
  Format : séparateur `;`, UTF-8 avec BOM, colonnes
  `Modèle;ID canonique;ID club;Test (Visu ou ×100g);Lest (×100g);Flotta (N);Flotta évaluée N;Δ (N);Constat`.
- La liste **RESTANTS** (gilets non testés, groupés par modèle) permet de
  sélectionner un gilet sans scanner.

## Résultats et export

- Stockage local (équivalent localStorage) : `filesDir/resultats.json`.
- Un gilet re-testé remplace sa ligne précédente.
- **EXPORTER RÉSULTATS CSV** : le format exact des campagnes + colonne
  Horodatage, uniquement les gilets testés.
- **EXPORTER LA FEUILLE COMPLÈTE** (v1.1) : la feuille importée avec les
  résultats injectés ligne par ligne ; les gilets non testés gardent leurs
  colonnes vides. C'est le fichier à réinjecter dans le suivi de campagne.

## Navigation (v1.2, 13/12/2026)

- Deux pages, onglets en haut : **SAISIE** (test au bac) et **☰ MENU**.
- Sur ☰ MENU : IMPORTER FEUILLE CSV, EXPORTER RÉSULTATS CSV, EXPORTER LA
  FEUILLE COMPLÈTE, RÉINITIALISER LES RÉSULTATS, rapport de crash.
  Déplacé hors de la page de saisie car le clavier logiciel masquait les
  boutons en bas de l'écran de saisie.

## v1.3 (13/12/2026)

- Import CSV : le sélecteur SAF filtre désormais en `*/*` — sur Android 16
  (Core-X7), un filtre MIME `text/csv` grisait les fichiers .csv dans le
  sélecteur. Le parseur valide le contenu à l'import.

## Build

1. Ouvrir le dossier dans **Android Studio** (Koala ou plus récent).
2. Laisser Gradle synchroniser (JDK 17 requis).
3. `Build > Generate Signed Bundle/APK` → **créer le keystore maintenant**
   et l'archiver (perte = fin des mises à jour pour les installations
   existantes). Sideload APK sur le Core-Z5.

### Installer un APK debug produit par la CI

⚠ **Chaque APK debug de la CI a une signature différente** (clé debug
éphémère générée sur le runner). Android refuse la mise à jour d'une appli
par un APK signé autrement — erreur « Appli non installée ». Donc :

1. **Désinstaller** l'appli « Test gilets » déjà présente sur le téléphone ;
2. l'artefact GitHub est un **`.zip`** : le dézipper, c'est l'APK
   (`app-debug.apk`) qui s'installe, pas le zip ;
3. installer l'APK.

Ce problème disparaît avec les APK release : le keystore (secret) est
stable, les mises à jour s'installent par-dessus la version précédente.

## Compilation par GitHub (GitHub Actions)

À chaque push sur `main` (ou déclenchement manuel dans l'onglet **Actions**),
`.github/workflows/build-apk.yml` compile le projet sur une machine GitHub et
publie l'APK en **artefact téléchargeable** (30 jours de rétention) :

- **apk-debug** : toujours produit, installable directement — aucun réglage.
- **apk-release** : signé, uniquement si les secrets du dépôt sont définis.

Mise en place de la signature release (une seule fois) :

1. Générer le keystore **et le conserver hors du dépôt** (perte = pas de
   mise à jour possible pour les APK déjà installés) :
   `keytool -genkey -v -keystore test-gilets.keystore -alias gilets -keyalg RSA -keysize 2048 -validity 10000`
2. Dans Settings > Secrets and variables > Actions du dépôt, ajouter :
   - `KEYSTORE_B64` : `base64 -w0 test-gilets.keystore` (le keystore encodé)
   - `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`
3. Pousser : l'APK signé apparaît en artefact du run.

Note : le keystore ne transite jamais en clair ; il est décodé uniquement
sur la machine de build, jetée après le run.

Distribution Play Store / F-Droid : possible plus tard, pas pour l'hiver.

## Structure




