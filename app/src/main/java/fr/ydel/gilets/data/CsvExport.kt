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

    /** Préserve les centièmes éventuels de la flottabilité N-1. */
    private fun precedent(v: Double?): String =
        v?.let { BigDecimal.valueOf(it).stripTrailingZeros().toPlainString() } ?: ""

    private fun constat(r: Resultat): String =
        if (r.hsVisuel && r.detailHs.isNotBlank()) "HS — ${r.detailHs}" else r.verdict

    /**
     * Cellule « Test (Visu ou ×100g) » : la lecture stockée est toujours en kg
     * nets ; on l'exporte donc en ×100 g dans les deux protocoles.
     */
    private fun testCell(r: Resultat): String = when {
        r.hsVisuel -> "-"
        else -> r.lecture?.let { (it * 10.0).roundToInt().toString() } ?: "-"
    }

    /** Export des seuls résultats : 11 colonnes campagne + Horodatage = 12. */
    fun exportCsv(resultats: List<Resultat>, gilets: List<Gilet> = emptyList()): String {
        val parId = gilets.associateBy { it.idCanonique }
        val sb = StringBuilder()
        sb.append(Csv.ENTETE.joinToString(";")).append(";Horodatage\n")
        resultats.forEach { r ->
            // Les résultats enregistrés avant la v2.2 n'ont pas de N-1 dans leur
            // JSON : on le retrouve dans la feuille couramment importée.
            val n1 = r.flottaPrecedenteN ?: parId[r.idCanonique]?.flottaPrecedenteN
            sb.append(listOf(
                q(r.modele), q(r.idCanonique), q(r.idClub), testCell(r),
                r.lestHg.toString(),
                "", // Flotta (N) nominale : reprise à la transcription
                nombre(r.flottaEvalueeN),
                nombre(r.deltaN),
                q(constat(r)), q(r.annee), precedent(n1), q(r.horodatage),
            ).joinToString(";")).append('\n')
        }
        return sb.toString()
    }

    /** Feuille complète : résultats injectés, ordre et N-1 de la feuille conservés. */
    fun exportFeuilleComplete(gilets: List<Gilet>, resultats: List<Resultat>): String {
        val parId = resultats.associateBy { it.idCanonique }
        val sb = StringBuilder()
        sb.append(Csv.ENTETE.joinToString(";")).append(";Horodatage\n")
        gilets.forEach { g ->
            val r = parId[g.idCanonique]
            sb.append(listOf(
                q(g.modele), q(g.idCanonique), q(g.idClub),
                r?.let { testCell(it) } ?: "",
                g.lestHg.toString(),
                if (g.flottaNominaleN > 0) g.flottaNominaleN.toString() else "",
                nombre(r?.flottaEvalueeN),
                nombre(r?.deltaN),
                q(r?.let { constat(it) } ?: ""), q(g.annee),
                precedent(g.flottaPrecedenteN),
                q(r?.horodatage ?: ""),
            ).joinToString(";")).append('\n')
        }
        return sb.toString()
    }
}
