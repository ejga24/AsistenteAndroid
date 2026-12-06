package com.eliel.asistente

import android.app.KeyguardManager
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.net.URI
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.HttpsURLConnection

class NexoWebhookActivity : AppCompatActivity() {
    private lateinit var summary: TextView
    private lateinit var status: TextView
    private lateinit var send: MaterialButton
    private lateinit var clear: MaterialButton
    private val active = AtomicBoolean(false)
    private val sending = AtomicBoolean(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The webhook identifier is a secret; avoid screenshots and recents snapshots.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContentView(R.layout.activity_nexo_webhook)
        summary = findViewById(R.id.nexoWebhookSummary)
        status = findViewById(R.id.nexoWebhookStatus)
        send = findViewById(R.id.nexoWebhookSend)
        clear = findViewById(R.id.nexoWebhookClear)
        findViewById<MaterialButton>(R.id.nexoWebhookConfigure).setOnClickListener { configure() }
        send.setOnClickListener { confirmSend() }
        clear.setOnClickListener { confirmClear() }
        refresh()
    }

    override fun onResume() {
        super.onResume()
        active.set(true)
        refresh()
    }

    override fun onPause() {
        active.set(false)
        super.onPause()
    }

    private fun unlocked() = !getSystemService(KeyguardManager::class.java).isDeviceLocked

    private fun saved(): URI? = NexoPrivateStore.getString(this, KEY)?.let(NexoWebhookEndpoint::parse)

    private fun refresh() {
        val configured = saved() != null
        summary.text = if (configured) "Conexión guardada · URL oculta"
            else "Sin conexión configurada"
        send.isEnabled = configured && !sending.get()
        clear.isEnabled = configured && !sending.get()
        findViewById<MaterialButton>(R.id.nexoWebhookConfigure).isEnabled = !sending.get()
    }

    private fun showStatus(message: String) {
        status.text = message
        status.visibility = View.VISIBLE
    }

    private fun configure() {
        if (!active.get() || !unlocked()) return
        val input = EditText(this).apply {
            hint = "URL HTTPS privada"
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            isSaveEnabled = false
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            if (android.os.Build.VERSION.SDK_INT >= 26) imeOptions =
                android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            filters = arrayOf(InputFilter.LengthFilter(512))
            setSingleLine(true)
        }
        val box = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            val padding = resources.getDimensionPixelSize(R.dimen.nexo_page_padding)
            setPadding(padding, padding / 2, padding, 0)
            addView(TextView(this@NexoWebhookActivity).apply {
                text = "Configura únicamente un webhook que administras. Usa un ID largo y aleatorio y una automatización de bajo riesgo. Guardar no enviará nada."
            })
            addView(input)
        }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Guardar conexión")
            .setView(box)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Guardar", null)
            .create()
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        dialog.setOnDismissListener { input.text.clear() }
        dialog.setOnShowListener {
            dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val endpoint = NexoWebhookEndpoint.parse(input.text.toString().trim())
                if (endpoint == null) {
                    input.error = "Usa HTTPS y la ruta /api/webhook/ seguida de un ID válido."
                    return@setOnClickListener
                }
                if (!active.get() || !unlocked() || sending.get()) return@setOnClickListener
                if (NexoPrivateStore.putString(this, KEY, endpoint.toASCIIString())) {
                    showStatus("Conexión guardada localmente. No se envió nada.")
                    refresh()
                    dialog.dismiss()
                } else {
                    input.error = "No se pudo guardar la conexión de forma segura."
                }
            }
        }
        dialog.show()
    }

    private fun confirmClear() {
        MaterialAlertDialogBuilder(this)
            .setTitle("¿Quitar la conexión?")
            .setMessage("Se eliminará la URL de NEXO. Esto no modifica Home Assistant.")
            .setNegativeButton("Conservar", null)
            .setPositiveButton("Quitar") { _, _ ->
                if (active.get() && unlocked() && !sending.get()) {
                    NexoPrivateStore.remove(this, KEY)
                    showStatus("Conexión eliminada de esta tablet.")
                    refresh()
                }
            }.show()
    }

    private fun confirmSend() {
        if (!active.get() || !unlocked() || saved() == null || sending.get()) return
        MaterialAlertDialogBuilder(this)
            .setTitle("¿Enviar evento a Home Assistant?")
            .setMessage("El servidor puede ejecutar la automatización asociada. Continúa solo si es de bajo riesgo y sabes qué hará. NEXO no puede deshacer sus efectos.")
            .setNegativeButton("No enviar", null)
            .setPositiveButton("Enviar una vez") { _, _ -> startSend() }
            .show()
    }

    private fun startSend() {
        if (!active.get() || !unlocked() || !sending.compareAndSet(false, true)) return
        val endpoint = saved()
        if (endpoint == null) {
            sending.set(false)
            refresh()
            return
        }
        showStatus("Enviando un evento…")
        refresh()
        Thread {
            val outcome = postOnce(endpoint)
            runOnUiThread {
                sending.set(false)
                if (!isDestroyed && !isFinishing) {
                    showStatus(outcome)
                    refresh()
                }
            }
        }.start()
    }

    private fun postOnce(endpoint: URI): String {
        val cancelled = "No enviado. Mantén NEXO abierto y la tablet desbloqueada."
        var connection: HttpsURLConnection? = null
        var attempted = false
        return try {
            if (!active.get() || !unlocked()) return cancelled
            val https = endpoint.toURL().openConnection() as HttpsURLConnection
            connection = https
            https.instanceFollowRedirects = false
            https.useCaches = false
            https.requestMethod = "POST"
            https.connectTimeout = 5_000
            https.readTimeout = 5_000
            https.setRequestProperty("Content-Type", "application/json")
            val body = byteArrayOf(123, 125)
            https.setFixedLengthStreamingMode(body.size)
            https.doOutput = true
            if (!active.get() || !unlocked()) return cancelled
            attempted = true
            https.outputStream.use { out -> out.write(body) }
            when (https.responseCode) {
                in 200..299 -> "El servidor aceptó el evento. NEXO no verifica la acción remota."
                in 300..399 -> "El servidor respondió con una redirección. NEXO no la siguió."
                else -> "El servidor no confirmó el evento. Verifica Home Assistant antes de reintentar."
            }
        } catch (_: javax.net.ssl.SSLException) {
            "No se pudo validar la conexión segura. Revisa el certificado del servidor."
        } catch (_: Exception) {
            if (attempted) "No se pudo confirmar la entrega. Verifica Home Assistant antes de reintentar."
            else "No se pudo iniciar la conexión."
        } finally {
            connection?.disconnect()
        }
    }

    private companion object {
        const val KEY = "user_home_assistant_webhook_v1"
    }
}
