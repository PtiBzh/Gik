package fr.ydel.gilets

import android.content.Context
import android.hardware.Camera
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.MotionEvent
import com.journeyapps.barcodescanner.CaptureActivity
import com.journeyapps.barcodescanner.DecoratedBarcodeView
import com.journeyapps.barcodescanner.camera.CameraSettings
import java.io.File
import java.lang.reflect.Field
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Scan avec focus forcé (15/12/2026, Core-X7).
 * v2.3.3 (18/12/2026) : le focus « ne bougeait pas » même au tap — le
 * forcerFocus() échouait silencieusement (réflexion ou autofocus ignoré,
 * exceptions invisibles dans le logcat). Instrumentation : chaque étape est
 * journalisée dans focus-log.txt (exportable depuis ☰ MENU), le callback AF
 * donne le RÉSULTAT du driver (ok=true/false), et le tap passe par
 * dispatchTouchEvent (le listener de la vue peut être consommé par la lib).
 * v2.3.2 : one-shot 1,5 s + cancelAutoFocus + tap.
 * v1.9 : focusMode CONTINUOUS + autoFocus() one-shot via réflexion.
 * v1.8 : choix de la caméra arrière via Camera2 sans l'ouvrir.
 */
class ScanActivity : CaptureActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private var decorated: DecoratedBarcodeView? = null

    /** Journal partagé avec le FOCUS DEBUG de la saisie (même fichier exportable). */
    private fun log(s: String) {
        val h = SimpleDateFormat("HH:mm:ss.SSS", Locale.FRANCE).format(Date())
        runCatching { File(filesDir, "focus-log.txt").appendText("$h [SCAN] $s\n") }
        Log.w("GikScan", s)
    }

    /** One-shot AF via l'ancienne API Camera1 de la lib (réflexion), journalisé. */
    private fun forcerFocus(raison: String) {
        try {
            val bv = decorated?.barcodeView ?: run { log("$raison: pas de barcodeView"); return }
            var c: Class<*>? = bv.javaClass
            var f: Field? = null
            while (c != null && f == null) {
                try { f = c.getDeclaredField("cameraManager") } catch (e: NoSuchFieldException) { c = c.superclass }
            }
            if (f == null) { log("$raison: champ cameraManager introuvable"); return }
            f.isAccessible = true
            val cm = f.get(bv) ?: run { log("$raison: cameraManager null"); return }
            val cam = cm.javaClass.getMethod("getCamera").invoke(cm) as? Camera
                ?: run { log("$raison: getCamera() null (caméra fermée ?)"); return }
            val mode = runCatching { cam.parameters?.focusMode }.getOrNull()
            runCatching { cam.cancelAutoFocus() }
            cam.autoFocus { ok, _ ->
                log("$raison: résultat AF ok=$ok (mode=$mode)")
            }
            log("$raison: autoFocus demandé (mode=$mode)")
        } catch (e: Exception) {
            log("$raison: EXC ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    private val focusRunnable = object : Runnable {
        override fun run() {
            forcerFocus("tick")
            handler.postDelayed(this, 1500)
        }
    }

    override fun initializeContent(): DecoratedBarcodeView {
        val v = super.initializeContent()
        decorated = v
        val cs = CameraSettings()
        cs.isAutoFocusEnabled = false  // l'AutoFocusManager lib reste coupé : c'est le handler qui pilote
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
        log("init: cameraId=$bestId score=$bestScore")
        return v
    }

    /** v2.3.3 : tap garanti — dispatchTouchEvent ne peut pas être consommé par la vue. */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) forcerFocus("tap")
        return super.dispatchTouchEvent(ev)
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
