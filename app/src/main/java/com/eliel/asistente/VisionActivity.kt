package com.eliel.asistente

import android.Manifest
import android.app.KeyguardManager
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.Surface
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Locale
import java.util.concurrent.Executors

class VisionActivity : AppCompatActivity() {
    companion object {
        // Kept for the existing voice entry points. It no longer authorizes automatic capture or upload.
        const val EXTRA_AUTO_ANALYZE = "nexo_vision_auto_analyze"
        private const val MAX_IMAGE_EDGE = 1280
    }

    private lateinit var previewView: PreviewView
    private lateinit var photoView: ImageView
    private lateinit var stateText: TextView
    private lateinit var resultText: TextView
    private lateinit var resultCard: View
    private lateinit var captureButton: Button
    private lateinit var sendButton: Button
    private lateinit var discardButton: Button
    private lateinit var modeButton: Button
    private var provider: ProcessCameraProvider? = null
    private var imageCapture: ImageCapture? = null
    private var stagedPhoto: Bitmap? = null
    private var request: NexoVisionRequest? = null
    private var selectedMode = NexoVisionPrompt.DESCRIBE
    private var generation = 0
    private var speakResults = false
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val worker = Executors.newSingleThreadExecutor()

    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!::stateText.isInitialized || isFinishing) return@registerForActivityResult
        if (granted && usable() && imageCapture == null) startCamera()
        else if (!granted) stateText.text = "No diste permiso de cámara. Puedes volver a abrir Visión para intentarlo."
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (!isUnlocked()) {
            finish()
            return
        }
        setContentView(R.layout.activity_vision)
        // Remove the temporary file format left by older versions, if present.
        cacheDir.resolve("nexo_vision_latest.jpg").delete()
        speakResults = intent.getBooleanExtra(EXTRA_AUTO_ANALYZE, false)

        previewView = findViewById(R.id.visionPreview)
        photoView = findViewById(R.id.visionPhoto)
        stateText = findViewById(R.id.visionStateText)
        resultText = findViewById(R.id.visionResultText)
        resultCard = findViewById(R.id.visionResultCard)
        captureButton = findViewById(R.id.visionCaptureButton)
        sendButton = findViewById(R.id.visionSendButton)
        discardButton = findViewById(R.id.visionDiscardButton)
        modeButton = findViewById(R.id.visionModeButton)

        captureButton.setOnClickListener { takePhoto() }
        sendButton.setOnClickListener { sendPhoto() }
        discardButton.setOnClickListener {
            resetPhoto()
            stateText.text = "Captura descartada. No se envió a Gemini."
        }
        modeButton.setOnClickListener {
            val modes = NexoVisionPrompt.entries
            MaterialAlertDialogBuilder(this)
                .setTitle("Tipo de análisis")
                .setSingleChoiceItems(modes.map { it.label }.toTypedArray(), selectedMode.ordinal) { dialog, index ->
                    selectedMode = modes[index]
                    modeButton.text = "Tipo: " + selectedMode.label
                    dialog.dismiss()
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }
        findViewById<Button>(R.id.visionCloseButton).setOnClickListener { finish() }

        modeButton.text = "Tipo: " + selectedMode.label
        refreshButtons()
        if (speakResults) {
            tts = TextToSpeech(this) { status ->
                runOnUiThread {
                    if (status != TextToSpeech.SUCCESS || isFinishing || isDestroyed) return@runOnUiThread
                    val engine = tts ?: return@runOnUiThread
                    val languages = listOf(Locale.forLanguageTag("es-PA"), Locale.forLanguageTag("es"))
                    ttsReady = languages.any { engine.setLanguage(it) >= TextToSpeech.LANG_AVAILABLE }
                }
            }
        }
        if (!hasCameraPermission()) cameraPermission.launch(Manifest.permission.CAMERA)
    }

    override fun onStart() {
        super.onStart()
        if (!::captureButton.isInitialized) return
        if (!isUnlocked()) {
            finish()
            return
        }
        if (hasCameraPermission()) startCamera()
    }

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun isUnlocked(): Boolean =
        getSystemService(KeyguardManager::class.java)?.isDeviceLocked == false

    private fun usable(): Boolean = !isFinishing && !isDestroyed && isUnlocked() &&
        lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    private fun startCamera() {
        stateText.text = "Preparando cámara…"
        val sequence = ++generation
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            if (sequence != generation || !usable()) return@addListener
            runCatching {
                val cameraProvider = providerFuture.get()
                provider = cameraProvider
                val rotation = previewView.display?.rotation ?: Surface.ROTATION_0
                val preview = Preview.Builder().setTargetRotation(rotation).build()
                    .also { it.setSurfaceProvider(previewView.surfaceProvider) }
                val capture = ImageCapture.Builder()
                    .setTargetRotation(rotation)
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
                imageCapture = capture
                stateText.text = "Cámara lista. Captura una foto para revisarla antes de enviarla."
                refreshButtons()
            }.onFailure {
                imageCapture = null
                stateText.text = "No pude iniciar la cámara. Ciérrala en otras apps y vuelve a abrir Visión."
                refreshButtons()
                NexoActionLog.add(this, "Vision", "Error al iniciar CameraX", false)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun takePhoto() {
        val capture = imageCapture ?: return
        if (!usable() || request != null || stagedPhoto != null || !captureButton.isEnabled) return
        previewView.display?.let { capture.targetRotation = it.rotation }
        captureButton.isEnabled = false
        resultCard.visibility = View.GONE
        resultText.text = ""
        stateText.text = "Capturando…"
        val sequence = generation
        previewView.display?.rotation?.let { capture.targetRotation = it }

        capture.takePicture(ContextCompat.getMainExecutor(this), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                if (sequence != generation || !usable()) {
                    image.close()
                    return
                }
                worker.execute {
                    val photo = runCatching { preparePhoto(image) }.getOrNull()
                    image.close()
                    runOnUiThread {
                        if (sequence != generation || !usable()) {
                            photo?.recycle()
                            return@runOnUiThread
                        }
                        if (photo == null) {
                            stateText.text = "No pude preparar la captura."
                        } else {
                            stagedPhoto = photo
                            photoView.setImageBitmap(photo)
                            photoView.visibility = View.VISIBLE
                            previewView.visibility = View.INVISIBLE
                            stateText.text = "Captura en memoria. Aún no se ha enviado."
                        }
                        refreshButtons()
                    }
                }
            }

            override fun onError(exception: ImageCaptureException) {
                if (sequence != generation || !usable()) return
                stateText.text = "No pude capturar la imagen."
                refreshButtons()
                NexoActionLog.add(this@VisionActivity, "Vision", "Error de captura CameraX", false)
            }
        })
    }

    private fun preparePhoto(image: ImageProxy): Bitmap {
        val original = image.toBitmap()
        val maxEdge = maxOf(original.width, original.height)
        val scale = if (maxEdge > MAX_IMAGE_EDGE) MAX_IMAGE_EDGE.toFloat() / maxEdge else 1f
        val rotation = image.imageInfo.rotationDegrees.toFloat()
        if (scale == 1f && rotation == 0f) return original
        return try {
            Bitmap.createBitmap(original, 0, 0, original.width, original.height, Matrix().apply {
                postScale(scale, scale)
                postRotate(rotation)
            }, true).also { if (it !== original) original.recycle() }
        } catch (error: Throwable) {
            original.recycle()
            throw error
        }
    }

    private fun sendPhoto() {
        val photo = stagedPhoto ?: return
        if (!usable() || request != null) return
        if (!NexoSecretStore.hasApiKey(this)) {
            stateText.text = "Configura la clave de Gemini en Intelligence. Esta captura sigue sin enviarse."
            return
        }
        val operation = NexoVisionRequest()
        request = operation
        stagedPhoto = null
        photoView.setImageDrawable(null)
        photoView.visibility = View.GONE
        previewView.visibility = View.VISIBLE
        stateText.text = "Enviando y analizando en Gemini…"
        refreshButtons()
        val sequence = generation
        val mode = selectedMode
        val appContext = applicationContext
        worker.execute {
            val result = try {
                GeminiVisionEngine(appContext).analyze(photo, mode, operation)
            } finally {
                photo.recycle()
            }
            runOnUiThread {
                if (sequence != generation || request !== operation || !usable()) return@runOnUiThread
                request = null
                result.onSuccess {
                    resultText.text = it.summary
                    resultCard.visibility = View.VISIBLE
                    stateText.text = "Análisis completado. NEXO no guardó la captura ni el resultado."
                    if (ttsReady) tts?.speak(it.summary, TextToSpeech.QUEUE_FLUSH, null, "nexo_vision_result")
                    NexoRuntimeState.clearIssue(this, "Vision")
                    NexoActionLog.add(this, "Vision", "Análisis en Gemini completado")
                }.onFailure {
                    val guidance = NexoRecoveryPolicy.fromThrowable("Vision", it)
                    stateText.text = guidance.userMessage
                    NexoRuntimeState.markIssue(this, "Vision", "No se completó el análisis")
                    NexoActionLog.add(this, "Vision", "No se completó el análisis", false)
                }
                refreshButtons()
            }
        }
    }

    private fun resetPhoto() {
        photoView.setImageDrawable(null)
        photoView.visibility = View.GONE
        previewView.visibility = View.VISIBLE
        stagedPhoto?.recycle()
        stagedPhoto = null
        refreshButtons()
    }

    private fun refreshButtons() {
        val hasPhoto = stagedPhoto != null
        captureButton.isEnabled = imageCapture != null && !hasPhoto && request == null
        captureButton.visibility = if (hasPhoto) View.GONE else View.VISIBLE
        sendButton.visibility = if (hasPhoto) View.VISIBLE else View.GONE
        discardButton.visibility = if (hasPhoto) View.VISIBLE else View.GONE
        modeButton.isEnabled = request == null
    }

    override fun onStop() {
        generation++
        request?.cancel()
        request = null
        provider?.unbindAll()
        imageCapture = null
        tts?.stop()
        if (::photoView.isInitialized) {
            resetPhoto()
            resultCard.visibility = View.GONE
            resultText.text = ""
        }
        super.onStop()
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        // Finish queued cleanup without blocking the UI or interrupting bitmap disposal.
        worker.shutdown()
        super.onDestroy()
    }
}
