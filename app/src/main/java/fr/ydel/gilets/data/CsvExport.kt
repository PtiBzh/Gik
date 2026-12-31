package fr.ydel.gilets.data

import java.math.BigDecimal
import java.util.Locale
import kotlin.math.roundToInt

/** Exports CSV purs, sans dépendance Android, afin de les tester en CI. */
object CsvExport {
    private fun q(v: String): String =
        if (v.any { it == ';' || it == '"' || it == '\n' || it == '\r' })
            "\"${v.replace("\"", "\"\"")}\""
        else v

    private fun nombre(v: Double?): String =
        v?.let { String.format(Locale.ROOT, "%.1f", it) } ?: ""

    private fun precedent(v: Double?): String =
        v?.let { BigDecimal.valueOf(it).stripTrailingZeros().toPlainString() } ?: ""

    private fun constat(r: Resultat): String {
        if (r.verdict != "HS") return "OK"
        val motifs = (r.defautsVisuels + r.defautsTactiles + r.defautsFlottabilite)
            .joinToString(", ") { DefautsEIF.libelle(it) }
        val detail = r.detailsDefauts.ifBlank { r.detailHs }.ifBlank { motifs }
        return if (detail.isBlank()) "HS" else "HS — $detail"
    }

    private fun testCell(r: Resultat): String =
        r.lecture?.let { (it * 10.0).roundToInt().toString() } ?: "-"

    /** Les 8 colonnes EIF3 sont ajoutées EN FIN : les 12 colonnes historiques ne bougent pas. */
    private fun eif3Cells(r: Resultat?): List<String> {
        if (r == null) return List(8) { "" }
        return listOf(
            r.statutVisuel,
            r.defautsVisuels.joinToString(","),
            r.statutTactile,
            r.defautsTactiles.joinToString(","),
            r.statutFlottabilite,
            r.defautsFlottabilite.joinToString(","),
            r.detailsDefauts,
            if (r.versionProtocole >= Protocole.EIF3) "EIF3" else "1",
        )
    }

    fun exportCsv(resultats: List<Resultat>, gilets: List<Gilet> = emptyList()): String {
        val parId = gilets.associateBy { it.idCanonique }
        val sb = StringBuilder()
        sb.append(Csv.ENTETE_EXPORT.joinToString(";")).append('\n')
        resultats.forEach { r ->
            val n1 = r.flottaPrecedenteN ?: parId[r.idCanonique]?.flottaPrecedenteN
            val base = listOf(
                q(r.modele), q(r.idCanonique), q(r.idClub), testCell(r),
                r.lestHg.toString(), "", nombre(r.flottaEvalueeN), nombre(r.deltaN),
                q(constat(r)), q(r.annee), precedent(n1), q(r.horodatage),
            )
            sb.append((base + eif3Cells(r).map { q(it) }).joinToString(";")).append('\n')
        }
        return sb.toString()
    }

    fun exportFeuilleComplete(gilets: List<Gilet>, resultats: List<Resultat>): String {
        val parId = resultats.associateBy { it.idCanonique }
        val sb = StringBuilder()
        sb.append(Csv.ENTETE_EXPORT.joinToString(";")).append('\n')
        gilets.forEach { g ->
            val r = parId[g.cle]
            val base = listOf(
                q(g.modele), q(g.idCanonique), q(g.idClub),
                r?.let { testCell(it) } ?: "",
                g.lestHg.toString(),
                if (g.flottaNominaleN > 0) g.flottaNominaleN.toString() else "",
                nombre(r?.flottaEvalueeN), nombre(r?.deltaN),
                q(r?.let { constat(it) } ?: ""), q(g.annee),
                precedent(g.flottaPrecedenteN), q(r?.horodatage ?: ""),
            )
            sb.append((base + eif3Cells(r).map { q(it) }).joinToString(";")).append('\n')
        }
        return sb.toString()
    }
}
