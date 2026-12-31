package fr.ydel.gilets.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Persistance locale, équivalent du localStorage de la web app.
 * - Feuille de campagne active : CSV importé (plus d'asset embarqué,
 *   décision 12/12/2026 : la feuille vient de l'export Stagadon).
 * - Résultats : JSON dans filesDir.
 */
class Store(context: Context) {
    private val dir: File = context.filesDir
    private val fichierFeuille = File(dir, "feuille-campagne.csv")
    private val fichierResultats = File(dir, "resultats.json")
    private val fichierNouveaux = File(dir, "nouveaux.json")

    /** Feuille active : le CSV importé, chaîne vide si aucune. */
    fun chargerFeuille(): String =
        if (fichierFeuille.exists()) fichierFeuille.readText() else ""

    fun enregistrerFeuilleImportee(csv: String) { fichierFeuille.writeText(csv) }

    fun effacerFeuilleImportee() { fichierFeuille.delete() }

    fun lireResultats(): MutableList<Resultat> {
        if (!fichierResultats.exists()) return mutableListOf()
        val arr = JSONArray(fichierResultats.readText())
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            Resultat(
                idCanonique = o.getString("idCanonique"),
                idClub = o.optString("idClub"),
                modele = o.optString("modele"),
                mode = o.getString("mode"),
                lestHg = o.optInt("lestHg", 110),
                annee = o.optString("annee"),
                lecture = if (o.isNull("lecture")) null else o.getDouble("lecture"),
                hsVisuel = o.optBoolean("hsVisuel"),
                detailHs = o.optString("detailHs"),
                flottaEvalueeN = if (o.isNull("flottaEvalueeN")) null else o.getDouble("flottaEvalueeN"),
                deltaN = if (o.isNull("deltaN")) null else o.getDouble("deltaN"),
                verdict = o.getString("verdict"),
                horodatage = o.getString("horodatage"),
                flottaPrecedenteN = if (o.has("flottaPrecedenteN") && !o.isNull("flottaPrecedenteN"))
                    o.getDouble("flottaPrecedenteN") else null,
                statutVisuel = o.optString("statutVisuel", if (o.optBoolean("hsVisuel")) "HS" else "NOT_RECORDED"),
                statutTactile = o.optString("statutTactile", "NOT_RECORDED"),
                statutFlottabilite = o.optString(
                    "statutFlottabilite",
                    if (!o.optBoolean("hsVisuel") && o.getString("verdict") == "HS") "HS" else "NOT_RECORDED",
                ),
                defautsVisuels = lireCodes(o, "defautsVisuels"),
                defautsTactiles = lireCodes(o, "defautsTactiles"),
                defautsFlottabilite = lireCodes(o, "defautsFlottabilite"),
                detailsDefauts = o.optString("detailsDefauts", o.optString("detailHs")),
                versionProtocole = o.optInt("versionProtocole", 1),
            )
        }.toMutableList()
    }

    private fun lireCodes(o: JSONObject, cle: String): List<String> {
        val arr = o.optJSONArray(cle) ?: return emptyList()
        return List(arr.length()) { i -> arr.getString(i) }
    }

    fun enregistrerResultats(resultats: List<Resultat>) {
        val arr = JSONArray()
        resultats.forEach { r ->
            arr.put(JSONObject().apply {
                put("idCanonique", r.idCanonique)
                put("idClub", r.idClub)
                put("modele", r.modele)
                put("mode", r.mode)
                put("lestHg", r.lestHg)
                put("annee", r.annee)
                put("lecture", r.lecture ?: JSONObject.NULL)
                put("hsVisuel", r.hsVisuel)
                put("detailHs", r.detailHs)
                put("flottaEvalueeN", r.flottaEvalueeN ?: JSONObject.NULL)
                put("deltaN", r.deltaN ?: JSONObject.NULL)
                put("verdict", r.verdict)
                put("horodatage", r.horodatage)
                put("flottaPrecedenteN", r.flottaPrecedenteN ?: JSONObject.NULL)
                put("statutVisuel", r.statutVisuel)
                put("statutTactile", r.statutTactile)
                put("statutFlottabilite", r.statutFlottabilite)
                put("defautsVisuels", JSONArray(r.defautsVisuels))
                put("defautsTactiles", JSONArray(r.defautsTactiles))
                put("defautsFlottabilite", JSONArray(r.defautsFlottabilite))
                put("detailsDefauts", r.detailsDefauts)
                put("versionProtocole", r.versionProtocole)
            })
        }
        fichierResultats.writeText(arr.toString())
    }

    fun maintenant(): String =
        LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))

    // ---- Protocole de mesure mémorisé (16/12/2026) ----

    private val prefs = context.getSharedPreferences("gik", Context.MODE_PRIVATE)

    fun lireMode(): String = prefs.getString("mode", Protocole.MODE_POULIE) ?: Protocole.MODE_POULIE

    fun enregistrerMode(mode: String) { prefs.edit().putString("mode", mode).apply() }

    // ---- Réglages de mesure (v2.2) : défauts = comportement des tests du 18/12 ----

    /** Tare en kg. 0 par défaut : les lectures déjà nettes ne sont pas modifiées. */
    fun lireTareKg(): Double =
        prefs.getString("tareKg", "0.0")?.toDoubleOrNull()?.takeIf { it >= 0.0 } ?: 0.0

    fun enregistrerTareKg(tareKg: Double) {
        require(tareKg >= 0.0) { "tare négative" }
        prefs.edit().putString("tareKg", tareKg.toString()).apply()
    }

    /** Unité de saisie : kg par défaut, ou dixièmes de kg (×100 g). */
    fun lireUniteLecture(): String =
        prefs.getString("uniteLecture", Protocole.UNITE_KG)
            ?.takeIf { it == Protocole.UNITE_KG || it == Protocole.UNITE_DIXIEMES_KG }
            ?: Protocole.UNITE_KG

    fun enregistrerUniteLecture(unite: String) {
        require(unite == Protocole.UNITE_KG || unite == Protocole.UNITE_DIXIEMES_KG) {
            "unité inconnue: $unite"
        }
        prefs.edit().putString("uniteLecture", unite).apply()
    }

    // ---- Nouveaux gilets (page ➕ NOUVEAU, décision 13/12/2026) ----

    fun lireNouveaux(): MutableList<NouveauGilet> {
        if (!fichierNouveaux.exists()) return mutableListOf()
        val arr = JSONArray(fichierNouveaux.readText())
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            NouveauGilet(
                modele = o.getString("modele"),
                idCanonique = o.optString("idCanonique"),
                idClub = o.optString("idClub"),
                horodatage = o.getString("horodatage"),
            )
        }.toMutableList()
    }

    fun enregistrerNouveaux(nouveaux: List<NouveauGilet>) {
        val arr = JSONArray()
        nouveaux.forEach { n ->
            arr.put(JSONObject().apply {
                put("modele", n.modele)
                put("idCanonique", n.idCanonique)
                put("idClub", n.idClub)
                put("horodatage", n.horodatage)
            })
        }
        fichierNouveaux.writeText(arr.toString())
    }

    private fun q(v: String) =
        if (v.contains(';') || v.contains('"') || v.contains('\n') || v.contains('\r'))
            "\"${v.replace("\"", "\"\"")}\"" else v

    /**
     * Export CSV des NOUVEAUX gilets (séparé des résultats de test,
     * décision 13/12/2026) : importé côté Stagadon via /fleet/import/nouveaux.
     * Un gilet sans n° de série est accepté avec son seul ID club.
     */
    fun exportNouveauxCsv(nouveaux: List<NouveauGilet>): String {
        val sb = StringBuilder()
        sb.append("Modèle;ID canonique;ID club;Horodatage\n")
        nouveaux.forEach { n ->
            sb.append(listOf(q(n.modele), q(n.idCanonique), q(n.idClub), q(n.horodatage)).joinToString(";")).append('\n')
        }
        return sb.toString()
    }

    /** Export des résultats : délègue au code pur testé en CI. */
    fun exportCsv(resultats: List<Resultat>, gilets: List<Gilet> = emptyList()): String =
        CsvExport.exportCsv(resultats, gilets)

    /** Export de la feuille complète : délègue au code pur testé en CI. */
    fun exportFeuilleComplete(gilets: List<Gilet>, resultats: List<Resultat>): String =
        CsvExport.exportFeuilleComplete(gilets, resultats)
}


