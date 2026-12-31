package fr.ydel.gilets

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import fr.ydel.gilets.data.*
import fr.ydel.gilets.ui.*
import android.util.Log
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import java.io.File
import kotlin.system.exitProcess
import kotlinx.coroutines.delay

/**
 * Test gilets CNPA — saisie au bac. Portage Kotlin natif de la web app.
 * Hors ligne, aucune dépendance réseau. applicationId imposé : fr.ydel.gilets.
 */
class MainActivity : ComponentActivity() {

    private lateinit var crashLog: File

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Diagnostique : toute exception non interceptée est écrite dans un
        // fichier, puis affichée à l'écran au démarrage suivant.
        crashLog = File(filesDir, "crash-log.txt")
        val defaut = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                crashLog.writeText(
                    "=== CRASH ${java.util.Date()} — thread ${t.name} ===\n" +
                    Log.getStackTraceString(e)
                )
                // Copie accessible par USB (MTP) en plus du stockage interne.
                getExternalFilesDir(null)?.let {
                    runCatching { File(it, "crash-log.txt").writeText(Log.getStackTraceString(e)) }
                }
            }
            defaut?.uncaughtException(t, e)
            exitProcess(10)
        }
        setContent { App() }
    }

    @Composable
    private fun App() {
        val context = LocalContext.current
        val store = remember { Store(context) }

        // ---- État ----
        var gilets by remember { mutableStateOf(listOf<Gilet>()) }
        var resultats by remember {
            // v2.4 : on écarte les résultats orphelins à clé vide (créés avant
            // la clé composite par un test de gilet sans n° de série — ils
            // marquaient TOUS les gilets sans série comme testés).
            mutableStateOf(store.lireResultats().filter { it.idCanonique.isNotBlank() })
        }
        // v2.2 : seuls les nouveaux tests POULIE sont proposés. L'ancien code
        // reste dans Protocole/CsvExport pour relire d'éventuels résultats anciens.
        var uniteLecture by remember { mutableStateOf(store.lireUniteLecture()) }
        var tareSaisie by remember {
            mutableStateOf(store.lireTareKg().toString().replace('.', ','))
        }
        var recherche by remember { mutableStateOf("") }
        var selection by remember { mutableStateOf<Gilet?>(null) }
        var lecture by remember { mutableStateOf("") }
        var verdictAffiche by remember { mutableStateOf<Resultat?>(null) }
        var message by remember { mutableStateOf<String?>(null) }
        var groupeOuvert by remember { mutableStateOf<String?>(null) } // liste des restants dépliée
        var page by remember { mutableStateOf("saisie") } // "saisie" / "nouveau" / "menu" (13/12 : actions hors du clavier)
        var nouveaux by remember { mutableStateOf(store.lireNouveaux()) }
        // Champs de la page ➕ NOUVEAU
        var nouveauModele by remember { mutableStateOf("") }
        var nouveauId by remember { mutableStateOf("") }
        var nouveauClub by remember { mutableStateOf("") }
        // v2.3 (18/12) : nominale obligatoire — un modèle inconnu héritait d'un
        // 50 N fictif, d'où des verdicts OK sans valeur. Préremplie par héritage
        // de modèle, saisie manuelle sinon (étiquette du gilet : 50/70/100 N).
        var nouveauFlotta by remember { mutableStateOf("") }
        var scanCible by remember { mutableStateOf("recherche") } // "recherche" (saisie) ou "nouveau"
        // EIF3 : trois contrôles explicites et motifs codés (31/12/2026).
        var statutVisuel by remember { mutableStateOf("NOT_RECORDED") }
        var statutTactile by remember { mutableStateOf("NOT_RECORDED") }
        var defautsVisuels by remember { mutableStateOf(listOf<String>()) }
        var defautsTactiles by remember { mutableStateOf(listOf<String>()) }
        var detailsDefauts by remember { mutableStateOf("") }
        var propositionAjout by remember { mutableStateOf<String?>(null) } // n° scanné inconnu (16/12/2026)
        var listeOuverte by remember { mutableStateOf(false) } // RESTANTS repliée (16/12/2026)
        val pesageFocus = remember { FocusRequester() }
        var focusPesage by remember { mutableStateOf(0) } // incrémenté au scan/tap liste -> focus pesée (16/12)
        // v2.3e (18/12) : journal de diagnostic focus, affiché sur la page
        // SAISIE — temporaire, à retirer quand l'autofocus sera fiable.
        var journalFocus by remember { mutableStateOf(listOf<String>()) }
        var pesageFocalise by remember { mutableStateOf(false) }
        fun jf(s: String) {
            val l = store.maintenant() + " " + s
            journalFocus = (journalFocus + l).takeLast(40)
            runCatching { File(filesDir, "focus-log.txt").appendText(l + "\n") }
        }
        var crashText by remember {
            mutableStateOf(runCatching { File(filesDir, "crash-log.txt").readText() }.getOrDefault(""))
        }

        LaunchedEffect(selection?.cle) {
            statutVisuel = "NOT_RECORDED"
            statutTactile = "NOT_RECORDED"
            defautsVisuels = emptyList()
            defautsTactiles = emptyList()
            detailsDefauts = ""
            lecture = ""
        }

        // Chargement initial : la feuille importée (plus d'asset embarqué,
        // décision 12/12/2026 — la feuille vient de l'export Stagadon).
        LaunchedEffect(Unit) {
            gilets = Csv.parse(store.chargerFeuille())
            nouveaux = store.lireNouveaux()
            if (gilets.isEmpty()) {
                message = "Aucune feuille chargée — IMPORTER une feuille CSV " +
                    "(export Stagadon : /export/campagne-gilets.csv)."
            }
        }

        fun enregistrer(r: Resultat) {
            resultats = (resultats.filter { it.idCanonique != r.idCanonique } + r).toMutableList()
            store.enregistrerResultats(resultats)
            verdictAffiche = r
            lecture = ""
        }

        fun motifsLibelles(r: Resultat): String =
            (r.defautsVisuels + r.defautsTactiles + r.defautsFlottabilite)
                .joinToString(", ") { DefautsEIF.libelle(it) }

        /** Valide les trois contrôles EIF3, ou enregistre un HS visuel/tactile. */
        fun valide(g: Gilet?): Boolean {
            if (g == null) { message = "Aucun gilet sélectionné — scanne ou saisis un n°."; return false }
            if (statutVisuel !in listOf("OK", "HS") || statutTactile !in listOf("OK", "HS")) {
                message = "Renseigne d'abord le contrôle visuel ET le contrôle tactile."
                return false
            }
            if (statutVisuel == "HS" && defautsVisuels.isEmpty()) {
                message = "Choisis au moins un motif du HS visuel."
                return false
            }
            if (statutTactile == "HS" && defautsTactiles.isEmpty()) {
                message = "Choisis au moins un motif du HS tactile."
                return false
            }
            val autres = (defautsVisuels + defautsTactiles).any { it.startsWith("autre_") }
            if (autres && detailsDefauts.isBlank()) {
                message = "Précise le défaut dans « Détails des motifs »."
                return false
            }

            // Un HS visuel ou tactile suffit : pas de mesure inventée ensuite.
            if (statutVisuel == "HS" || statutTactile == "HS") {
                val r = Resultat(
                    idCanonique = g.cle, idClub = g.idClub, modele = g.modele,
                    mode = Protocole.MODE_POULIE, lestHg = g.lestHg, annee = g.annee,
                    lecture = null, hsVisuel = statutVisuel == "HS",
                    detailHs = detailsDefauts,
                    flottaEvalueeN = null, deltaN = null,
                    verdict = "HS", horodatage = store.maintenant(),
                    flottaPrecedenteN = g.flottaPrecedenteN,
                    statutVisuel = statutVisuel, statutTactile = statutTactile,
                    statutFlottabilite = "NOT_TESTED",
                    defautsVisuels = defautsVisuels, defautsTactiles = defautsTactiles,
                    detailsDefauts = detailsDefauts, versionProtocole = Protocole.EIF3,
                )
                enregistrer(r)
                return true
            }

            val valeur = lecture.replace(',', '.').toDoubleOrNull()
            if (valeur == null || valeur < 0.0) {
                message = "Lecture peson invalide."
                return false
            }
            val tareKg = tareSaisie.replace(',', '.').toDoubleOrNull()
            if (tareKg == null || tareKg < 0.0) {
                message = "Tare invalide — règle-la dans ☰ MENU (0 si déjà déduite)."
                return false
            }
            val kgNet = Protocole.lectureNetteKg(valeur, uniteLecture, tareKg)
            if (kgNet < 0.0) {
                message = "Lecture nette négative : vérifie la tare de $tareKg kg."
                return false
            }
            val flotta = Protocole.flottabiliteN(Protocole.MODE_POULIE, kgNet, g.lestHg)
            val verdictFlotta = Protocole.verdict(flotta, g.flottaNominaleN)
            val verdict = Protocole.verdictEif3("OK", "OK", verdictFlotta)
                ?: run { message = "Contrôles incomplets."; return false }
            val r = Resultat(
                idCanonique = g.cle, idClub = g.idClub, modele = g.modele,
                mode = Protocole.MODE_POULIE, lestHg = g.lestHg, annee = g.annee,
                lecture = kgNet, hsVisuel = false, detailHs = detailsDefauts,
                flottaEvalueeN = flotta, deltaN = flotta - g.flottaNominaleN,
                verdict = verdict, horodatage = store.maintenant(),
                flottaPrecedenteN = g.flottaPrecedenteN,
                statutVisuel = "OK", statutTactile = "OK", statutFlottabilite = verdictFlotta,
                defautsFlottabilite = if (verdictFlotta == "HS")
                    listOf("flottabilite_insuffisante") else emptyList(),
                detailsDefauts = detailsDefauts, versionProtocole = Protocole.EIF3,
            )
            enregistrer(r)
            return true
        }

        // ---- Launchers ----
        val scan = rememberLauncherForActivityResult(ScanContract()) { resultat ->
            resultat.contents?.let { code ->
                jf("scan reçu: $code")
                if (scanCible == "nouveau") {
                    nouveauId = code // scan sur la page ➕ NOUVEAU : remplit l'ID canonique
                } else {
                    recherche = code
                    val g = Csv.cherche(gilets, code)
                    if (g == null) {
                        val dejaNouveau = nouveaux.any {
                            it.idCanonique == code.trim() ||
                                (it.idClub.isNotEmpty() && it.idClub == code.trim())
                        }
                        if (dejaNouveau) {
                            message = "N° $code déjà saisi comme nouveau gilet (en attente d'export)."
                            propositionAjout = null
                        } else {
                            message = "Code non reconnu dans la feuille : $code"
                            propositionAjout = code
                        }
                        selection = null
                    } else {
                        propositionAjout = null
                        selection = g
                        focusPesage++ // scan reconnu -> focus sur la pesée
                    }
                    verdictAffiche = null
                }
            }
        }
        val importCsv = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) {
                runCatching {
                    val csv = context.contentResolver.openInputStream(uri)!!
                        .bufferedReader().readText()
                    val parsed = Csv.parse(csv)
                    require(parsed.isNotEmpty()) { "CSV illisible ou vide" }
                    store.enregistrerFeuilleImportee(csv)
                    gilets = parsed
                    // v2.4 : les tests déjà saisis dans la feuille (Constat
                    // rempli) sont récupérés dans les résultats — après une
                    // réinstallation en pleine campagne, on repart de la
                    // feuille complète exportée avant, pas de zéro.
                    val resImportes = Csv.parseResultats(csv)
                    if (resImportes.isNotEmpty()) {
                        resultats = (resImportes + resultats.filter { r ->
                            resImportes.none { it.idCanonique == r.idCanonique }
                        }).toMutableList()
                        store.enregistrerResultats(resultats)
                    }
                    message = "Feuille importée : ${parsed.size} gilets" +
                        (if (resImportes.isNotEmpty()) ", ${resImportes.size} tests existants récupérés." else ".")
                }.onFailure { message = "Import échoué : ${it.message}" }
            }
        }
        val exportFeuille = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("text/csv")
        ) { uri ->
            if (uri != null) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)!!.use { os ->
                        os.write(store.exportFeuilleComplete(gilets, resultats).toByteArray(Charsets.UTF_8))
                    }
                    message = "Feuille complète écrite (${gilets.size} lignes, ${resultats.size} testés)."
                }.onFailure { message = "Export échoué : ${it.message}" }
            }
        }
        // v2.3.1 : export du journal de diagnostic focus (temporaire).
        val exportLogFocus = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("text/plain")
        ) { uri ->
            if (uri != null) {
                runCatching {
                    val texte = File(filesDir, "focus-log.txt").readText()
                    context.contentResolver.openOutputStream(uri)!!.use { os ->
                        os.write(texte.toByteArray(Charsets.UTF_8))
                    }
                    message = "Journal focus exporté (${texte.count { it == '\n' }} lignes)."
                }.onFailure { message = "Export log échoué : ${it.message}" }
            }
        }
        val exportNouveaux = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("text/csv")
        ) { uri ->
            if (uri != null) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)!!.use { os ->
                        os.write(store.exportNouveauxCsv(nouveaux).toByteArray(Charsets.UTF_8))
                    }
                    message = "Export nouveaux gilets écrit (${nouveaux.size} lignes)."
                }.onFailure { message = "Export échoué : ${it.message}" }
            }
        }

        // v2.3d (18/12) : le snapshotFlow sur LocalWindowInfo ne marchait qu'une
        // fois sur deux — avec Compose ui 1.6 (BOM 2024.06), AndroidWindowInfo
        // .isWindowFocused n'est PAS un état observable : snapshotFlow émet la
        // valeur initiale puis ne réémet jamais. Si elle valait false (retour
        // ZXing), la coroutine restait suspendue pour toujours : aucun focus.
        // Corrigé seulement en Compose 1.7. On poll donc la VRAIE vue Android
        // (View.hasWindowFocus(), valeur live), puis focus + clavier, avec une
        // 2e passe de sécurité 150 ms plus tard.
        val clavier = LocalSoftwareKeyboardController.current
        val vue = LocalView.current
        LaunchedEffect(focusPesage) {
            if (focusPesage > 0) {
                jf("FP$focusPesage — début, fenêtre=${vue.hasWindowFocus()}")
                var essais = 0
                while (!vue.hasWindowFocus() && essais < 20) { delay(50); essais++ }
                jf("FP$focusPesage — fenêtre OK après ${essais * 50}ms (essais=$essais)")
                runCatching { pesageFocus.requestFocus() }
                    .onFailure { jf("FP$focusPesage — requestFocus EXC: ${it.message}") }
                clavier?.show()
                delay(150)
                runCatching { pesageFocus.requestFocus() }
                    .onFailure { jf("FP$focusPesage — requestFocus(2) EXC: ${it.message}") }
                clavier?.show()
                delay(100)
                jf("FP$focusPesage — fin, champFocalisé=$pesageFocalise")
            }
        }

        // ---- UI ----
        MaterialTheme(colorScheme = darkColorScheme()) {
            Column(
                Modifier.background(BG).fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Test gilets CNPA", color = TEXTE, fontSize = 26.sp, fontWeight = FontWeight.Black)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("saisie" to "SAISIE", "nouveau" to "➕ NOUVEAU", "menu" to "☰ MENU").forEach { (p, label) ->
                        Button(
                            onClick = { page = p },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (page == p) ACCENT else CARTE,
                                contentColor = if (page == p) BG else TEXTE,
                            ),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                        ) {
                            Text(
                                label, fontWeight = FontWeight.Black, fontSize = 14.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (page == "saisie") {
                Column(Modifier.weight(1f).fillMaxWidth()) {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                BarreProgres(testes = resultats.size, total = gilets.size)


                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = recherche,
                        onValueChange = { s ->
                            recherche = s
                            selection = Csv.cherche(gilets, s)
                            verdictAffiche = null
                        },
                        label = { Text("N° gilet (scan ou saisie)", color = TEXTE_ATTENU) },
                        singleLine = true,
                        textStyle = LocalTextStyle.current.copy(color = TEXTE, fontSize = 20.sp),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ACCENT, unfocusedBorderColor = TEXTE_ATTENU,
                            cursorColor = ACCENT,
                        ),
                    )
                    Button(
                        onClick = {
                            scanCible = "recherche"
                            scan.launch(
                                ScanOptions().apply {
                                    // v2.3.5 : ALL_CODE_TYPES testait ~17 familles à
                                    // chaque frame (CPU, faux négatifs). Les étiquettes
                                    // des gilets sont du 1D textile + parfois QR.
                                    setDesiredBarcodeFormats(
                                        ScanOptions.CODE_128,
                                        ScanOptions.CODE_39,
                                        ScanOptions.EAN_13,
                                        ScanOptions.QR_CODE
                                    )
                                    setCaptureActivity(ScanActivity::class.java)
                                    setPrompt("Étiquette à plat, code horizontal dans le cadre")
                                    setBeepEnabled(true)
                                    // v2.3.5 : portrait verrouillé -> l'utilisateur peut
                                    // passer en paysage pour élargir le cadre 1D.
                                    setOrientationLocked(false)
                                }
                            )
                        },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ACCENT, contentColor = BG),
                        contentPadding = PaddingValues(16.dp),
                        modifier = Modifier.height(64.dp),
                    ) { Text("SCAN", fontWeight = FontWeight.Black, fontSize = 16.sp) }
                }

                propositionAjout?.let { code ->
                    BoutonGeant(
                        "➕ N° INCONNU — L'AJOUTER ($code)",
                        {
                            nouveauId = code
                            propositionAjout = null
                            page = "nouveau"
                        },
                        fond = ACCENT, texteCouleur = BG,
                    )
                }

                Text(
                    "BANC POULIE · flottabilité = (lecture − tare) × 9,8",
                    color = ACCENT, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                )

                selection?.let { g ->
                    CarteGilet(
                        g.modele, g.idCanonique, g.idClub, g.flottaNominaleN, g.lestHg, g.annee,
                        g.flottaPrecedenteN, // différence avec l'année précédente (17/12/2026)
                    )
                }

                ChampLecture(
                    valeur = lecture,
                    onChange = { lecture = it },
                    unite = uniteLecture,
                    focusRequester = pesageFocus,
                    onFocusChanged = { f ->
                        val avant = pesageFocalise
                        pesageFocalise = f
                        if (f != avant) jf("champ focus=$f (onFocusChanged)")
                    },
                )
                // -1 sert uniquement de sentinelle d'affichage pour une saisie invalide.
                val tareAffichee = tareSaisie.replace(',', '.').toDoubleOrNull() ?: -1.0
                val tareInvalide = tareAffichee < 0.0
                Text(
                    when {
                        tareInvalide -> "Tare invalide — corrige-la dans ☰ MENU"
                        tareAffichee > 0.0 ->
                            "Tare déduite : ${tareAffichee.toString().replace('.', ',')} kg"
                        else -> "Tare : 0 kg · la lecture saisie est déjà nette"
                    },
                    color = when {
                        tareInvalide -> HS_TEXTE
                        tareAffichee > 0.0 -> ACCENT
                        else -> TEXTE_ATTENU
                    },
                    fontSize = 14.sp,
                )

                // v2.3e : journal de diagnostic autofocus (temporaire).
                if (journalFocus.isNotEmpty()) {
                    Text(
                        "FOCUS DEBUG:\n" + journalFocus.takeLast(6).joinToString("\n"),
                        color = TEXTE_ATTENU, fontSize = 11.sp,
                    )
                }

                verdictAffiche?.let { r ->
                    val nominale = gilets.firstOrNull { it.cle == r.idCanonique }?.flottaNominaleN
                    val details = if (r.versionProtocole >= Protocole.EIF3) {
                        var texte = "Visuel : ${r.statutVisuel} — Tactile : ${r.statutTactile} — Flottabilité : ${r.statutFlottabilite}"
                        val motifs = motifsLibelles(r)
                        if (motifs.isNotBlank()) texte += "\nMotifs : $motifs"
                        if (r.detailsDefauts.isNotBlank()) texte += "\nDétails : ${r.detailsDefauts}"
                        r.flottaEvalueeN?.let { f ->
                            texte += "\nMesure : %.1f N — nominale ${nominale ?: "?"} N — Δ : %+.1f N".format(f, r.deltaN ?: 0.0)
                        }
                        texte
                    } else if (r.hsVisuel) {
                        "HS visuel${if (r.detailHs.isNotBlank()) " — ${r.detailHs}" else ""} — protocole historique."
                    } else {
                        val f = r.flottaEvalueeN ?: 0.0
                        val d = r.deltaN ?: 0.0
                        var texte = "Flottabilité évaluée : %.1f N — nominale ${nominale ?: "?"} N — Δ : %+.1f N".format(f, d)
                        val prec = r.flottaPrecedenteN
                            ?: gilets.firstOrNull { it.cle == r.idCanonique }?.flottaPrecedenteN
                        if (prec != null) texte += " — N-1 : %.1f N (Δ %+.1f N)".format(prec, f - prec)
                        texte
                    }
                    BandeauVerdict(r.verdict, details)
                }

                Text(
                    "1 · CONTRÔLE VISUEL — tissu, coutures, fermetures, marquages, date limite",
                    color = ACCENT, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { statutVisuel = "OK"; defautsVisuels = emptyList() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (statutVisuel == "OK") OK_FOND else CARTE,
                            contentColor = if (statutVisuel == "OK") OK_TEXTE else TEXTE,
                        ),
                    ) { Text("VISUEL OK", fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = { statutVisuel = "HS" },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (statutVisuel == "HS") HS_FOND else CARTE,
                            contentColor = if (statutVisuel == "HS") HS_TEXTE else TEXTE,
                        ),
                    ) { Text("HS VISUEL", fontWeight = FontWeight.Bold) }
                }
                if (statutVisuel == "HS") {
                    DefautsEIF.VISUELS.forEach { (code, libelle) ->
                        val choisi = defautsVisuels.contains(code)
                        Button(
                            onClick = {
                                defautsVisuels = if (choisi) defautsVisuels - code
                                else defautsVisuels + code
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (choisi) HS_FOND else CARTE,
                                contentColor = if (choisi) HS_TEXTE else TEXTE,
                            ),
                        ) { Text((if (choisi) "☑ " else "☐ ") + libelle, fontSize = 14.sp) }
                    }
                }

                Text(
                    "2 · CONTRÔLE TACTILE — état de la mousse et cloisonnement",
                    color = ACCENT, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { statutTactile = "OK"; defautsTactiles = emptyList() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (statutTactile == "OK") OK_FOND else CARTE,
                            contentColor = if (statutTactile == "OK") OK_TEXTE else TEXTE,
                        ),
                    ) { Text("TACTILE OK", fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = { statutTactile = "HS" },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (statutTactile == "HS") HS_FOND else CARTE,
                            contentColor = if (statutTactile == "HS") HS_TEXTE else TEXTE,
                        ),
                    ) { Text("HS TACTILE", fontWeight = FontWeight.Bold) }
                }
                if (statutTactile == "HS") {
                    DefautsEIF.TACTILES.forEach { (code, libelle) ->
                        val choisi = defautsTactiles.contains(code)
                        Button(
                            onClick = {
                                defautsTactiles = if (choisi) defautsTactiles - code
                                else defautsTactiles + code
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (choisi) HS_FOND else CARTE,
                                contentColor = if (choisi) HS_TEXTE else TEXTE,
                            ),
                        ) { Text((if (choisi) "☑ " else "☐ ") + libelle, fontSize = 14.sp) }
                    }
                }

                val hsControles = statutVisuel == "HS" || statutTactile == "HS"
                if (hsControles) {
                    OutlinedTextField(
                        value = detailsDefauts,
                        onValueChange = { detailsDefauts = it },
                        label = { Text("Détails des motifs (obligatoire pour « autre »)") },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = LocalTextStyle.current.copy(color = TEXTE, fontSize = 17.sp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = HS_TEXTE,
                            unfocusedBorderColor = TEXTE_ATTENU,
                            cursorColor = HS_TEXTE,
                        ),
                    )
                } else if (statutVisuel == "OK" && statutTactile == "OK") {
                    Text(
                        "3 · FLOTTABILITÉ — saisis la lecture du peson ci-dessus.",
                        color = ACCENT, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    )
                }
                BoutonGeant(
                    if (hsControles) "✗ ENREGISTRER LE HS (SANS REBUT AUTOMATIQUE)"
                    else "VALIDER LES 3 CONTRÔLES",
                    { valide(selection) },
                    fond = if (hsControles) HS_FOND else OK_FOND,
                    texteCouleur = if (hsControles) HS_TEXTE else OK_TEXTE,
                )
                }

                val restants = gilets.filter { g -> resultats.none { it.idCanonique == g.cle } }
                if (!listeOuverte) {
                    Button(
                        onClick = { listeOuverte = true },
                        colors = ButtonDefaults.buttonColors(containerColor = CARTE, contentColor = TEXTE),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    ) { Text("RESTANTS (${restants.size}) — déplier", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                } else {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = { listeOuverte = false; groupeOuvert = null },
                            colors = ButtonDefaults.buttonColors(containerColor = CARTE, contentColor = ACCENT),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        ) { Text("RESTANTS (${restants.size}) — replier", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 240.dp)) {
                            restants.groupBy { it.modele }.toSortedMap().forEach { (modele, liste) ->
                                item {
                                    Button(
                                        onClick = { groupeOuvert = if (groupeOuvert == modele) null else modele },
                                        colors = ButtonDefaults.buttonColors(containerColor = CARTE, contentColor = if (groupeOuvert == modele) ACCENT else TEXTE),
                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text("$modele (${liste.size})", fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Start)
                                    }
                                }
                                if (groupeOuvert == modele) {
                                    items(liste.sortedBy { it.idClub }, key = { it.cle }) { g ->
                                        Button(
                                            onClick = {
                                                selection = g
                                                recherche = g.idCanonique
                                                verdictAffiche = null
                                                groupeOuvert = null
                                                focusPesage++ // tap liste -> focus sur la pesée
                                                jf("tap RESTANTS: ${g.idCanonique}")
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = BG, contentColor = ACCENT),
                                            shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(
                                                (if (g.idClub.isNotEmpty()) g.idClub else g.idCanonique) + "  ·  " + g.idCanonique,
                                                fontSize = 14.sp,
                                                modifier = Modifier.fillMaxWidth(),
                                                textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                }
                } else {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                if (page == "test") {
                    // Page TEST EN COURS (v2.3, 18/12/2026) : vue de la campagne
                    // saisie — avancement, gilet sélectionné, tous les verdicts.
                    BarreProgres(testes = resultats.size, total = gilets.size)
                    Text(
                        "TEST EN COURS",
                        color = ACCENT, fontSize = 18.sp, fontWeight = FontWeight.Black,
                    )
                    selection?.let { g ->
                        Text("Gilet sélectionné :", color = TEXTE_ATTENU, fontSize = 14.sp)
                        CarteGilet(
                            g.modele, g.idCanonique, g.idClub, g.flottaNominaleN, g.lestHg, g.annee,
                            g.flottaPrecedenteN,
                        )
                    }
                    Text(
                        "Verdicts saisis (${resultats.size}) :",
                        color = TEXTE, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    )
                    if (resultats.isEmpty()) {
                        Text("Aucun test saisi pour l'instant.", color = TEXTE_ATTENU, fontSize = 15.sp)
                    } else {
                        resultats.sortedByDescending { it.horodatage }.forEach { r ->
                            val g = gilets.firstOrNull { it.cle == r.idCanonique }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (r.verdict == "OK") OK_FOND else HS_FOND,
                                        androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                                    )
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        (if (r.idClub.isNotEmpty()) r.idClub else r.idCanonique) +
                                            "  ·  " + r.modele,
                                        color = TEXTE, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        if (r.versionProtocole >= Protocole.EIF3)
                                            "V ${r.statutVisuel} · T ${r.statutTactile} · F ${r.statutFlottabilite} · ${r.horodatage}"
                                        else if (r.hsVisuel)
                                            "HS visuel${if (r.detailHs.isNotBlank()) " — ${r.detailHs}" else ""} · ${r.horodatage}"
                                        else
                                            "%.1f N (Δ %+.1f) · ${r.horodatage}".format(
                                                r.flottaEvalueeN ?: 0.0, r.deltaN ?: 0.0,
                                            ),
                                        color = TEXTE_ATTENU, fontSize = 13.sp,
                                    )
                                }
                                Text(
                                    if (r.verdict == "OK") "✓ OK" else "✗ HS",
                                    color = if (r.verdict == "OK") OK_TEXTE else HS_TEXTE,
                                    fontSize = 20.sp, fontWeight = FontWeight.Black,
                                )
                                if (g != null) {
                                    Spacer(Modifier.width(8.dp))
                                    Button(
                                        onClick = {
                                            selection = g
                                            recherche = g.idCanonique
                                            verdictAffiche = r
                                            page = "saisie"
                                            focusPesage++
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = CARTE, contentColor = ACCENT,
                                        ),
                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    ) { Text("RETESTER", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                                }
                            }
                        }
                    }
                    BoutonGeant(
                        "RÉINITIALISER LE TEST\n(efface les ${resultats.size} verdicts)",
                        {
                            resultats = mutableListOf()
                            store.enregistrerResultats(resultats)
                            verdictAffiche = null
                            message = "Résultats effacés."
                        },
                        fond = HS_FOND, texteCouleur = HS_TEXTE, // rouge : action destructive
                        actif = resultats.isNotEmpty(),
                    )
                    BoutonGeant("← RETOUR À LA SAISIE", { page = "saisie" }, texteCouleur = TEXTE_ATTENU)
                } else if (page == "nouveau") {
                    // Page ➕ NOUVEAU (13/12/2026) : saisir un gilet neuf, hors
                    // campagne. Exporté à part (nouveaux-gilets.csv) puis importé
                    // côté Stagadon via /fleet/import/nouveaux.
                    Text(
                        "Nouveaux gilets : ${nouveaux.size} en attente d'export",
                        color = TEXTE, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    )
                    Text("Modèle du gilet", color = TEXTE_ATTENU, fontSize = 14.sp)
                    if (gilets.isNotEmpty()) {
                        // Chips des modèles déjà présents dans la feuille importée.
                        // v1.5 : taper un n° de série filtre les chips — seuls les
                        // modèles des gilets dont l'ID canonique contient la saisie
                        // restent proposés (champ vide = tous les modèles).
                        val sn = nouveauId.trim()
                        val filtres = if (sn.isEmpty()) emptyList() else gilets.filter {
                            it.idCanonique.contains(sn, ignoreCase = true) ||
                                sn.contains(it.idCanonique, ignoreCase = true)
                        }.map { it.modele }.distinct().sorted()
                        val modeles = if (filtres.isEmpty()) gilets.map { it.modele }.distinct().sorted() else filtres
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            modeles.chunked(3).forEach { ligne ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ligne.forEach { m ->
                                        Button(
                                            onClick = {
                                                nouveauModele = m
                                                // v2.3 : chip sélectionnée -> nominale préremplie par héritage
                                                gilets.firstOrNull { it.modele.equals(m, ignoreCase = true) }
                                                    ?.let { nouveauFlotta = it.flottaNominaleN.toString() }
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (nouveauModele == m) ACCENT else CARTE,
                                                contentColor = if (nouveauModele == m) BG else TEXTE,
                                            ),
                                            shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                            modifier = Modifier.weight(1f),
                                        ) { Text(m, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                                    }
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = nouveauModele,
                        onValueChange = { nouveauModele = it },
                        label = { Text("Modèle (saisie libre si absent de la liste)", color = TEXTE_ATTENU) },
                        singleLine = true,
                        textStyle = LocalTextStyle.current.copy(color = TEXTE, fontSize = 20.sp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ACCENT, unfocusedBorderColor = TEXTE_ATTENU, cursorColor = ACCENT,
                        ),
                    )
                    OutlinedTextField(
                        value = nouveauFlotta,
                        onValueChange = { s -> nouveauFlotta = s.filter { it.isDigit() } },
                        label = { Text("Flottabilité nominale (N) — étiquette du gilet, ex. 50 / 70 / 100", color = TEXTE_ATTENU) },
                        singleLine = true,
                        textStyle = LocalTextStyle.current.copy(color = TEXTE, fontSize = 20.sp),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ACCENT, unfocusedBorderColor = TEXTE_ATTENU, cursorColor = ACCENT,
                        ),
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = nouveauId,
                            onValueChange = { nouveauId = it },
                            label = { Text("ID canonique (n° de série)", color = TEXTE_ATTENU) },
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(color = TEXTE, fontSize = 18.sp),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ACCENT, unfocusedBorderColor = TEXTE_ATTENU, cursorColor = ACCENT,
                            ),
                        )
                        Button(
                            onClick = {
                                scanCible = "nouveau"
                                scan.launch(
                                    ScanOptions().apply {
                                        // v2.3.5 : mêmes formats restreints que le scan recherche.
                                        setDesiredBarcodeFormats(
                                            ScanOptions.CODE_128,
                                            ScanOptions.CODE_39,
                                            ScanOptions.EAN_13,
                                            ScanOptions.QR_CODE
                                        )
                                        setCaptureActivity(ScanActivity::class.java)
                                        setPrompt("Étiquette à plat, code horizontal dans le cadre")
                                        setBeepEnabled(true)
                                        setOrientationLocked(false)
                                    }
                                )
                            },
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ACCENT, contentColor = BG),
                            contentPadding = PaddingValues(16.dp),
                            modifier = Modifier.height(64.dp),
                        ) { Text("SCAN", fontWeight = FontWeight.Black, fontSize = 16.sp) }
                    }
                    OutlinedTextField(
                        value = nouveauClub,
                        onValueChange = { nouveauClub = it },
                        label = { Text("ID club (ex. 64-26) — facultatif si n° de série saisi", color = TEXTE_ATTENU) },
                        singleLine = true,
                        textStyle = LocalTextStyle.current.copy(color = TEXTE, fontSize = 18.sp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ACCENT, unfocusedBorderColor = TEXTE_ATTENU, cursorColor = ACCENT,
                        ),
                    )
                    BoutonGeant(
                        "➕ AJOUTER CE GILET",
                        {
                            val m = nouveauModele.trim()
                            val sn = nouveauId.trim()
                            val club = nouveauClub.trim()
                            if (m.isEmpty()) { message = "Modèle obligatoire."; return@BoutonGeant }
                            // Un des deux IDs suffit (décision 13/12/2026 : ID club seul accepté).
                            if (sn.isEmpty() && club.isEmpty()) {
                                message = "Il faut un n° de série OU un ID club (un des deux suffit)."
                                return@BoutonGeant
                            }
                            // v2.3 (18/12) : nominale OBLIGATOIRE. Préremplie par
                            // héritage au clic sur une chip modèle ; pour un modèle
                            // inconnu il faut la valeur de l'étiquette — plus de
                            // 50 N fictif qui produisait des verdicts OK sans valeur.
                            val flottaSaisie = nouveauFlotta.trim().toIntOrNull()
                            if (flottaSaisie == null || flottaSaisie <= 0) {
                                message = "Flottabilité nominale obligatoire — lis l'étiquette du gilet (ex. 50 / 70 / 100 N)."
                                return@BoutonGeant
                            }
                            nouveaux = (nouveaux + NouveauGilet(m, sn, club, store.maintenant())).toMutableList()
                            store.enregistrerNouveaux(nouveaux)
                            // v2.3 : le gilet est aussi ajouté à la feuille chargée,
                            // sinon il n'est ni mesurable ni exporté avec les résultats.
                            // Lest hérité d'un gilet de même modèle si la feuille en
                            // contient un, sinon 110.
                            val ref = gilets.firstOrNull { it.modele.equals(m, ignoreCase = true) }
                            val g = Gilet(
                                modele = m,
                                idCanonique = sn,
                                idClub = club,
                                lestHg = ref?.lestHg ?: 110,
                                flottaNominaleN = flottaSaisie,
                            )
                            gilets = (gilets + g).toMutableList()
                            // Persistance : la ligne est ajoutée à la feuille importée,
                            // donc le gilet survit à un redémarrage de l'app.
                            val feuille = store.chargerFeuille()
                            val ligne = listOf(
                                g.modele, g.idCanonique, g.idClub, "",
                                g.lestHg.toString(), g.flottaNominaleN.toString(),
                                "", "", "", "", "",
                            ).joinToString(";")
                            val nouvelleFeuille = if (feuille.isBlank())
                                Csv.ENTETE.joinToString(";") + "\n" + ligne
                            else
                                feuille.trimEnd() + "\n" + ligne
                            store.enregistrerFeuilleImportee(nouvelleFeuille)
                            selection = g
                            focusPesage++
                            nouveauModele = ""; nouveauId = ""; nouveauClub = ""
                            message = "Gilet ajouté et sélectionné — saisis la flottabilité."
                            page = "saisie"
                        },
                    )
                    if (nouveaux.isNotEmpty()) {
                        Text("En attente d'export :", color = TEXTE_ATTENU, fontSize = 14.sp)
                        nouveaux.forEachIndexed { i, n ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .background(CARTE, androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "${n.modele} · SN ${if (n.idCanonique.isNotEmpty()) n.idCanonique else "—"} · club ${if (n.idClub.isNotEmpty()) n.idClub else "—"}",
                                    color = TEXTE, fontSize = 15.sp, modifier = Modifier.weight(1f),
                                )
                                Button(
                                    onClick = {
                                        nouveaux = nouveaux.toMutableList().also { it.removeAt(i) }
                                        store.enregistrerNouveaux(nouveaux)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = HS_FOND, contentColor = HS_TEXTE),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                ) { Text("✗", fontWeight = FontWeight.Black) }
                            }
                        }
                    }
                } else {
                    // Page MENU (13/12/2026) : import/export et réglages hors de la
                    // page de saisie, toujours accessibles même clavier ouvert.
                    Text(
                        "Feuille : ${gilets.size} gilets · Résultats : ${resultats.size} testés",
                        color = TEXTE, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    )

                if (crashText.isNotEmpty()) {
                    Text(
                        "⚠ DERNIER CRASH — copie ce texte à Vibe :\n$crashText",
                        color = HS_TEXTE, fontSize = 12.sp,
                    )
                    BoutonGeant("EFFACER LE RAPPORT DE CRASH", {
                        runCatching { File(filesDir, "crash-log.txt").delete() }
                        crashText = ""
                    }, texteCouleur = TEXTE_ATTENU)
                }

                ParametresMesure(
                    tare = tareSaisie,
                    onTareChange = { s ->
                        tareSaisie = s
                        val t = s.replace(',', '.').toDoubleOrNull()
                        if (t != null && t >= 0.0) store.enregistrerTareKg(t)
                        verdictAffiche = null
                    },
                    unite = uniteLecture,
                    onUniteChange = {
                        uniteLecture = it
                        store.enregistrerUniteLecture(it)
                        lecture = "" // évite de réinterpréter une ancienne valeur dans une autre unité
                        verdictAffiche = null
                    },
                )

                // v2.3 : un seul export — la feuille complète suffit pour
                // l'aller-retour Stagadon (l'import ne lit que la colonne
                // « Constat »). L'export « résultats seuls » est supprimé.
                BoutonGeant(
                    "IMPORTER UNE FEUILLE CSV\n(export Stagadon : campagne-gilets.csv)",
                    { // Filtre « */* » : sur Android 16, un filtre MIME text/csv grise les fichiers
                    // .csv dans le sélecteur SAF (13/12/2026) — le parseur valide le contenu.
                    importCsv.launch(arrayOf("*/*")) },
                )
                BoutonGeant(
                    "EXPORTER LA FEUILLE COMPLÈTE\n(${resultats.size}/${gilets.size} testés)",
                    { exportFeuille.launch("campagne-gilets-complete.csv") },
                    actif = gilets.isNotEmpty(),
                )
                BoutonGeant(
                    "EXPORTER NOUVEAUX GILETS CSV\n(${nouveaux.size} en attente)",
                    { exportNouveaux.launch("nouveaux-gilets.csv") },
                    actif = nouveaux.isNotEmpty(),
                )
                BoutonGeant(
                    "VOIR LE TEST EN COURS\n(${resultats.size}/${gilets.size} testés)",
                    { page = "test" },
                    fond = ACCENT, texteCouleur = BG,
                )
                // v2.3.1 : export du journal de diagnostic focus (temporaire).
                BoutonGeant(
                    "EXPORTER LE JOURNAL FOCUS\n(pour diagnostic Vibe)",
                    { exportLogFocus.launch("focus-log.txt") },
                    texteCouleur = TEXTE_ATTENU,
                )
                BoutonGeant(
                    "RÉINITIALISER LES RÉSULTATS",
                    {
                        resultats = mutableListOf()
                        store.enregistrerResultats(resultats)
                        verdictAffiche = null
                        message = "Résultats effacés."
                    },
                    fond = HS_FOND, texteCouleur = HS_TEXTE, // v2.3 : rouge — action destructive
                )
                }
                }
                }

                message?.let {
                    Text(it, color = ACCENT, fontSize = 15.sp)
                }
            }
        }
    }
}



