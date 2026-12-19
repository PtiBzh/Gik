package fr.ydel.gilets.data

import java.io.BufferedReader

/** Une ligne de la feuille de campagne (une ligne = un gilet). */
data class Gilet(
    val modele: String,
    val idCanonique: String,   // ex. 240200009
    val idClub: String,        // ex. 55-25 (peut être vide)
    val lestHg: Int,           // colonne « Lest (×100g) », ex. 110
    val flottaNominaleN: Int,  // colonne « Flotta (N) », ex. 50
    val annee: String = "",     // colonne « Année » (16/12/2026), vide si absente de la feuille
    val flottaPrecedenteN: Double? = null, // colonne « Flotta N-1 (N) » (17/12/2026) : flottabilité mesurée de la campagne précédente (export Stagadon), null si jamais mesurée
) {
    /**
     * v2.4 (18/12/2026) : clé d'identification. Les Spinlock / Neilpryde /
     * Ultim n'ont PAS de n° de série (idCanonique vide) — sans cette clé
     * composite, ils partageaient tous la clé "" et un seul test les
     * marquait tous « testés » d'un coup (ils disparaissaient des RESTANTS).
     */
    val cle: String get() = idCanonique.ifEmpty { "club:" + idClub }
}

/** Un résultat de test saisi dans l'app. */
data class Resultat(
    val idCanonique: String,
    val idClub: String,
    val modele: String,
    val mode: String,            // "poulie" ou "ancien"
    val lestHg: Int,             // recopié de la feuille (colonne Lest)
    val annee: String = "",      // recopiée de la feuille (colonne Année, 16/12)
    val lecture: Double?,        // kg nets, tare déduite (null si HS visuel)
    val hsVisuel: Boolean,       // HS VISUEL : déchirure / clip cassé / norme illisible (PAS un constat de coule/flotte)
    val detailHs: String = "",    // détail du HS visuel, ex. « déchirure »
    val flottaEvalueeN: Double?, // calculée
    val deltaN: Double?,         // flotta évaluée − nominale
    val verdict: String,         // "OK" / "HS"
    val horodatage: String,      // ISO-8601 local
    val flottaPrecedenteN: Double? = null, // recopiée de la feuille pour l'export des seuls résultats
)

/** Un gilet neuf saisi dans l'app (page ➕ NOUVEAU), en attente d'import Stagadon. */
data class NouveauGilet(
    val modele: String,      // ex. « Chesil 2XL »
    val idCanonique: String, // n° de série fabricant (peut être vide)
    val idClub: String,      // ex. 64-26 (peut être vide — un des deux IDs suffit)
    val horodatage: String,
)

object Protocole {
    const val MODE_POULIE = "poulie"   // montage poulie : lecture nette = flottabilité directe
    const val MODE_ANCIEN = "ancien"   // code conservé, retiré de l'interface en v2.2
    const val UNITE_KG = "kg"
    const val UNITE_DIXIEMES_KG = "dixiemesKg" // 1 unité saisie = 0,1 kg = 100 g
    const val G = 9.8

    /** Convertit la saisie dans l'unité choisie, puis déduit la tare (en kg). */
    fun lectureNetteKg(valeurSaisie: Double, unite: String, tareKg: Double): Double {
        val lectureKg = when (unite) {
            UNITE_KG -> valeurSaisie
            UNITE_DIXIEMES_KG -> valeurSaisie / 10.0
            else -> throw IllegalArgumentException("unité inconnue: $unite")
        }
        return lectureKg - tareKg
    }

    /**
     * Calcule la flottabilité (N) selon le mode.
     * @param lectureKg valeur nette lue au peson, en kg, tare déjà déduite
     * @param lestHg lest de la ligne (colonne ×100g), utilisé en mode ancien
     */
    fun flottabiliteN(mode: String, lectureKg: Double, lestHg: Int): Double = when (mode) {
        MODE_POULIE -> lectureKg * G
        // Code de l'ancien protocole conservé ; plus proposé dans l'interface (v2.2).
        MODE_ANCIEN -> (lestHg / 10.0 - lectureKg) * G
        else -> throw IllegalArgumentException("mode inconnu: $mode")
    }

    /** Verdict : conforme si la flottabilité évaluée atteint la nominale. */
    fun verdict(flottaEvalueeN: Double, flottaNominaleN: Int): String =
        if (flottaEvalueeN >= flottaNominaleN) "OK" else "HS"

    /**
     * Libellé du bouton rouge : c'est un HS VISUEL (décision 13/12/2026) —
     * déchirure, clip cassé, norme illisible. PAS un constat de coule/flotte,
     * qui se lit au peson. Le détail est saisi à la confirmation.
     */
    const val LABEL_HS_VISUEL = "✗ HS VISUEL (déchirure / clip / norme)"
}

/** Parsing du CSV de campagne : séparateur « ; », UTF-8 avec BOM. */
object Csv {
    /** En-tête attendu de la feuille de campagne. */
    val ENTETE = listOf(
        "Modèle", "ID canonique", "ID club", "Test (Visu ou ×100g)",
        "Lest (×100g)", "Flotta (N)", "Flotta évaluée N", "Δ (N)", "Constat", "Année",
        "Flotta N-1 (N)"  // « Année » = 10e colonne (16/12/2026) ; « Flotta N-1 (N) » = 11e (17/12/2026, feuille Stagadon)
    )

    /**
     * v2.4 (18/12/2026) : récupère les tests DÉJÀ SAISIS dans une feuille
     * (colonne Constat remplie) — indispensable après une réinstallation
     * en pleine campagne : les résultats en mémoire sont perdus, mais la
     * feuille complète exportée avant les contient. Fusion à l'import.
     */
    fun parseResultats(text: String): List<Resultat> {
        val lignes = text.replace("\uFEFF", "").lines().filter { it.isNotBlank() }
        if (lignes.isEmpty()) return emptyList()
        val sep = if (lignes[0].count { it == ';' } >= 4) ';' else ','
        val res = mutableListOf<Resultat>()
        lignes.drop(1).forEach { ligne ->
            val c = ligne.split(sep)
            if (c.size < 9) return@forEach
            val constat = c[8].trim()
            if (constat.isEmpty()) return@forEach
            val hs = constat.contains("HS", ignoreCase = true)
            val flottaEval = c.getOrNull(6)?.trim()?.replace(',', '.')?.toDoubleOrNull()
            res.add(
                Resultat(
                    idCanonique = c[1].trim().ifEmpty { "club:" + c[2].trim() },
                    idClub = c[2].trim(),
                    modele = c[0].trim(),
                    mode = Protocole.MODE_POULIE,
                    lestHg = c.getOrNull(4)?.trim()?.toIntOrNull() ?: 110,
                    annee = c.getOrNull(9)?.trim() ?: "",
                    lecture = c.getOrNull(3)?.trim()?.toDoubleOrNull()?.let { it / 10.0 }, // ×100 g -> kg nets
                    hsVisuel = hs && flottaEval == null,
                    detailHs = if (hs) constat.substringAfter("HS", "").removePrefix("—").removePrefix("-").trim() else "",
                    flottaEvalueeN = flottaEval,
                    deltaN = c.getOrNull(7)?.trim()?.replace(',', '.')?.toDoubleOrNull(),
                    verdict = if (hs) "HS" else "OK",
                    horodatage = c.getOrNull(11)?.trim() ?: "",
                    flottaPrecedenteN = c.getOrNull(10)?.trim()?.replace(',', '.')?.toDoubleOrNull(),
                )
            )
        }
        return res
    }

    fun parse(text: String): List<Gilet> {
        val lignes = text.replace("\uFEFF", "").lines().filter { it.isNotBlank() }
        if (lignes.isEmpty()) return emptyList()
        val sep = if (lignes[0].count { it == ';' } >= 4) ';' else ','
        return lignes.drop(1).mapNotNull { ligne ->
            val c = ligne.split(sep)
            if (c.size < 6) return@mapNotNull null
            val lest = c[4].trim().toIntOrNull() ?: 110
            val flotta = c[5].trim().toIntOrNull() ?: 0
            Gilet(
                modele = c[0].trim(),
                idCanonique = c[1].trim(),
                idClub = c[2].trim(),
                lestHg = lest,
                flottaNominaleN = flotta,
                annee = c.getOrNull(9)?.trim() ?: "",
                flottaPrecedenteN = c.getOrNull(10)?.trim()?.replace(',', '.')?.toDoubleOrNull(),
            )
        }
    }

    /**
     * Recherche d'un gilet depuis une saisie ou un scan.
     * Règle (cahier des charges) : n° de série exact, OU contenu dans la
     * valeur scannée ; l'ID club (ex. 55-25) matche aussi.
     */
    fun cherche(gilets: List<Gilet>, q: String): Gilet? {
        // v2.3.5 : les codes scannés peuvent traîner des caractères parasites
        // invisibles (\r, \n, tab, espaces internes — étiquettes Silh/Spinlock).
        // On nettoie avant toute comparaison, sinon « Code non reconnu » sur un
        // scan pourtant juste.
        val s = q.trim().filterNot { it == '\r' || it == '\n' || it == '\t' }
        if (s.isEmpty()) return null
        gilets.firstOrNull { it.idCanonique == s || it.idClub == s }?.let { return it }
        val sc = s.replace(" ", "")
        gilets.firstOrNull { it.idCanonique.isNotEmpty() && sc.contains(it.idCanonique) }?.let { return it }
        gilets.firstOrNull { it.idClub.isNotEmpty() && sc.contains(it.idClub) }?.let { return it }
        // Saisie partielle : préfixe sur ID canonique ou club.
        return gilets.firstOrNull { it.idCanonique.startsWith(s) || it.idClub.startsWith(s) }
    }
}


