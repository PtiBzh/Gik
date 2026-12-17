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
- Bouton rouge **HS VISUEL** (décision 13/12/2026) : déchirure, clip cassé ou
  norme illisible — **pas** un constat de coule/flotte (ça se lit au peson).
  Un détail est obligatoire à la confirmation (chips + « autre détail ») :
  il est écrit dans Constat sous la forme « HS — {détail} », avec « - » dans
  Test, non conforme d'office.

## Feuille de campagne

- **Plus de CSV embarqué** (décision 12/12/2026) : la feuille vient de
  **Stagadon** — bouton « Feuille de campagne gilets » sur la page flotte
  catégorie gilets (`/export/campagne-gilets.csv`), générée depuis la base
  (gilets actifs, Lest pré-rempli à 110, colonnes de test vides).
- Importer cette feuille dans l'app (bouton IMPORTER — sélecteur de
  fichiers SAF). **L'APK n'est jamais recompilé** pour une nouvelle campagne.
  Format : séparateur `;`, UTF-8 avec BOM, colonnes
  `Modèle;ID canonique;ID club;Test (Visu ou ×100g);Lest (×100g);Flotta (N);Flotta évaluée N;Δ (N);Constat;Année;Flotta N-1 (N)` — « Année » ajoutée en 10e colonne le 16/12/2026, « Flotta N-1 (N) » en 11e le 17/12/2026 (rétrocompatible : une feuille sans ces colonnes marche encore).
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

## Navigation (v1.2 → v1.4, 13/12/2026)

- Trois pages, onglets en haut : **SAISIE** (test au bac), **➕ NOUVEAU**
  (gilets neufs) et **☰ MENU**.
- Sur ☰ MENU : IMPORTER FEUILLE CSV, EXPORTER RÉSULTATS CSV, EXPORTER LA
  FEUILLE COMPLÈTE, EXPORTER NOUVEAUX GILETS CSV, RÉINITIALISER LES
  RÉSULTATS, rapport de crash. Hors de la page de saisie car le clavier
  logiciel masquait les boutons en bas de l'écran de saisie.
- `windowSoftInputMode="adjustResize"` (v1.4) : en saisie, le clavier fait
  remonter la page au lieu de masquer la moitié de l'écran.

## Page ➕ NOUVEAU et export « nouveaux gilets » (v1.4, 13/12/2026)

- Saisie d'un **gilet neuf** hors campagne : modèle (chips des modèles de la
  feuille + saisie libre), ID canonique (champ ou SCAN), ID club (facultatif).
- **Un des deux IDs suffit** : un gilet sans n° de série est accepté avec son
  seul ID club (comme Ultim/Spinlock).
- Liste des gilets en attente, supprimable ligne par ligne.
- **EXPORTER NOUVEAUX GILETS CSV** (menu) : `nouveaux-gilets.csv`, format
  `Modèle;ID canonique;ID club;Horodatage`, importé côté Stagadon via le
  bouton « Importer nouveaux gilets (CSV Gik) » (`/fleet/import/nouveaux`).

## v1.3 (13/12/2026)

- Import CSV : le sélecteur SAF filtre désormais en `*/*` — sur Android 16
  (Core-X7), un filtre MIME `text/csv` grisait les fichiers .csv dans le
  sélecteur. Le parseur valide le contenu à l'import.

## v1.4 (13/12/2026)

- Page **➕ NOUVEAU** + export `nouveaux-gilets.csv` séparé (voir ci-dessus).
- Bouton rouge = **HS VISUEL** avec détail obligatoire (déchirure / clip
  cassé / norme illisible / autre) — Constat = « HS — {détail} ».
- `adjustResize` : le clavier ne masque plus la page de saisie.

## v1.5 (13/12/2026)

- Page ➕ NOUVEAU : taper un n° de série dans « ID canonique » **filtre les chips
  de modèles** affichés au-dessus (seuls les modèles des gilets de la feuille
  dont l'ID canonique contient la saisie restent proposés ; champ vide = tous
  les modèles, comme avant).

## Build

1. Ouvrir le dossier dans **Android Studio** (Koala ou plus récent).
2. Laisser Gradle synchroniser (JDK 17 requis).
3. `Build > Generate Signed Bundle/APK` → **créer le keystore maintenant**
   et l'archiver (perte = fin des mises à jour pour les installations
   existantes). Sideload APK sur le Core-X7.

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

## Historique des versions

- **17/12/2026 (Yann) — différence avec l'année précédente** : la feuille Stagadon ajoute « Flotta N-1 (N) » en 11e colonne (flottabilité mesurée de la dernière campagne connue, stockée en base Stagadon — migration 0034). Gik l'affiche sur la carte gilet (« Flottabilité année précédente : 73,5 N ») et le bandeau verdict ajoute « N-1 : 73,5 N (Δ +2,1 N) ». Rétrocompatible : une feuille sans cette colonne n'affiche rien. v2.1 (versionCode 12).
- **16/12/2026 (Yann) — colonne « Année »** : la feuille campagne Stagadon ajoute « Année » en 10e colonne (après Constat, extraite de la source d'entrée) ; Gik l'affiche sur la carte gilet à côté de la flottabilité nominale (« Flottabilité nominale : 50 N · Année 2025 · Lest : 110 »).
- **16/12/2026 (Yann) — ergonomie page SAISIE** : formulaire de test en zone fixe en haut (scan, banc, pesée, verdict, HS, VALIDER), liste **RESTANTS repliée** derrière « RESTANTS (n) » en bas (fini le scroll interminable). Onglets en `maxLines=1` (« ➕ NOUVEAU » ne passe plus à la ligne). Bancs : « BANC POULIE » / « ANCIEN BANC » + formule en petit, dernier choix mémorisé. **HS visuel = switch** placé avant le VALIDER (vert) : plus de bouton rouge collé à la validation, le panneau détail (déchirure / clip / norme / autre, obligatoire) se déplie sous le switch. Focus auto + clavier décimal sur la pesée après un SCAN ou un tap dans la liste RESTANTS (jamais pendant la saisie manuelle du n°). **Scan d'un n° inconnu** → bouton « ➕ N° INCONNU — L'AJOUTER » → page ➕ NOUVEAU pré-remplie (tous les modèles proposés + saisie libre), retour auto à la saisie après ajout.
- **v1.6 (15/12/2026, commit `d5f368a`)`** : focus continu au scan — `ScanActivity` custom (sous-classe `CaptureActivity`) qui force `CameraSettings.FOCUS_MODE_CONTINUOUS` + autoFocus, branchée via `setCaptureActivity` dans les 2 `ScanOptions` (saisie + ➕ nouveau). Constaté sur le Core-X7 : en mode scan la caméra restait floue (pas d'autofocus), l'appli appareil photo native focusse bien.
- v1.5 : le filtre des chips matche aussi quand la valeur scannée contient le S/N (comme la recherche).

## Structure




