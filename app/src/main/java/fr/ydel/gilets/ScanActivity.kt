package fr.ydel.gilets

import android.hardware.Camera
import android.widget.Toast
import com.journeyapps.barcodescanner.CaptureActivity
import com.journeyapps.barcodescanner.DecoratedBarcodeView
import com.journeyapps.barcodescanner.camera.CameraSettings

/**
 * Scan avec focus force (15/12/2026, Core-X7).
 * - focusMode = CONTINUOUS (ce que fait l appli photo native) ;
 * - cameraId choisi automatiquement : la camera arriere qui supporte
 *   continuous-picture, sinon macro, sinon auto (sinon la 1re arriere).
 *   Motif : zxing ouvre par defaut la 1re camera back, souvent l UWA
 *   a focus fixe -> image floue au scan.
 * Le Toast affiche le choix pour diagnostic.
 */
class ScanActivity : CaptureActivity() {
    override fun initializeContent(): DecoratedBarcodeView {
        val view = super.initializeContent()
        val cs = CameraSettings()
        cs.isAutoFocusEnabled = true
        cs.focusMode = CameraSettings.FocusMode.CONTINUOUS
        var bestId = -1
        var bestScore = -1
        for (id in 0 until Camera.getNumberOfCameras()) {
            val info = Camera.CameraInfo()
            Camera.getCameraInfo(id, info)
            if (info.facing != Camera.CameraInfo.CAMERA_FACING_BACK) continue
            val cam = Camera.open(id)
            val modes = cam.parameters.supportedFocusModes
            cam.release()
            val score = when {
                modes != null && modes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE) -> 3
                modes != null && modes.contains(Camera.Parameters.FOCUS_MODE_MACRO) -> 2
                modes != null && modes.contains(Camera.Parameters.FOCUS_MODE_AUTO) -> 1
                else -> 0
            }
            if (score > bestScore) { bestScore = score; bestId = id }
        }
        if (bestId >= 0) cs.requestedCameraId = bestId
        view.cameraSettings = cs
        Toast.makeText(this, "Gik scan: cameraId=$bestId score=$bestScore", Toast.LENGTH_LONG).show()
        return view
    }
}
