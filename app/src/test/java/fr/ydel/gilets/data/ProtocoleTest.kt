package fr.ydel.gilets.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ProtocoleTest {
    @Test
    fun poulie_kg_sansTare() {
        val net = Protocole.lectureNetteKg(7.1, Protocole.UNITE_KG, 0.0)
        assertEquals(7.1, net, 1e-9)
        assertEquals(69.58, Protocole.flottabiliteN(Protocole.MODE_POULIE, net, 110), 1e-9)
    }

    @Test
    fun poulie_dixiemesDeKg_sansTare_donneLeMemeResultat() {
        val net = Protocole.lectureNetteKg(71.0, Protocole.UNITE_DIXIEMES_KG, 0.0)
        assertEquals(7.1, net, 1e-9)
        assertEquals(69.58, Protocole.flottabiliteN(Protocole.MODE_POULIE, net, 110), 1e-9)
    }

    @Test
    fun poulie_kg_avecTare() {
        val net = Protocole.lectureNetteKg(7.1, Protocole.UNITE_KG, 1.3)
        assertEquals(5.8, net, 1e-9)
        assertEquals(56.84, Protocole.flottabiliteN(Protocole.MODE_POULIE, net, 110), 1e-9)
    }

    @Test
    fun poulie_dixiemesDeKg_avecTare_donneLeMemeResultat() {
        val net = Protocole.lectureNetteKg(71.0, Protocole.UNITE_DIXIEMES_KG, 1.3)
        assertEquals(5.8, net, 1e-9)
        assertEquals(56.84, Protocole.flottabiliteN(Protocole.MODE_POULIE, net, 110), 1e-9)
    }

    @Test
    fun ancienProtocole_resteDisponibleDansLeCode() {
        // 64 ×100 g saisis = 6,4 kg ; Lest 110 = 11 kg.
        val net = Protocole.lectureNetteKg(64.0, Protocole.UNITE_DIXIEMES_KG, 0.0)
        assertEquals(6.4, net, 1e-9)
        assertEquals(45.08, Protocole.flottabiliteN(Protocole.MODE_ANCIEN, net, 110), 1e-9)
    }

    @Test
    fun verdictEif3_exigeTroisOK_etToutHSFaitHS() {
        assertEquals("OK", Protocole.verdictEif3("OK", "OK", "OK"))
        assertEquals("HS", Protocole.verdictEif3("HS", "OK", "NOT_TESTED"))
        assertEquals("HS", Protocole.verdictEif3("OK", "HS", "NOT_TESTED"))
        assertEquals("HS", Protocole.verdictEif3("OK", "OK", "HS"))
        assertEquals(null, Protocole.verdictEif3("OK", "NOT_RECORDED", "OK"))
    }
}
