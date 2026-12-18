package fr.ydel.gilets.data

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class CsvExportTest {
    private val horodatage = "2026-12-18 10:20:46"

    private fun resultat() = Resultat(
        idCanonique = "198512",
        idClub = "55-25",
        modele = "Club L/XL",
        mode = Protocole.MODE_POULIE,
        lestHg = 110,
        annee = "2025",
        lecture = 7.1, // kg nets stockés en interne
        hsVisuel = false,
        flottaEvalueeN = 69.58,
        deltaN = 19.58,
        verdict = "OK",
        horodatage = horodatage,
        flottaPrecedenteN = 79.38,
    )

    private fun gilet() = Gilet(
        modele = "Club L/XL",
        idCanonique = "198512",
        idClub = "55-25",
        lestHg = 110,
        flottaNominaleN = 50,
        annee = "2025",
        flottaPrecedenteN = 79.38,
    )

    private fun lignes(csv: String): List<List<String>> =
        csv.lines().filter { it.isNotEmpty() }.map { it.split(';') }

    @Test
    fun exportResultats_a12ColonnesEtNormaliseTestEn100g() {
        val rows = lignes(CsvExport.exportCsv(listOf(resultat())))
        assertEquals(12, rows[0].size)
        assertEquals(12, rows[1].size)
        assertEquals("71", rows[1][3])
        assertEquals("69.6", rows[1][6])
        assertEquals("19.6", rows[1][7])
        assertEquals("79.38", rows[1][10])
        assertEquals(horodatage, rows[1][11])
    }

    @Test
    fun exportResultats_recupereN1DansLaFeuillePourUnAncienResultat() {
        val ancien = resultat().copy(flottaPrecedenteN = null)
        val rows = lignes(CsvExport.exportCsv(listOf(ancien), listOf(gilet())))
        assertEquals("79.38", rows[1][10])
        assertEquals(horodatage, rows[1][11])
    }

    @Test
    fun exportFeuilleComplete_placeN1EtHorodatageAuxBonnesPositions() {
        val rows = lignes(CsvExport.exportFeuilleComplete(listOf(gilet()), listOf(resultat())))
        assertEquals(12, rows[0].size)
        assertEquals(12, rows[1].size)
        assertEquals("71", rows[1][3])
        assertEquals("50", rows[1][5])
        assertEquals("79.38", rows[1][10])
        assertEquals(horodatage, rows[1][11])
    }

    @Test
    fun exportFeuilleComplete_garde12ColonnesPourUnGiletNonTeste() {
        val rows = lignes(CsvExport.exportFeuilleComplete(listOf(gilet()), emptyList()))
        assertEquals(12, rows[1].size)
        assertEquals("", rows[1][3])
        assertEquals("79.38", rows[1][10])
        assertEquals("", rows[1][11])
    }

    @Test
    fun cinqMesuresDu18Decembre_toutesExporteesSur12Colonnes() {
        val mesures = listOf(
            resultat().copy(idCanonique = "198512", lecture = 7.1, flottaEvalueeN = 69.58, deltaN = 19.58),
            resultat().copy(idCanonique = "281402", lecture = 4.8, flottaEvalueeN = 47.04, deltaN = 7.04, annee = "2025"),
            resultat().copy(idCanonique = "281452", lecture = 4.3, flottaEvalueeN = 42.14, deltaN = 2.14, annee = "2025"),
            resultat().copy(idCanonique = "291475", lecture = 4.2, flottaEvalueeN = 41.16, deltaN = 6.16, annee = "2025"),
            resultat().copy(idCanonique = "291629", lecture = 4.2, flottaEvalueeN = 41.16, deltaN = 6.16, annee = "2025"),
        )
        val rows = lignes(CsvExport.exportCsv(mesures))
        assertEquals(6, rows.size)
        rows.forEach { assertEquals(12, it.size) }
        assertEquals(listOf("71", "48", "43", "42", "42"), rows.drop(1).map { it[3] })
        rows.drop(1).forEach { assertEquals(horodatage, it[11]) }
    }

    @Test
    fun nombresCsv_restentAvecUnPointSousLocaleFrancaise() {
        val ancienne = Locale.getDefault()
        try {
            Locale.setDefault(Locale.FRANCE)
            val rows = lignes(CsvExport.exportCsv(listOf(resultat())))
            assertEquals("69.6", rows[1][6])
            assertEquals("19.6", rows[1][7])
            assertEquals("79.38", rows[1][10])
        } finally {
            Locale.setDefault(ancienne)
        }
    }
}
