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

## Protocole de mesure

- **Banc poulie** (seul protocole proposé depuis la v2.2) : la lecture nette
  est convertie en kg, la tare est déduite, puis N = kg nets × 9,8.
- **Ancien protocole** : le code `(Lest − Test) × 9,8` est conservé dans
  `Protocole` et dans la lecture des anciens résultats, mais son sélecteur est
  retiré de l'interface en v2.2. Les nouveaux tests sont toujours en mode poulie.
- **EIF3 depuis la v2.5** : trois contrôles distincts sont obligatoires.
  1. visuel (tissu, coutures, fermetures/boucles, marquages, date limite) ;
  2. tactile (état de la mousse et bon cloisonnement) ;
  3. flottabilité au peson, seulement si les deux premiers sont OK.
- Tout HS visuel ou tactile exige au moins un motif codé ; plusieurs motifs
  sont possibles. La flottabilité vaut alors `NOT_TESTED`. Le verdict global
  est OK seulement si les trois contrôles sont OK.
- **HS ne rebute pas le gilet** : Stagadon le passe à `hs`. Le rebut (`scrapped`)
  exige une confirmation humaine avec motif, tracée au journal.

## Réglages de mesure (v2.2)

Dans **☰ MENU → PARAMÈTRES DE MESURE** :

- **Tare du peson en kg**, persistée localement. Défaut **0 kg** : les lectures
  déjà nettes, comme les cinq tests du 18/12/2026, gardent le même calcul.
  Exemple : 8,4 kg affichés avec une tare de 1,3 kg → 7,1 kg nets → 69,58 N.
- **Unité de saisie** : kilogrammes ou dixièmes de kg (×100 g). Défaut **kg**.
  Exemples équivalents sans tare : `7,1` en kg et `71` en ×100 g donnent tous
  deux 69,58 N. Changer d'unité efface la lecture en cours pour éviter une
  réinterprétation silencieuse.
- Une lecture nette négative est refusée. La tare active est rappelée sous le
  champ de saisie.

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
  Horodatage, uniquement les gilets testés. Depuis la v2.5, chaque ligne a
  **20 champs** : les 12 positions historiques sont inchangées, puis huit
  colonnes EIF3 (`Visuel`, motifs, `Tactile`, motifs, `Flottabilité`, motifs,
  détails, version). Les anciens résultats restent en protocole 1 avec des
  contrôles `NOT_RECORDED`, jamais transformés en trois OK fictifs.
  Le N-1 des résultats enregistrés avant la v2.2 est retrouvé dans la feuille
  importée quand il y est encore présent.
- **EXPORTER LA FEUILLE COMPLÈTE** (v1.1) : la feuille importée avec les
  résultats injectés ligne par ligne ; les gilets non testés gardent leurs
  colonnes vides. C'est le fichier à réinjecter dans le suivi de campagne.
- Colonne `Test (Visu ou ×100g)` normalisée en v2.2 : la lecture interne en kg
  nets est exportée en **×100 g** dans les deux protocoles (`7,1 kg` → `71`),
  avec arrondi à l'entier le plus proche. Les nombres CSV utilisent toujours
  le point décimal, quelle que soit la langue d'Android.

## Navigation (v1.2 → v1.4, 13/12/2026)

- Trois pages, onglets en haut : **SAISIE** (test au bac), **➕ NOUVEAU**
  (gilets neufs) et **☰ MENU**.
- Sur ☰ MENU : PARAMÈTRES DE MESURE (v2.2), IMPORTER FEUILLE CSV, EXPORTER
  RÉSULTATS CSV, EXPORTER LA FEUILLE COMPLÈTE, EXPORTER NOUVEAUX GILETS CSV,
  RÉINITIALISER LES RÉSULTATS, rapport de crash. Hors de la page de saisie car le clavier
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

## v2.3 (18/12/2026)

- **Ajouter un gilet inconnu le rend immédiatement mesurable** : le gilet créé
  via ➕ NOUVEAU est maintenant aussi ajouté à la feuille de campagne chargée
  (en mémoire **et** dans le CSV persisté), puis sélectionné automatiquement
  pour la pesée. Son lest est hérité d'un gilet de même modèle présent dans
  la feuille (sinon 110) ; sa flottabilité nominale vient du nouveau champ
  dédié (voir ci-dessous).
- Il apparaît donc dans **EXPORTER LA FEUILLE COMPLÈTE** comme les autres
  gilets, et survit à un redémarrage de l'app.
- L'export `nouveaux-gilets.csv` reste inchangé (identité seule, pour
  l'import Stagadon).
- **Un seul export** : **EXPORTER RÉSULTATS CSV** est supprimé. L'import
  Stagadon (`/fleet/import/tests`) ne lit que la colonne « Constat », donc
  la feuille complète suffit pour l'aller-retour Stagadon → Gik → Stagadon.
- **Page TEST EN COURS** (bouton dans ☰ MENU) : avancement, gilet
  sélectionné, liste de tous les verdicts saisis (du plus récent au plus
  ancien) avec bouton RETESTER, et **RÉINITIALISER LE TEST** en rouge
  (idem dans ☰ MENU — action destructive).
- **Flottabilité nominale obligatoire sur ➕ NOUVEAU** : champ dédié,
  prérempli par héritage au clic sur une chip modèle, sinon valeur de
  l'étiquette à saisir (50/70/100 N). Fini le 50 N fictif pour un modèle
  inconnu, qui produisait des verdicts OK sans valeur. Le champ n'est pas
  effacé après un ajout (saisie en série d'un même modèle).
- **Autofocus pesée fiabilisé** : polling de la **vraie vue Android**
  (`View.hasWindowFocus()`, jusqu'à 20 × 50 ms) puis `requestFocus()` +
  `clavier.show()`, avec une 2e passe de sécurité 150 ms plus tard. Les deux
  tentatives précédentes échouaient : boucle de réessais = race condition (si
  le champ avait déjà le focus, `onFocusChanged` ne se redéclenche pas) ;
  `snapshotFlow { LocalWindowInfo.isWindowFocused }` = non observable en
  Compose ui 1.6 (BOM 2024.06) — corrigé seulement en 1.7 — la coroutine
  restait suspendue si la valeur lue valait `false` au retour de ZXing.

## v2.3.1 (18/12/2026) — diagnostic autofocus

Instrumentation temporaire (à retirer une fois le problème réglé) : chaque
étape de l'autofocus est journalisée et affichée sur la page SAISIE
(« FOCUS DEBUG », 6 dernières lignes) — scan reçu, focus fenêtre et délai,
`requestFocus()`, état réel du champ via `onFocusChanged`, clavier. Le journal
complet est aussi écrit dans `filesDir/focus-log.txt`.

## v2.3.2 (18/12/2026) — autofocus caméra

« Image floue une fois sur deux » dans le scanner : le one-shot AF ne partait
que toutes les 3 s (départ 800 ms), certains drivers ignorent `autoFocus(null)`
et un 2e `autoFocus` sans `cancelAutoFocus()` peut être ignoré. Corrections :
one-shot toutes les 1,5 s (départ 400 ms), `cancelAutoFocus()` avant chaque
demande, callback non null, et **tap sur l'écran pour refocaliser** à la
demande (rappel dans le toast du scan).

## v2.3.3 (18/12/2026) — instrumentation autofocus caméra

Le focus caméra « ne bougeait pas » même au tap : le `forcerFocus()` échouait
silencieusement. Chaque étape est maintenant journalisée dans `focus-log.txt`
(même fichier que le FOCUS DEBUG, exportable depuis ☰ MENU) : présence de la
vue, de la caméra, mode focus réel du driver, résultat du callback AF
(`ok=true/false`), exceptions. Le tap passe par `dispatchTouchEvent`
(intraversable par la lib). Si les logs montrent `ok=false` en boucle ou
`getCamera() null`, le driver refuse l'AF one-shot → bascule prévue en
`focusMode = AUTO` + `isAutoFocusEnabled = true` (AutoFocusManager de la lib).

## v2.3.4 (18/12/2026) — cause racine trouvée : réflexion cassée

Le journal v2.3.3 a montré « champ cameraManager introuvable » à chaque tick :
la réflexion visait un champ absent de la hiérarchie de `BarcodeView` (la lib
utilise `cameraInstance`). Le focus forcé n'a **jamais fonctionné** depuis la
v1.9. Corrections : AutoFocusManager de la lib réactivé
(`isAutoFocusEnabled=true`, chemin natif sans réflexion), réflexion du
one-shot rendue tolérante (`cameraInstance` puis `cameraManager`, puis
`getCamera()` ou champ `camera`), dump des noms de champs réels au premier
init. Tick 1,5 s + tap conservés en complément.

## v2.3.5 (18/12/2026) — correctif compilation

La v2.3.4 cassait la CI (Kotlin) : dans `champs()`, la var de classe `c`
était capturée par la lambda `forEach` alors que Kotlin refuse le smart-cast
d'une var capturée par une fermeture (`c.simpleName`). Corrigé en copiant la
classe courante dans un `val` local avant la lambda.

## v2.5 (31/12/2026) — trois contrôles EIF et motifs de rebut

- versionCode 21. Saisie explicite visuel + tactile + flottabilité, listes de
  motifs multiples et détail libre. Export CSV en-têtes + 20 colonnes, parsing
  par en-têtes avec guillemets ; ancien CSV et ancien JSON toujours lisibles.
- Contrat Stagadon `EIF3` : migration 0040, statuts par contrôle, table des
  défauts, état `hs` puis confirmation humaine du rebut avec motif journalisé.
  API `GET /api/v1/lifejacket-tests` enrichie et `POST /api/v1/lifejackets/{id}/retire`
  (scope full), outil MCP `lifejacket_retire` protégé par `confirm="yes"`.

## v2.4 (18/12/2026) — gilets sans n° de série (Spinlock, Neilpryde, Ultim)

Bug : ces gilets n'ont pas d'ID canonique (seulement un ID club). Tout
l'appariement (RESTANTS, résultats, export, clés de liste) se faisait sur
l'ID canonique : tous partageaient la clé vide « », et le premier test d'un
seul d'entre eux marquait les ~27 gilets sans série comme testés d'un coup
(disparition des Spinlock des RESTANTS, 190 restants au lieu de 216).
Correctif : clé composite `cle` = n° de série, sinon `club:{ID club}`,
utilisée pour l'appariement des résultats, le filtre RESTANTS, les clés de
liste et l'injection à l'export. Les résultats orphelins à clé vide créés
avant le correctif sont écartés au chargement (retester le gilet concerné).
- **Récupération des tests à l'import** : une feuille dont la colonne
  Constat est remplie (export feuille complète) recharge ces tests dans les
  résultats. Indispensable après une réinstallation de l'APK debug en pleine
  campagne (la désinstallation efface les résultats en mémoire) : réimporter
  la dernière feuille complète exportée pour repartir de l'état exact.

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
`.github/workflows/build_apk.yml` compile le projet sur une machine GitHub et
publie l'APK en **artefact téléchargeable** (30 jours de rétention). Depuis la
v2.2, la CI exécute d'abord `testDebugUnitTest` (calculs, tare, unités et
positions des 12 colonnes CSV), puis compile l'APK :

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

- **18/12/2026 — v2.2 (versionCode 13)** : correction des deux exports CSV (12
  colonnes, N-1 puis Horodatage aux bonnes positions), `Test` normalisé en
  ×100 g et nombres indépendants de la locale. Nouveaux réglages persistants
  dans ☰ MENU : tare en kg (défaut 0) et saisie en kg ou dixièmes de kg
  (défaut kg). L'**ANCIEN BANC** est retiré de l'interface ; son code est
  conservé et les nouveaux tests sont forcés en **BANC POULIE**. Tests
  unitaires JUnit ajoutés et exécutés par la CI avant le build APK.
- **17/12/2026 (Yann) — différence avec l'année précédente** : la feuille Stagadon ajoute « Flotta N-1 (N) » en 11e colonne (flottabilité mesurée de la dernière campagne connue, stockée en base Stagadon — migration 0034). Gik l'affiche sur la carte gilet (« Flottabilité année précédente : 73,5 N ») et le bandeau verdict ajoute « N-1 : 73,5 N (Δ +2,1 N) ». Rétrocompatible : une feuille sans cette colonne n'affiche rien. v2.1 (versionCode 12).
- **16/12/2026 (Yann) — colonne « Année »** : la feuille campagne Stagadon ajoute « Année » en 10e colonne (après Constat, extraite de la source d'entrée) ; Gik l'affiche sur la carte gilet à côté de la flottabilité nominale (« Flottabilité nominale : 50 N · Année 2025 · Lest : 110 »).
- **16/12/2026 (Yann) — ergonomie page SAISIE** : formulaire de test en zone fixe en haut (scan, banc, pesée, verdict, HS, VALIDER), liste **RESTANTS repliée** derrière « RESTANTS (n) » en bas (fini le scroll interminable). Onglets en `maxLines=1` (« ➕ NOUVEAU » ne passe plus à la ligne). Bancs : « BANC POULIE » / « ANCIEN BANC » + formule en petit, dernier choix mémorisé. **HS visuel = switch** placé avant le VALIDER (vert) : plus de bouton rouge collé à la validation, le panneau détail (déchirure / clip / norme / autre, obligatoire) se déplie sous le switch. Focus auto + clavier décimal sur la pesée après un SCAN ou un tap dans la liste RESTANTS (jamais pendant la saisie manuelle du n°). **Scan d'un n° inconnu** → bouton « ➕ N° INCONNU — L'AJOUTER » → page ➕ NOUVEAU pré-remplie (tous les modèles proposés + saisie libre), retour auto à la saisie après ajout.
- **v1.6 (15/12/2026, commit `d5f368a`)`** : focus continu au scan — `ScanActivity` custom (sous-classe `CaptureActivity`) qui force `CameraSettings.FOCUS_MODE_CONTINUOUS` + autoFocus, branchée via `setCaptureActivity` dans les 2 `ScanOptions` (saisie + ➕ nouveau). Constaté sur le Core-X7 : en mode scan la caméra restait floue (pas d'autofocus), l'appli appareil photo native focusse bien.
- v1.5 : le filtre des chips matche aussi quand la valeur scannée contient le S/N (comme la recherche).

## Structure




