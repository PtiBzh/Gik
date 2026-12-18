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
 * Scan avec focus forcé (15/12/2026, Core-X7).
 * v2.3.2 (18/12/2026) : image floue « une fois sur deux » — trois causes :
 * le one-shot ne partait que toutes les 3 s (départ 800 ms), certains drivers
 * ignorent autoFocus(null), et un 2e autoFocus sans cancelAutoFocus() peut
 * être ignoré. Corrections : one-shot toutes les 1,5 s (départ 400 ms),
 * cancelAutoFocus() avant chaque demande, callback NON NULL, et TAP sur
 * l'écran pour refocaliser à la demande.
 * v1.9 : focusMode CONTINUOUS + autoFocus() one-shot via la caméra de la lib
 * (champ privé cameraManager atteint par réflexion, CameraManager.getCamera()
 * est public). Contournement robuste quand le driver ne fait pas le focus
 * continu en preview.
 * v1.8 : choix de la caméra arrière via Camera2 sans l'ouvrir.
 */
class ScanActivity : CaptureActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private var decorated: DecoratedBarcodeView? = null

    /** One-shot AF via l'ancienne API Camera1 de la lib (réflexion). */
    private fun forcerFocus() {
        try {
            val bv = decorated?.barcodeView ?: return
            var c: Class<*>? = bv.javaClass
            var f: Field? = null
            while (c != null && f == null) {
                try { f = c.getDeclaredField("cameraManager") } catch (e: NoSuchFieldException) { c = c.superclass }
            }
            f?.isAccessible = true
            val cm = f?.get(bv)
            val cam = cm?.javaClass?.getMethod("getCamera")?.invoke(cm) as? Camera ?: return
            // Certains drivers ignorent un autoFocus sans cancel préalable,
            // et un callback null peut aussi être ignoré : on blinde les deux.
            runCatching { cam.cancelAutoFocus() }
            cam.autoFocus { _, _ -> }
        } catch (e: Exception) {
            Log.w("GikScan", "autoFocus manuel: " + e.message)
        }
    }

    private val focusRunnable = object : Runnable {
        override fun run() {
            forcerFocus()
            handler.postDelayed(this, 1500)
        }
    }

    override fun initializeContent(): DecoratedBarcodeView {
        val v = super.initializeContent()
        decorated = v
        val cs = CameraSettings()
        cs.isAutoFocusEnabled = false  // plus d'AutoFocusManager lib : c'est le handler qui pilote (évite le double autofocus qui bloque preview/scan)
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
        // v2.3.2 : TAP sur l'écran = refocalisation immédiate. Si l'image
        // est floue, un tap suffit au lieu d'attendre le prochain tick.
        v.setOnClickListener { forcerFocus() }
        Toast.makeText(this, "Gik scan: cameraId=$bestId score=$bestScore — tap pour refocaliser", Toast.LENGTH_LONG).show()
        return v
    }

    override fun onResume() {
        super.onResume()
        handler.postDelayed(focusRunnable, 400)
    }

    override fun onPause() {
        handler.removeCallbacks(focusRunnable)
        super.onPause()
    }
}
