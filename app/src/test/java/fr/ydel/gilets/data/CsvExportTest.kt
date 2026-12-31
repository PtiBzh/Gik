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
    fun exportResultats_a20ColonnesEtNormaliseTestEn100g() {
        val rows = lignes(CsvExport.exportCsv(listOf(resultat())))
        assertEquals(20, rows[0].size)
        assertEquals(20, rows[1].size)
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
        assertEquals(20, rows[0].size)
        assertEquals(20, rows[1].size)
        assertEquals("71", rows[1][3])
        assertEquals("50", rows[1][5])
        assertEquals("79.38", rows[1][10])
        assertEquals(horodatage, rows[1][11])
    }

    @Test
    fun exportFeuilleComplete_garde20ColonnesPourUnGiletNonTeste() {
        val rows = lignes(CsvExport.exportFeuilleComplete(listOf(gilet()), emptyList()))
        assertEquals(20, rows[1].size)
        assertEquals("", rows[1][3])
        assertEquals("79.38", rows[1][10])
        assertEquals("", rows[1][11])
    }

    @Test
    fun cinqMesuresDu18Decembre_toutesExporteesSur20Colonnes() {
        val mesures = listOf(
            resultat().copy(idCanonique = "198512", lecture = 7.1, flottaEvalueeN = 69.58, deltaN = 19.58),
            resultat().copy(idCanonique = "281402", lecture = 4.8, flottaEvalueeN = 47.04, deltaN = 7.04, annee = "2025"),
            resultat().copy(idCanonique = "281452", lecture = 4.3, flottaEvalueeN = 42.14, deltaN = 2.14, annee = "2025"),
            resultat().copy(idCanonique = "291475", lecture = 4.2, flottaEvalueeN = 41.16, deltaN = 6.16, annee = "2025"),
            resultat().copy(idCanonique = "291629", lecture = 4.2, flottaEvalueeN = 41.16, deltaN = 6.16, annee = "2025"),
        )
        val rows = lignes(CsvExport.exportCsv(mesures))
        assertEquals(6, rows.size)
        rows.forEach { assertEquals(20, it.size) }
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

    @Test
    fun eif3_preserveLesTroisControlesEtLesMotifs() {
        val hs = resultat().copy(
            lecture = null, hsVisuel = true, flottaEvalueeN = null, deltaN = null,
            verdict = "HS", statutVisuel = "HS", statutTactile = "OK",
            statutFlottabilite = "NOT_TESTED",
            defautsVisuels = listOf("tissu_dechire", "couture_usee"),
            detailsDefauts = "Déchirure; coutures à revoir", versionProtocole = Protocole.EIF3,
        )
        val csv = CsvExport.exportCsv(listOf(hs))
        val rows = Csv.parseCsv(csv)
        assertEquals(20, rows[0].size)
        assertEquals("HS", rows[1][12])
        assertEquals("tissu_dechire,couture_usee", rows[1][13])
        assertEquals("OK", rows[1][14])
        assertEquals("NOT_TESTED", rows[1][16])
        assertEquals("Déchirure; coutures à revoir", rows[1][18])
        assertEquals("EIF3", rows[1][19])
        val relu = Csv.parseResultats(csv).single()
        assertEquals(Protocole.EIF3, relu.versionProtocole)
        assertEquals(listOf("tissu_dechire", "couture_usee"), relu.defautsVisuels)
        assertEquals("Déchirure; coutures à revoir", relu.detailsDefauts)
    }

    @Test
    fun eif3_incomplet_sansHS_nEstPasReinterpreteCommeOK() {
        val incomplet = resultat().copy(
            statutVisuel = "OK", statutTactile = "OK",
            statutFlottabilite = "NOT_TESTED", versionProtocole = Protocole.EIF3,
        )
        val relu = Csv.parseResultats(CsvExport.exportCsv(listOf(incomplet)))
        assertEquals(0, relu.size)
    }

    @Test
    fun eif3_HS_sansMotif_estIgnore() {
        val sansMotif = resultat().copy(
            verdict = "HS", statutVisuel = "HS", statutTactile = "OK",
            statutFlottabilite = "NOT_TESTED", versionProtocole = Protocole.EIF3,
        )
        val relu = Csv.parseResultats(CsvExport.exportCsv(listOf(sansMotif)))
        assertEquals(0, relu.size)
    }

    @Test
    fun ancienOK_neDevientPasTroisControlesConformes() {
        val relu = Csv.parseResultats(CsvExport.exportCsv(listOf(resultat()))).single()
        assertEquals(1, relu.versionProtocole)
        assertEquals("NOT_RECORDED", relu.statutVisuel)
        assertEquals("NOT_RECORDED", relu.statutTactile)
        assertEquals("NOT_RECORDED", relu.statutFlottabilite)
    }
}
