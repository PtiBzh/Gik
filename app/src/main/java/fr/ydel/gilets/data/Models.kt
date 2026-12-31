package fr.ydel.gilets.data

/** Une ligne de la feuille de campagne (une ligne = un gilet). */
data class Gilet(
    val modele: String,
    val idCanonique: String,
    val idClub: String,
    val lestHg: Int,
    val flottaNominaleN: Int,
    val annee: String = "",
    val flottaPrecedenteN: Double? = null,
) {
    val cle: String get() = idCanonique.ifEmpty { "club:" + idClub }
}

/**
 * Un résultat de test. Les champs EIF3 sont additifs : un ancien JSON reste
 * lisible en protocole 1 et ne devient jamais trois contrôles OK fictifs.
 */
data class Resultat(
    val idCanonique: String,
    val idClub: String,
    val modele: String,
    val mode: String,
    val lestHg: Int,
    val annee: String = "",
    val lecture: Double?,
    val hsVisuel: Boolean,
    val detailHs: String = "",
    val flottaEvalueeN: Double?,
    val deltaN: Double?,
    val verdict: String,
    val horodatage: String,
    val flottaPrecedenteN: Double? = null,
    val statutVisuel: String = if (hsVisuel) "HS" else "NOT_RECORDED",
    val statutTactile: String = "NOT_RECORDED",
    val statutFlottabilite: String =
        if (!hsVisuel && verdict == "HS") "HS" else "NOT_RECORDED",
    val defautsVisuels: List<String> = emptyList(),
    val defautsTactiles: List<String> = emptyList(),
    val defautsFlottabilite: List<String> = emptyList(),
    val detailsDefauts: String = detailHs,
    val versionProtocole: Int = 1,
)

data class NouveauGilet(
    val modele: String,
    val idCanonique: String,
    val idClub: String,
    val horodatage: String,
)

object Protocole {
    const val MODE_POULIE = "poulie"
    const val MODE_ANCIEN = "ancien"
    const val UNITE_KG = "kg"
    const val UNITE_DIXIEMES_KG = "dixiemesKg"
    const val G = 9.8
    const val EIF3 = 2

    fun lectureNetteKg(valeurSaisie: Double, unite: String, tareKg: Double): Double {
        val lectureKg = when (unite) {
            UNITE_KG -> valeurSaisie
            UNITE_DIXIEMES_KG -> valeurSaisie / 10.0
            else -> throw IllegalArgumentException("unité inconnue: $unite")
        }
        return lectureKg - tareKg
    }

    fun flottabiliteN(mode: String, lectureKg: Double, lestHg: Int): Double = when (mode) {
        MODE_POULIE -> lectureKg * G
        MODE_ANCIEN -> (lestHg / 10.0 - lectureKg) * G
        else -> throw IllegalArgumentException("mode inconnu: $mode")
    }

    fun verdict(flottaEvalueeN: Double, flottaNominaleN: Int): String =
        if (flottaEvalueeN >= flottaNominaleN) "OK" else "HS"

    /** Verdict global EIF3 : trois OK pour OK, sinon tout HS fait HS. */
    fun verdictEif3(visuel: String, tactile: String, flottabilite: String): String? = when {
        listOf(visuel, tactile, flottabilite).any { it == "HS" } -> "HS"
        visuel == "OK" && tactile == "OK" && flottabilite == "OK" -> "OK"
        else -> null
    }
}

/** Listes fermées partagées par l'UI, le JSON local et le CSV EIF3. */
object DefautsEIF {
    val VISUELS = linkedMapOf(
        "tissu_dechire" to "Déchirure / trou du tissu",
        "couture_usee" to "Couture usée ou détachée",
        "fermeture_defectueuse" to "Fermeture / boucle défectueuse",
        "marquage_illisible" to "Marquage / étiquette absent ou effacé",
        "date_limite_depassee" to "Date limite dépassée (notice)",
        "notice_manquante" to "Notice fabricant manquante",
        "marquage_ce_absent" to "Marquage CE / référence absent",
        "autre_visuel" to "Autre défaut visuel",
    )
    val TACTILES = linkedMapOf(
        "mousse_alteree" to "Mousse altérée, dure, comprimée ou déformée",
        "cloisonnement_defectueux" to "Mousse déplacée / cloisonnement défectueux",
        "autre_tactile" to "Autre défaut tactile",
    )
    val FLOTTABILITE = linkedMapOf(
        "flottabilite_insuffisante" to "Flottabilité insuffisante",
        "remontee_impossible" to "Ne remonte pas / reste entre deux eaux",
        "autre_flottabilite" to "Autre défaut de flottabilité",
    )

    fun libelle(code: String): String =
        VISUELS[code] ?: TACTILES[code] ?: FLOTTABILITE[code] ?: code
}

/** Parsing CSV avec en-têtes, guillemets, séparateurs protégés et CRLF. */
object Csv {
    val ENTETE = listOf(
        "Modèle", "ID canonique", "ID club", "Test (Visu ou ×100g)",
        "Lest (×100g)", "Flotta (N)", "Flotta évaluée N", "Δ (N)", "Constat", "Année",
        "Flotta N-1 (N)",
    )
    val ENTETE_EIF3 = listOf(
        "Visuel", "Défauts visuels", "Tactile", "Défauts tactiles",
        "Flottabilité", "Défauts flottabilité", "Détails défauts", "Version protocole",
    )
    val ENTETE_EXPORT = ENTETE + "Horodatage" + ENTETE_EIF3

    fun parseCsv(text: String, sep: Char = ';'): List<List<String>> {
        val rows = mutableListOf<MutableList<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        val s = text.replace("\uFEFF", "")
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == '"' && quoted && i + 1 < s.length && s[i + 1] == '"' -> {
                    field.append('"'); i++
                }
                c == '"' -> quoted = !quoted
                c == sep && !quoted -> { row.add(field.toString()); field.clear() }
                c == '\n' && !quoted -> {
                    row.add(field.toString()); field.clear()
                    if (row.any { it.isNotBlank() }) rows.add(row)
                    row = mutableListOf()
                }
                c == '\r' && !quoted && i + 1 < s.length && s[i + 1] == '\n' -> Unit
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row.add(field.toString())
            if (row.any { it.isNotBlank() }) rows.add(row)
        }
        return rows.map { r -> r.map { it.trim() } }
    }

    private fun separateur(header: String): Char =
        if (header.count { it == ';' } >= 4) ';' else ','

    private fun cell(row: List<String>, headers: Map<String, Int>, name: String): String =
        headers[name]?.let { row.getOrNull(it)?.trim() } ?: ""

    private fun codes(value: String): List<String> =
        value.split(',', '|').map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    fun parseResultats(text: String): List<Resultat> {
        val lines = text.replace("\uFEFF", "").lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()
        val rows = parseCsv(text, separateur(lines[0]))
        if (rows.isEmpty()) return emptyList()
        val headers = rows[0].mapIndexed { i, h -> h to i }.toMap()
        if (!headers.containsKey("Constat")) return emptyList()
        return rows.drop(1).mapNotNull { c ->
            val constat = cell(c, headers, "Constat")
            val version = cell(c, headers, "Version protocole")
            val eif3 = version.equals("EIF3", true) || version == "2"
            if (constat.isEmpty() && !eif3) return@mapNotNull null
            if (constat.isEmpty() && cell(c, headers, "Visuel").isEmpty()) return@mapNotNull null
            val idClub = cell(c, headers, "ID club")
            val id = cell(c, headers, "ID canonique").ifEmpty { "club:$idClub" }
            val flottaEval = cell(c, headers, "Flotta évaluée N").replace(',', '.').toDoubleOrNull()
            val hs = constat.contains("HS", true)
            val detail = if (hs) constat.substringAfter("HS", "")
                .removePrefix("—").removePrefix("-").trim() else ""
            if (!eif3) {
                return@mapNotNull Resultat(
                    idCanonique = id, idClub = idClub, modele = cell(c, headers, "Modèle"),
                    mode = Protocole.MODE_POULIE,
                    lestHg = cell(c, headers, "Lest (×100g)").toIntOrNull() ?: 110,
                    annee = cell(c, headers, "Année"),
                    lecture = cell(c, headers, "Test (Visu ou ×100g)").toDoubleOrNull()?.let { it / 10.0 },
                    hsVisuel = hs && flottaEval == null, detailHs = detail,
                    flottaEvalueeN = flottaEval,
                    deltaN = cell(c, headers, "Δ (N)").replace(',', '.').toDoubleOrNull(),
                    verdict = if (hs) "HS" else "OK",
                    horodatage = cell(c, headers, "Horodatage"),
                    flottaPrecedenteN = cell(c, headers, "Flotta N-1 (N)").replace(',', '.').toDoubleOrNull(),
                    statutVisuel = cell(c, headers, "Visuel").ifBlank {
                        if (hs && flottaEval == null) "HS" else "NOT_RECORDED"
                    },
                    statutTactile = cell(c, headers, "Tactile").ifBlank { "NOT_RECORDED" },
                    statutFlottabilite = cell(c, headers, "Flottabilité").ifBlank {
                        if (!hs || flottaEval == null) "NOT_RECORDED" else "HS"
                    },
                    defautsVisuels = codes(cell(c, headers, "Défauts visuels")),
                    defautsTactiles = codes(cell(c, headers, "Défauts tactiles")),
                    defautsFlottabilite = codes(cell(c, headers, "Défauts flottabilité")),
                    detailsDefauts = cell(c, headers, "Détails défauts").ifBlank { detail },
                    versionProtocole = 1,
                )
            }
            val visuel = cell(c, headers, "Visuel")
            val tactile = cell(c, headers, "Tactile")
            val flottabilite = cell(c, headers, "Flottabilité")
            val defVis = codes(cell(c, headers, "Défauts visuels"))
            val defTac = codes(cell(c, headers, "Défauts tactiles"))
            val defFlotta = codes(cell(c, headers, "Défauts flottabilité"))
            val details = cell(c, headers, "Détails défauts")
            if (visuel !in listOf("OK", "HS") || tactile !in listOf("OK", "HS") ||
                flottabilite !in listOf("OK", "HS", "NOT_TESTED")
            ) return@mapNotNull null
            if (visuel == "HS" && defVis.isEmpty() ||
                tactile == "HS" && defTac.isEmpty() ||
                flottabilite == "HS" && defFlotta.isEmpty()
            ) return@mapNotNull null
            val verdictGlobal = Protocole.verdictEif3(visuel, tactile, flottabilite)
                ?: return@mapNotNull null
            Resultat(
                idCanonique = id, idClub = idClub, modele = cell(c, headers, "Modèle"),
                mode = Protocole.MODE_POULIE,
                lestHg = cell(c, headers, "Lest (×100g)").toIntOrNull() ?: 110,
                annee = cell(c, headers, "Année"),
                lecture = cell(c, headers, "Test (Visu ou ×100g)").toDoubleOrNull()?.let { it / 10.0 },
                hsVisuel = visuel == "HS",
                detailHs = details.ifBlank { (defVis + defTac + defFlotta).joinToString(", ") { DefautsEIF.libelle(it) } },
                flottaEvalueeN = flottaEval,
                deltaN = cell(c, headers, "Δ (N)").replace(',', '.').toDoubleOrNull(),
                verdict = verdictGlobal,
                horodatage = cell(c, headers, "Horodatage"),
                flottaPrecedenteN = cell(c, headers, "Flotta N-1 (N)").replace(',', '.').toDoubleOrNull(),
                statutVisuel = visuel, statutTactile = tactile, statutFlottabilite = flottabilite,
                defautsVisuels = defVis, defautsTactiles = defTac, defautsFlottabilite = defFlotta,
                detailsDefauts = details, versionProtocole = Protocole.EIF3,
            )
        }
    }

    fun parse(text: String): List<Gilet> {
        val lines = text.replace("\uFEFF", "").lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()
        val rows = parseCsv(text, separateur(lines[0]))
        if (rows.isEmpty()) return emptyList()
        val headers = rows[0].mapIndexed { i, h -> h to i }.toMap()
        if (!headers.containsKey("Modèle") || !headers.containsKey("Flotta (N)")) return emptyList()
        return rows.drop(1).mapNotNull { c ->
            val modele = cell(c, headers, "Modèle")
            if (modele.isEmpty()) return@mapNotNull null
            Gilet(
                modele = modele,
                idCanonique = cell(c, headers, "ID canonique"),
                idClub = cell(c, headers, "ID club"),
                lestHg = cell(c, headers, "Lest (×100g)").toIntOrNull() ?: 110,
                flottaNominaleN = cell(c, headers, "Flotta (N)").toIntOrNull() ?: 0,
                annee = cell(c, headers, "Année"),
                flottaPrecedenteN = cell(c, headers, "Flotta N-1 (N)").replace(',', '.').toDoubleOrNull(),
            )
        }
    }

    fun cherche(gilets: List<Gilet>, q: String): Gilet? {
        val s = q.trim().filterNot { it == '\r' || it == '\n' || it == '\t' }
        if (s.isEmpty()) return null
        gilets.firstOrNull { it.idCanonique == s || it.idClub == s }?.let { return it }
        val sc = s.replace(" ", "")
        gilets.firstOrNull { it.idCanonique.isNotEmpty() && sc.contains(it.idCanonique) }?.let { return it }
        gilets.firstOrNull { it.idClub.isNotEmpty() && sc.contains(it.idClub) }?.let { return it }
        return gilets.firstOrNull { it.idCanonique.startsWith(s) || it.idClub.startsWith(s) }
    }
}
