package fr.ydel.gilets

import android.content.Context
import android.hardware.Camera
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.journeyapps.barcodescanner.CaptureActivity
import com.journeyapps.barcodescanner.DecoratedBarcodeView
import com.journeyapps.barcodescanner.camera.CameraSettings
import java.lang.reflect.Field

/**
 * Scan avec focus force (15/12/2026, Core-X7).
 * v1.9 : focusMode CONTINUOUS + autoFocus() one-shot relance toutes les 1,5 s
 * via la camera de la lib (champ prive cameraManager atteint par reflection,
 * CameraManager.getCamera() est public). Contournement robuste quand le
 * driver ne fait pas le focus continu en preview.
 * v1.8 : choix de la camera arriere via Camera2 sans l ouvrir.
 */
class ScanActivity : CaptureActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private var decorated: DecoratedBarcodeView? = null

    private val focusRunnable = object : Runnable {
        override fun run() {
            try {
                val bv = decorated?.barcodeView ?: throw IllegalStateException("pas de vue")
                var c: Class<*>? = bv.javaClass
                var f: Field? = null
                while (c != null && f == null) {
                    try { f = c.getDeclaredField("cameraManager") } catch (e: NoSuchFieldException) { c = c.superclass }
                }
                f?.isAccessible = true
                val cm = f?.get(bv)
                val cam = cm?.javaClass?.getMethod("getCamera")?.invoke(cm) as? Camera
                cam?.autoFocus(null)
            } catch (e: Exception) {
                Log.w("GikScan", "autoFocus manuel: " + e.message)
            }
            handler.postDelayed(this, 3000)
        }
    }

    override fun initializeContent(): DecoratedBarcodeView {
        val v = super.initializeContent()
        decorated = v
        val cs = CameraSettings()
        cs.isAutoFocusEnabled = false  // plus d AutoFocusManager lib : c est le handler qui pilote (evite le double autoFocus qui bloque preview/scan)
        cs.focusMode = CameraSettings.FocusMode.CONTINUOUS
        var bestId = -1
        var bestScore = -1
        val cm2 = getSystemService(Context.CAMERA_SERVICE) as CameraManager
        for (id in cm2.cameraIdList) {
            val ch = cm2.getCameraCharacteristics(id)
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
        v.cameraSettings = cs
        Toast.makeText(this, "Gik scan: cameraId=$bestId score=$bestScore", Toast.LENGTH_LONG).show()
        return v
    }

    override fun onResume() {
        super.onResume()
        handler.postDelayed(focusRunnable, 800)
    }

    override fun onPause() {
        handler.removeCallbacks(focusRunnable)
        super.onPause()
    }
}
