package fr.ydel.gilets

import com.journeyapps.barcodescanner.CaptureActivity
import com.journeyapps.barcodescanner.DecoratedBarcodeView
import com.journeyapps.barcodescanner.camera.CameraSettings

/**
 * Activité de scan custom : force le FOCUS CONTINU de la caméra.
 *
 * Constaté le 15/12/2026 sur le Crosscall Core-X7 : en mode scan, la lib
 * laissait le focus en "auto" (one-shot, ne se redéclenche pas) et l'image
 * restait floue ; l'appli appareil photo native, elle, focusse en continu.
 * FOCUS_MODE_CONTINUOUS = ce que fait l'app photo. Si le driver ne supporte
 * pas ce mode, la lib retombe sur le mode supporté le plus proche.
 */
class ScanActivity : CaptureActivity() {
    override fun initializeContent(): DecoratedBarcodeView {
        val view = super.initializeContent()
        val cs = CameraSettings()
        cs.focusMode = CameraSettings.FOCUS_MODE_CONTINUOUS
        cs.isAutoFocusEnabled = true
        view.cameraSettings = cs
        return view
    }
}
