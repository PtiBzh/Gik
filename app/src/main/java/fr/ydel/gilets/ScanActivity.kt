package fr.ydel.gilets

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.widget.Toast
import com.journeyapps.barcodescanner.CaptureActivity
import com.journeyapps.barcodescanner.DecoratedBarcodeView
import com.journeyapps.barcodescanner.camera.CameraSettings

/**
 * Scan avec focus force (15/12/2026, Core-X7).
 * v1.8 : la camera arriere est choisie via Camera2 (lecture des
 * characteristics, SANS ouvrir) — en v1.7 ouvrir chaque camera en Camera1
 * plantait l ouverture de la preview (ecran noir).
 * focusMode = CONTINUOUS quand la camera le supporte.
 */
class ScanActivity : CaptureActivity() {
    override fun initializeContent(): DecoratedBarcodeView {
        val view = super.initializeContent()
        val cs = CameraSettings()
        cs.isAutoFocusEnabled = true
        cs.focusMode = CameraSettings.FocusMode.CONTINUOUS
        var bestId = -1
        var bestScore = -1
        val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
        for (id in cm.cameraIdList) {
            val ch = cm.getCameraCharacteristics(id)
            if (ch.get(CameraCharacteristics.LENS_FACING) != CameraCharacteristics.LENS_FACING_BACK) continue
            val af = ch.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES) ?: IntArray(0)
            val score = when {
                CameraCharacteristics.CONTROL_AF_MODE_CONTINUOUS_PICTURE in af -> 3
                CameraCharacteristics.CONTROL_AF_MODE_MACRO in af -> 2
                CameraCharacteristics.CONTROL_AF_MODE_AUTO in af -> 1
                else -> 0
            }
            if (score > bestScore) { bestScore = score; bestId = id.toInt() }
        }
        if (bestScore >= 1 && bestId >= 0) cs.requestedCameraId = bestId
        view.cameraSettings = cs
        Toast.makeText(this, "Gik scan: cameraId=$bestId score=$bestScore", Toast.LENGTH_LONG).show()
        return view
    }
}
