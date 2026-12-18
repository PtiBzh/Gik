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
 * v2.3.4 (18/12/2026) : le journal a révélé « champ cameraManager introuvable »
 * à chaque tick — la réflexion visait un champ qui n'existe pas dans la hiérarchie
 * de BarcodeView : le focus forcé n'a JAMAIS fonctionné (v1.9 → v2.3.3), seul le
 * mode continu du driver tentait quelque chose. Corrections :
 *  1. AutoFocusManager de la lib activé (isAutoFocusEnabled=true) : chemin
 *     natif interne, sans réflexion, éprouvé sur tous les appareils.
 *  2. Réflexion du one-shot rendue tolérante : cherche cameraInstance puis
 *     cameraManager, puis getCamera()/champ camera, avec dump des noms de
 *     champs réels au premier init pour vérification.
 *  3. Dump de diagnostic conservé dans focus-log.txt.
 * v2.3.3 : journalisation détaillée + tap via dispatchTouchEvent.
 * v1.8 : choix de la caméra arrière via Camera2 sans l'ouvrir.
 */
class ScanActivity : CaptureActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private var decorated: DecoratedBarcodeView? = null
    private var dumpFait = false

    /** Journal partagé avec le FOCUS DEBUG de la saisie (même fichier exportable). */
    private fun log(s: String) {
        val h = SimpleDateFormat("HH:mm:ss.SSS", Locale.FRANCE).format(Date())
        runCatching { File(filesDir, "focus-log.txt").appendText("$h [SCAN] $s\n") }
        Log.w("GikScan", s)
    }

    private fun champs(o: Any): String {
        val noms = mutableListOf<String>()
        var c: Class<*>? = o.javaClass
        while (c != null && noms.size < 12) {
            val classe = c!!
            classe.declaredFields.forEach { noms.add("${classe.simpleName}.${it.name}") }
            c = classe.superclass
        }
        return noms.joinToString(", ")
    }

    /** One-shot AF via réflexion tolérante, journalisée. */
    private fun forcerFocus(raison: String) {
        try {
            val bv = decorated?.barcodeView ?: run { log("$raison: pas de barcodeView"); return }
            if (!dumpFait) {
                dumpFait = true
                log("dump champs vue: ${champs(bv).take(400)}")
            }
            // Chercher le holder caméra : cameraInstance (nom réel dans la lib)
            // puis cameraManager (ancien nom), en remontant la hiérarchie.
            var holder: Any? = null
            var chemin = ""
            for (nom in listOf("cameraInstance", "cameraManager")) {
                var c: Class<*>? = bv.javaClass
                var f: Field? = null
                while (c != null && f == null) {
                    try { f = c.getDeclaredField(nom) } catch (e: NoSuchFieldException) { c = c.superclass }
                }
                if (f != null) {
                    f.isAccessible = true
                    holder = f.get(bv)
                    chemin = nom
                    break
                }
            }
            if (holder == null) { log("$raison: ni cameraInstance ni cameraManager"); return }
            // Obtenir l'objet Camera : méthode getCamera() ou champ camera.
            var cam: Camera? = null
            for (m in holder.javaClass.methods) {
                if (m.name == "getCamera" && m.parameterCount == 0) {
                    runCatching { cam = m.invoke(holder) as? Camera }
                    if (cam != null) break
                }
            }
            if (cam == null) {
                var c: Class<*>? = holder.javaClass
                while (c != null && cam == null) {
                    try {
                        val f = c.getDeclaredField("camera")
                        f.isAccessible = true
                        cam = f.get(holder) as? Camera
                    } catch (e: Exception) { c = c.superclass }
                }
            }
            if (cam == null) { log("$raison: $chemin trouvé mais pas de Camera (fermée ?)"); return }
            val mode = runCatching { cam!!.parameters?.focusMode }.getOrNull()
            runCatching { cam!!.cancelAutoFocus() }
            cam!!.autoFocus { ok, _ ->
                log("$raison: résultat AF ok=$ok (mode=$mode)")
            }
            log("$raison: autoFocus demandé via $chemin (mode=$mode)")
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
        // v2.3.4 : AutoFocusManager de la lib RÉACTIVÉ — la réflexion maison
        // n'a jamais marché (mauvais nom de champ), on revient au chemin natif.
        cs.isAutoFocusEnabled = true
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
        log("init: cameraId=$bestId score=$bestScore autoFocusLib=ON")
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
