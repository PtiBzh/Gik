package fr.ydel.gilets

import com.journeyapps.barcodescanner.CaptureActivity
import com.journeyapps.barcodescanner.DecoratedBarcodeView
import com.journeyapps.barcodescanner.camera.CameraSettings

/**
 * Scan (v2.3.5, 19/12/2026) : retour au mode continu MATÉRIEL seul.
 *
 * Historique : v1.9 → v2.3.4 ont empilé une boucle de focus forcé par
 * réflexion (tick 1,5 s + tap) au-dessus du mode continu. Sur le Core-X7
 * (Android 16, compat Camera1), les appels répétés cancelAutoFocus() +
 * autoFocus() sortent le capteur du mode CONTINUOUS_PICTURE et le figent
 * en one-shot : image floue dès qu'on bouge, parfois focus bloqué.
 * La réflexion n'a de toute façon jamais trouvé la caméra (journal
 * « champ introuvable », v2.3.4) — tout ce mécanisme est supprimé.
 *
 * v2.3.5 :
 *  1. Plus de Handler, plus de réflexion, plus de dispatchTouchEvent :
 *     l'AutoFocusManager de la lib gère le continu nativement.
 *  2. Plus de sélection manuelle de cameraId : la boucle v1.8 pouvait
 *     désigner un objectif macro/grand-angle incapable de faire le net
 *     à 20 cm. Caméra arrière par défaut = objectif principal.
 *  3. Metering + exposition activés : aide sur les étiquettes sombres
 *     ou en contre-jour.
 */
class ScanActivity : CaptureActivity() {
    override fun initializeContent(): DecoratedBarcodeView {
        val v = super.initializeContent()
        v.cameraSettings = CameraSettings().apply {
            isAutoFocusEnabled = true
            focusMode = CameraSettings.FocusMode.CONTINUOUS
            isMeteringEnabled = true
            isExposureEnabled = true
        }
        return v
    }
}
