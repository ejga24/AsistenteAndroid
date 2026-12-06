package com.eliel.asistente

import android.Manifest
import android.app.KeyguardManager
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.lifecycle.Lifecycle
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.text.DateFormat
import java.util.Date
import java.util.UUID
import kotlin.math.roundToInt

class NexoAutomationActivity : AppCompatActivity() {
    private lateinit var list: LinearLayout
    private lateinit var feedback: TextView
    private var pendingId: String? = null
    private var pendingMinutes: Int = 0

    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val id = pendingId
        val minutes = pendingMinutes
        pendingId = null
        pendingMinutes = 0
        if (granted && id != null) storeReminder(id, minutes)
        else showFeedback("Permiso no concedido. No se programó el recordatorio.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_nexo_automation)
        list = findViewById(R.id.nexoAutomationList)
        feedback = findViewById(R.id.nexoAutomationFeedback)
        pendingId = savedInstanceState?.getString("reminderId")
        pendingMinutes = savedInstanceState?.getInt("reminderMinutes") ?: 0
        ViewCompat.setAccessibilityHeading(findViewById(R.id.nexoAutomationTitle), true)
        findViewById<MaterialButton>(R.id.nexoAutomationAdd).setOnClickListener { openEditor(null) }
        findViewById<MaterialButton>(R.id.nexoAutomationWebhook).setOnClickListener {
            if (unlocked()) startActivity(Intent(this, NexoWebhookActivity::class.java))
        }
        refresh()
        if (savedInstanceState == null) reviewReminder(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        reviewReminder(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("reminderId", pendingId)
        outState.putInt("reminderMinutes", pendingMinutes)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun reviewReminder(intent: Intent) {
        val id = intent.getStringExtra(NexoRoutineReminders.EXTRA_ID) ?: return
        intent.removeExtra(NexoRoutineReminders.EXTRA_ID)
        val routine = NexoRoutineStore.all(this).firstOrNull { it.id == id } ?: return
        // Entering from the notification only previews; a separate tap is required to run.
        if (unlocked()) preview(routine)
    }

    private fun unlocked(): Boolean = !getSystemService(KeyguardManager::class.java).isDeviceLocked

    private fun refresh() {
        val routines = NexoRoutineStore.all(this)
        list.removeAllViews()
        findViewById<View>(R.id.nexoAutomationEmpty).visibility =
            if (routines.isEmpty()) View.VISIBLE else View.GONE
        findViewById<MaterialButton>(R.id.nexoAutomationAdd).isEnabled =
            routines.size < NexoRoutineRunner.MAX_ROUTINES
        routines.forEach { routine ->
            val card = layoutInflater.inflate(R.layout.item_nexo_routine, list, false)
            card.findViewById<TextView>(R.id.nexoRoutineName).apply {
                text = routine.name
                ViewCompat.setAccessibilityHeading(this, true)
            }
            card.findViewById<TextView>(R.id.nexoRoutineSummary).text = describe(routine.steps)
            val due = NexoRoutineReminders.pendingTime(this, routine.id)
            card.findViewById<TextView>(R.id.nexoRoutineDue).apply {
                visibility = if (due == null) View.GONE else View.VISIBLE
                if (due != null) text = "Aviso aproximado · " +
                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(due))
            }
            card.findViewById<MaterialButton>(R.id.nexoRoutineReview).setOnClickListener { preview(routine) }
            card.findViewById<MaterialButton>(R.id.nexoRoutineEdit).setOnClickListener { openEditor(routine) }
            card.findViewById<MaterialButton>(R.id.nexoRoutineSchedule).apply {
                text = if (due == null) "Programar aviso" else "Cambiar o cancelar aviso"
                setOnClickListener { reminderDialog(routine, due != null) }
            }
            list.addView(card)
        }
    }

    private fun describe(steps: List<NexoRoutineStep>): String =
        steps.mapIndexed { i, step -> "${i + 1}. ${step.label}" }.joinToString("\n")

    private fun preview(routine: NexoRoutine) {
        if (!unlocked()) {
            showFeedback("Desbloquea la tablet para revisar la rutina.")
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(routine.name)
            .setMessage(describe(routine.steps))
            .setNegativeButton("Volver", null)
            .setPositiveButton("Ejecutar ahora") { _, _ ->
                val saved = NexoRoutineStore.all(this).firstOrNull { it.id == routine.id }
                if (saved == null || saved != routine) {
                    showFeedback("La rutina cambió. Revísala de nuevo.")
                } else {
                    runRoutine(saved)
                }
            }
            .show()
    }

    private fun openEditor(existing: NexoRoutine?) {
        val box = dialogBody()
        val name = EditText(this).apply {
            hint = "Nombre de la rutina"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            filters = arrayOf(InputFilter.LengthFilter(NexoRoutineRunner.MAX_NAME))
            setSingleLine(true)
            setText(existing?.name.orEmpty())
        }
        box.addView(name)
        val steps = existing?.steps?.toMutableList() ?: mutableListOf()
        val summary = TextView(this)
        box.addView(summary)
        val options = NexoRoutineStep.values()
        val selector = Spinner(this).apply {
            contentDescription = "Acción para agregar"
            adapter = ArrayAdapter(this@NexoAutomationActivity,
                android.R.layout.simple_spinner_item, options.map { it.label }).also {
                it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            }
        }
        box.addView(selector)
        val add = MaterialButton(this).apply { text = "Agregar acción" }
        val undo = MaterialButton(this).apply { text = "Quitar última acción" }
        box.addView(add)
        box.addView(undo)
        fun redraw() {
            summary.text = if (steps.isEmpty()) "Todavía no agregaste acciones." else describe(steps)
            add.isEnabled = steps.size < NexoRoutineRunner.MAX_STEPS && steps.lastOrNull()?.terminal != true
            undo.isEnabled = steps.isNotEmpty()
        }
        add.setOnClickListener {
            options.getOrNull(selector.selectedItemPosition)?.let { steps.add(it) }
            redraw()
        }
        undo.setOnClickListener { if (steps.isNotEmpty()) steps.removeAt(steps.lastIndex); redraw() }
        redraw()
        val scroll = android.widget.ScrollView(this).apply { addView(box) }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(if (existing == null) "Nueva rutina" else "Editar rutina")
            .setView(scroll)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Guardar", null)
            .apply { if (existing != null) setNeutralButton("Borrar") { _, _ -> confirmDelete(existing) } }
            .create()
        dialog.setOnShowListener {
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val label = name.text.toString().trim()
                if (label.isBlank()) {
                    name.error = "Escribe un nombre."
                    return@setOnClickListener
                }
                if (!NexoRoutineRunner.valid(steps)) {
                    Toast.makeText(this, "Agrega al menos una acción.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                if (!unlocked()) {
                    showFeedback("Desbloquea la tablet para guardar.")
                    dialog.dismiss()
                    return@setOnClickListener
                }
                val updated = NexoRoutine(existing?.id ?: UUID.randomUUID().toString(), label, steps.toList())
                if (NexoRoutineStore.save(this, updated)) {
                    showFeedback("Rutina guardada en esta tablet.")
                    refresh()
                    dialog.dismiss()
                } else {
                    showFeedback("No se pudo guardar la rutina de forma segura.")
                    Toast.makeText(this, feedback.text, Toast.LENGTH_SHORT).show()
                }
            }
        }
        dialog.show()
    }

    private fun confirmDelete(routine: NexoRoutine) {
        MaterialAlertDialogBuilder(this)
            .setTitle("¿Borrar esta rutina?")
            .setMessage("También se cancelará su recordatorio, si tiene uno.")
            .setNegativeButton("Conservar", null)
            .setPositiveButton("Borrar") { _, _ ->
                if (unlocked() && NexoRoutineStore.delete(this, routine.id)) {
                    NexoRoutineReminders.cancel(this, routine.id)
                    showFeedback("Rutina borrada.")
                    refresh()
                } else showFeedback("No se pudo borrar la rutina.")
            }.show()
    }

    private fun reminderDialog(routine: NexoRoutine, hasReminder: Boolean) {
        val box = dialogBody()
        val input = EditText(this).apply {
            hint = "Minutos (1 a 1440)"
            inputType = InputType.TYPE_CLASS_NUMBER
            filters = arrayOf(InputFilter.LengthFilter(4))
            setSingleLine(true)
            setText("30")
        }
        box.addView(TextView(this).apply {
            text = "Recibirás un aviso aproximado. La rutina nunca se ejecuta sola. Si reinicias la tablet, tendrás que programar de nuevo."
        })
        box.addView(input)
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Recordatorio de rutina")
            .setView(box)
            .setNegativeButton("Volver", null)
            .setPositiveButton("Programar", null)
            .apply {
                if (hasReminder) setNeutralButton("Cancelar aviso") { _, _ ->
                    NexoRoutineReminders.cancel(this@NexoAutomationActivity, routine.id)
                    showFeedback("Recordatorio cancelado.")
                    refresh()
                }
            }.create()
        dialog.setOnShowListener {
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val minutes = input.text.toString().toIntOrNull()
                if (minutes == null || minutes !in 1..1440) {
                    input.error = "Indica entre 1 y 1440 minutos."
                    return@setOnClickListener
                }
                dialog.dismiss()
                if (Build.VERSION.SDK_INT >= 33 &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                    android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    pendingId = routine.id
                    pendingMinutes = minutes
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    storeReminder(routine.id, minutes)
                }
            }
        }
        dialog.show()
    }

    private fun storeReminder(id: String, minutes: Int) {
        val result = when {
            !unlocked() -> "Desbloquea la tablet para programar un recordatorio."
            !NexoRoutineReminders.canNotify(this) -> "Activa las notificaciones de NEXO en Ajustes para poder recibir avisos."
            NexoRoutineReminders.schedule(this, id, minutes) -> "Recordatorio aproximado programado."
            else -> "No se pudo programar el recordatorio en esta tablet."
        }
        showFeedback(result)
        refresh()
    }

    private fun dialogBody(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val page = resources.getDimensionPixelSize(R.dimen.nexo_page_padding)
        setPadding(page, page / 2, page, page / 2)
    }

    private fun appPackage(step: NexoRoutineStep): String? = when (step) {
        NexoRoutineStep.OPEN_WAZE -> "com.waze"
        NexoRoutineStep.OPEN_SPOTIFY -> "com.spotify.music"
        NexoRoutineStep.OPEN_YOUTUBE -> "com.google.android.youtube"
        else -> null
    }

    private fun checkStep(step: NexoRoutineStep): String? {
        if (!unlocked() || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
            !window.decorView.isShown
        ) return "Desbloquea la tablet y vuelve a NEXO."
        val packageName = appPackage(step)
        val decision = MiaAgentDecision(tool = step.tool, app = packageName.orEmpty())
        if (NexoSafetyPolicy.evaluate(decision).level != NexoRiskLevel.SAFE) {
            return "La acción no está permitida en una rutina."
        }
        val category = when (step) {
            NexoRoutineStep.OPEN_WAZE -> "navigation"
            NexoRoutineStep.OPEN_SPOTIFY, NexoRoutineStep.OPEN_YOUTUBE -> "media"
            else -> null
        }
        if (!NexoSkillPolicy.isToolEnabled(this, step.tool) ||
            (category != null && !NexoSkillPolicy.isEnabled(this, category))
        ) return "La capacidad de «${step.label}» está desactivada."
        if (packageName != null && packageManager.getLaunchIntentForPackage(packageName) == null) {
            return "No encontré la app para «${step.label}»."
        }
        if (step.argument != null && getSystemService(AudioManager::class.java).isVolumeFixed) {
            return "Esta tablet no permite ajustar el volumen multimedia."
        }
        return null
    }

    private fun runRoutine(routine: NexoRoutine) {
        var lastMessage: String? = null
        val result = NexoRoutineRunner.run(routine.steps, ::checkStep) { step ->
            runCatching {
                if (step.argument != null) {
                    val audio = getSystemService(AudioManager::class.java)
                    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    val target = (max * step.argument / 100f).roundToInt().coerceIn(0, max)
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                    if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) == target) null
                    else "El dispositivo impidió aplicar el volumen."
                } else {
                    val launch = appPackage(step)?.let(packageManager::getLaunchIntentForPackage)
                    if (launch == null) "No encontré la app para «${step.label}»."
                    else {
                        startActivity(launch)
                        lastMessage = "Apertura solicitada · ${step.label.removePrefix("Abrir ")}"
                        null
                    }
                }
            }.getOrElse { "No se pudo completar «${step.label}»." }
        }
        val log = if (result.error == null) "${result.completed} pasos aceptados" else
            "Detenida después de ${result.completed} pasos"
        NexoActionLog.add(this, "Rutina local", log, result.error == null)
        val message = result.error?.let { "$log. $it" } ?: lastMessage ?: "$log."
        showFeedback(message)
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun showFeedback(message: String) {
        feedback.text = message
        feedback.visibility = View.VISIBLE
    }
}
