# NEXO — Documento Maestro

> **Fuente principal de verdad del proyecto.**
> Antes de continuar desarrollo, cambios de arquitectura, diseño, seguridad o releases, consultar este documento primero.
> Los documentos especializados (`NEXO_ARCHITECTURE.md`, `NEXO_DESIGN_SYSTEM.md`) amplían esta información, pero este archivo conserva el estado vigente, decisiones, reglas, pendientes y criterio de release.

**Última actualización:** 07-10-2026 · Panamá
**Repositorio:** `ejga24/AsistenteAndroid`  
**Rama de desarrollo:** `nexo-agent-v3`  
**Versión en desarrollo:** `3.0-rc12` · expresiones ampliadas, personaje persistente durante la acción y conversación continua mejorada; QA físico pendiente  
**Dispositivo objetivo principal:** HONOR Pad X9a · MagicOS 10 · Android 16 · Snapdragon 685

---

## 1. Visión del producto

NEXO es un **Agent OS para Android**, no un launcher ni un asistente de comandos fijos.

La HONOR Pad debe comportarse como un dispositivo dedicado capaz de:
- escuchar y conversar;
- entender intención;
- crear planes de varias acciones;
- ejecutar herramientas y apps autorizadas;
- mostrar qué está haciendo;
- pedir confirmación para acciones sensibles;
- operar en modos especializados;
- incorporar visión/cámara;
- integrarse con automatizaciones y dispositivos externos;
- mantener un estándar visual y de seguridad de producto tipo producción.

El objetivo es que NEXO se sienta como un producto construido por un equipo serio de software, no como una demo.

---

## 2. Reglas permanentes de desarrollo

1. **Consultar este documento antes de modificar el proyecto.**
2. No destruir funciones ya estables para introducir una mejora nueva.
3. Nuevas funciones deben integrarse a los núcleos existentes; evitar lógica duplicada o aislada.
4. Ninguna pantalla nueva puede crear su propio lenguaje visual.
5. Usar siempre el Design System de NEXO: colores, estilos, espaciados, radios, tipografía y componentes compartidos.
6. Seguridad y consentimiento se resuelven de forma centralizada, no con reglas dispersas.
7. Las credenciales no se incluyen en GitHub ni en el APK fuente.
8. Los permisos se solicitan solo cuando la capacidad los necesita.
9. Toda acción del agente debe producir feedback visible.
10. Los procesos multiacción deben poder detenerse cuando técnicamente sea posible.
11. Las acciones sensibles deben usar confirmación explícita.
12. No entregar APK por cambios internos; solo cuando exista un hito suficientemente completo.
13. Antes de una release candidate: compilación limpia, checklist de QA y coherencia funcional/visual.
14. Mantener este documento actualizado después de decisiones o cambios relevantes.
15. **Autonomía continua:** una vez definido el objetivo y las reglas, avanzar de forma autónoma por los gates técnicos (código → CI → release firmado → verificación → artefacto) sin esperar una nueva orden del usuario entre pasos. Detenerse únicamente ante una decisión real del usuario, una acción física que solo él pueda realizar, un secreto/permiso no disponible o un bloqueo técnico que impida continuar.

---

## 3. Arquitectura vigente

### Voice Core
Responsable de wake word, escucha, STT, TTS y estados de voz.

Estado:
- Wake word lógico: **NEXO**.
- Foreground exige wake word antes de ejecutar órdenes; conversación ambiental sin “NEXO” se ignora.
- Ventana corta de comando después de decir únicamente “NEXO”.
- Fallback actual: reconocimiento de voz Android.
- Contrato `NexoWakeEngine` creado para sustituir el fallback sin reescribir el agente.
- Próximo objetivo: hotword local dedicado.

### Agent Brain
Responsable de interpretar solicitudes y decidir acciones.

Estado:
- Planificador IA integrado con **Gemini**; integración endurecida con diagnóstico de API, esquema compatible y modelos actuales.
- Los comandos directos/skills locales no dependen de Gemini; la IA se usa para planificación avanzada/fallback.
- Fallback a IA cuando una orden no coincide con comandos directos.
- Planes de hasta **6 acciones**.
- Respuesta final resumida del plan.

### Skill Engine
Responsable de capacidades ejecutables.

Estado:
- `NexoSkillRegistry` creado.
- Resolución de aplicaciones por aliases y nombre instalado.
- Skills base: apps, Waze, Spotify, YouTube, ChatGPT, control de pantalla, volumen, brillo y modo carro.

### Android Control
Estado:
- Intents nativos.
- AccessibilityService para acciones autorizadas sobre interfaces.
- AccessibilityService usa cola persistente de acciones para evitar sobrescritura en planes multiacción.
- Control global de home/back.
- Integración ChatGPT existente.

### Security / Consent
Estado:
- `NexoSafetyPolicy` central.
- Niveles: **SAFE / CONFIRM / BLOCK**.
- Confirmación previa para acciones de pantalla potencialmente sensibles.
- Security & Privacy Center.
- Registro local de acciones.
- Acciones de alto riesgo preparadas para bloqueo.

### Onboarding
Estado:
- `NexoOnboardingState` controla la presentación inicial.
- Si faltan capacidades esenciales en primer arranque, NEXO abre Setup Center una sola vez.
- Setup Center permanece disponible manualmente después.

### Runtime Health / Recovery
Estado:
- `NexoSystemHealth` centraliza READY / DEGRADED / BLOCKED.
- `NexoRuntimeState` conserva incidentes transitorios recientes.
- `NexoRecoveryPolicy` convierte errores técnicos en recuperación y mensajes claros.
- Dashboard, Setup Center y System Health consumen la misma fuente de estado.

### Visual / UX
Estado:
- Tema oscuro premium.
- Design System compartido.
- Orb semántico.
- Dashboard.
- Now Running.
- Activity.
- Intelligence.
- System Health.
- Security & Privacy.
- Diseño orientado a tablet.

### Device / Modes
Estado:
- `NexoModeManager` centraliza el modo activo.
- Modos definidos: Normal, Carro, Casa, Trabajo y Kiosco.
- Producción habilitada actualmente: Normal y Carro.
- Modo carro persiste el perfil activo.
- Dashboard muestra el modo vigente.
- Volumen y brillo desde planes.
- Información de batería/sistema en diagnóstico.

### Vision
Estado:
- CameraX integrado.
- Cámara activada solo bajo demanda y permiso.
- Captura local temporal.
- Motor de análisis desacoplado mediante `NexoVisionEngine`.
- Resultado visual integrado al Design System.
- Vision elimina la captura temporal después de analizar o fallar.
- La captura solicitada se envía al motor de análisis configurado cuando corresponde.

### Automation Hub
Estado:
- **Pendiente.**
- Futuro: rutinas, webhooks, Home Assistant y conectores autorizados.

### Kiosk Mode
Estado:
- **Pendiente.**

---

## 4. Experiencia visual obligatoria

Documento especializado: `NEXO_DESIGN_SYSTEM.md`.

Reglas principales:
- fondo `nexo_bg`;
- superficies `nexo_surface` / `nexo_surface_alt`;
- acento reservado para foco/ejecución;
- estados semánticos success/warning/error;
- estilos compartidos en `styles.xml`;
- espaciados y radios compartidos;
- tarjetas limpias, sin bordes decorativos innecesarios;
- misma jerarquía en todas las pantallas;
- soporte vertical y horizontal;
- estados de loading, éxito, error, permiso y configuración cuando apliquen.

**No se acepta una función como terminada si funciona pero rompe el diseño.**

---

## 5. Estado funcional actual

### Completado
- [x] Rama separada de NEXO.
- [x] Identidad NEXO.
- [x] Dashboard premium inicial.
- [x] Orb con estados: idle / listening / processing / success / error.
- [x] Escucha en foreground/background con fallback Android.
- [x] TTS.
- [x] Planificador IA.
- [x] Multiacción hasta 6 pasos.
- [x] Now Running con progreso.
- [x] Cancelación de plan.
- [x] Skill Registry.
- [x] Skills Center para activar/desactivar capacidades.
- [x] Abrir apps.
- [x] Waze.
- [x] Spotify.
- [x] YouTube.
- [x] WhatsApp/contactos.
- [x] ChatGPT.
- [x] Volumen.
- [x] Brillo.
- [x] Modo carro inicial.
- [x] Modes Center con estado actual y perfiles futuros claramente desactivados.
- [x] Activity log cifrado en reposo, con minimización/redacción de contenido sensible.
- [x] System Health.
- [x] Security & Privacy Center.
- [x] Política SAFE / CONFIRM / BLOCK.
- [x] Premium authorization surface para acciones sensibles.
- [x] Planes se detienen ante paso desconocido/fallido en vez de continuar en estado incierto.
- [x] Validador de planes IA antes de ejecución: máximo 6 pasos, parámetros obligatorios y acciones terminales.
- [x] Vision y automatización sensible requieren dispositivo desbloqueado.
- [x] Main UI permanece detrás del bloqueo normal de Android.
- [x] Design System Contract.
- [x] Layout landscape dedicado para dashboard de tablet.
- [x] GitHub Actions compilando la rama NEXO.

### En desarrollo / siguiente cola
- [ ] Hotword local dedicado **NEXO**.
- [x] Confirmaciones sensibles categorizadas por dinero, destrucción, comunicación, cuenta, instalación y reservas; ampliación futura según nuevas skills.
- [x] Vision/cámara — CameraX, captura local temporal, análisis IA, UI de resultados, limpieza segura y pantalla protegida contra capturas.
- [x] Skills configurables desde UI con enforcement en planes y comandos directos principales.
- [ ] Modes: centro premium creado; Normal/Carro funcionales; Casa/Trabajo/Kiosco pendientes de comportamiento final.
- [ ] Automation Hub.
- [ ] Integraciones externas / webhooks / Home Assistant.
- [ ] Persistencia de contexto de agente.
- [x] Hardening inicial de credenciales con Android Keystore y migración automática desde almacenamiento legado.
- [x] Recuperación centralizada ante errores con estado degradado temporal.
- [ ] QA responsive vertical/horizontal — layout landscape dedicado ya implementado; validación en dispositivo pendiente.
- [ ] Accesibilidad visual y font scaling.
- [x] Setup Center inicial + presentación guiada en primer arranque.
- [x] Checklist formal de Release Candidate creado.
- [x] Foreground wake-word gating para evitar comandos por conversación ambiental.
- [x] Cola de Accessibility para preservar acciones multi-step.

---

## 6. Wake word — decisión técnica vigente

La arquitectura ya permite sustituir el reconocedor actual mediante `NexoWakeEngine`.

Dirección preferida de evaluación: **motor de keyword spotting on-device**, sin enviar audio continuo a Internet.

Criterios obligatorios:
- Android ARM64.
- Funcionamiento local/offline.
- Consumo razonable para escucha continua.
- Wake phrase personalizada: **NEXO**.
- Integración Kotlin/Android.
- Licencia del runtime y del modelo compatible con el uso previsto.
- Fallback automático al motor Android si el motor local no está disponible.
- Pausa durante llamadas/uso incompatible del micrófono.
- Recuperación automática tras reinicio cuando Android lo permita.

No incorporar un modelo a producción hasta confirmar expresamente su licencia de redistribución.

---

## 7. Seguridad y confianza

NEXO debe diferenciar entre:
- **SAFE:** acción directa reversible o de bajo impacto.
- **CONFIRM:** puede enviar, confirmar, borrar, comprar, transferir, cambiar información o producir un efecto relevante.
- **BLOCK:** acción que no debe automatizarse en ese contexto o que pueda afectar críticamente el dispositivo.

La UI de confirmación debe indicar:
- qué acción se va a ejecutar;
- por qué requiere confirmación;
- Autorizar / Cancelar;
- registro posterior en Activity.

Futuro: confirmación por voz con ventana temporal y protección contra confirmación accidental.

---

## 8. Política de credenciales

Actual:
- API key cifrada con AES/GCM y clave protegida por Android Keystore.
- Credencial Gemini cifrada con Android Keystore; la migración conserva la credencial ya almacenada en el dispositivo.
- Planner RC2 usa Gemini con salida JSON estructurada y límites de salida. Vision mantiene su motor desacoplado y su migración a Gemini se valida por separado.
- Migración automática de la credencial legacy si existe.
- La UI no vuelve a mostrar la clave almacenada.
- La credencial puede desconectarse explícitamente.
- Nunca versionada en GitHub.

Estado de release:
- Android Keystore ya protege credenciales y almacenamiento privado cifrado;
- la UI no muestra claves completas;
- la credencial puede borrarse/desconectarse;
- se registra estado, nunca el secreto;
- secretos y patrones de credenciales se excluyen o redactan de logs/diagnósticos.

---

## 9. Política de builds y APK

No entregar APK por cada commit.

### Gate para primer APK que se instalará en la HONOR
- [x] Wake path RC1 definido con fallback Android + gating exacto; validación física pendiente.
- [x] Multiacción.
- [x] Skills base.
- [x] Control de apps.
- [x] Modo carro base.
- [x] Activity.
- [x] System Health.
- [x] Security Center.
- [x] Diseño coherente en pantallas principales.
- [x] Setup Center inicial implementado; onboarding guiado final pendiente de QA.
- [ ] Pruebas de orientación — layout portrait/landscape implementado; validación física pendiente.
- [ ] Pruebas de permisos.
- [ ] Pruebas de background/foreground en MagicOS.
- [ ] Prueba de instalación limpia.
- [ ] Prueba de actualización desde versión anterior.
- [x] Checklist QA documentado; ejecución/aprobación pendiente sobre dispositivo.

La primera versión entregada al usuario será una **Release Candidate**, no una alpha para probar “por probar”.

---

## 10. Documentos relacionados

- `NEXO_MASTER.md` — fuente principal de verdad.
- `NEXO_ARCHITECTURE.md` — detalle de arquitectura y evolución.
- `NEXO_DESIGN_SYSTEM.md` — contrato visual obligatorio.
- `PROJECT_GOVERNANCE_STANDARD.md` — estándar reutilizable para otros repositorios y sistemas web.
- `NEXO_QA_CHECKLIST.md` — gate formal para Release Candidate.
- `NEXO_RELEASE_PLAN.md` — estimado, ruta crítica y criterio de entrega del primer APK.
- `NEXO_INSTALLATION_GUIDE.md` — instalación y QA físico en HONOR Pad.
- `NEXO_SIGNING_SETUP.md` — configuración segura de la identidad estable de firma Android.
- `NEXO_RC1_REPOSITORY_REVIEW.md` — revisión estática, seguridad, CI y release del candidato.
- `NEXO_KNOWN_LIMITATIONS.md` — limitaciones aceptadas y bloqueos no aceptables del RC1.
- `NEXO_MIGRATION_NOTES.md` — comportamiento de migración de datos locales y ruta de actualización.
- Código fuente y GitHub Actions — implementación vigente.

---

## 11. Próxima secuencia de trabajo

**Avance verificable hacia el RC de repositorio: 95%.**

Estado actualizado: la identidad estable de firma ya fue configurada y validada; el RC1 firmado se generó correctamente. RC3 incorpora robustez Gemini, overlay de estado de voz, mejora de detección y protección de reproducción multimedia; artefacto firmado generado, QA físico pendiente.

1. Mantener CI verde en el SHA candidato.
2. Configurar la identidad estable de firma mediante GitHub Secrets.
3. Ejecutar el workflow de RC firmado desde `nexo-agent-v3`.
4. Verificar firma, identidad/versionado, SHA-256 y manifiesto de procedencia.
5. Entregar únicamente ese RC para validación física en HONOR.
6. Ejecutar QA MagicOS: permisos, foreground/background, wake real, orientación/font scaling, instalación/actualización y batería/térmica.

El hotword local dedicado queda fuera de la ruta crítica de RC1: Android Speech + gating exacto es el fallback explícito y seguro del candidato.

---

## 12. Regla para futuros chats/sesiones

Si se retoma NEXO en otra conversación:

**Primero consultar `NEXO_MASTER.md`.**  
Después consultar los documentos especializados solo cuando el cambio afecte arquitectura o diseño.

No reconstruir el estado desde recuerdos sueltos si este documento está disponible.


---

## 13. Estado de primera Release Candidate

**RC de repositorio: 95%.**

No se mantiene un estimado horario rodante. El porcentaje solo cambia cuando se cierra un gate verificable.

Pendiente para producir el APK RC firmado:
- identidad/secretos de firma estable;
- ejecutar workflow de release firmado;
- verificar firma, checksum SHA-256 y manifiesto de procedencia del artefacto.

Después del artefacto, la validación física de MagicOS/HONOR es un gate separado y necesariamente requiere el dispositivo.

### Gate actual de release

La identidad estable de firma Android **ya está configurada y validada** mediante el workflow firmado. El RC1 firmado cerró ese gate.

Gate vigente para RC3:
- CI verde del Planner Gemini;
- versionCode 19 / versionName 3.0-rc3;
- generar y verificar APK firmado con la misma identidad;
- instalar como actualización sobre RC1 para conservar datos/credencial;
- ejecutar checklist físico HONOR/MagicOS y registrar PASÓ / FALLÓ / AJUSTAR.

No desinstalar RC1 antes de instalar RC2, salvo que una prueba específica de instalación limpia lo requiera posteriormente.


## 14. RC3 — 06-10-2026
- Gemini: modelo por defecto gemini-2.5-flash-lite, normalización de nombre, fallback a gemini-2.5-flash y errores HTTP con detalle seguro.
- Voice UX: overlay cuadrado/compacto mediante AccessibilityService para estados escuchando/procesando/ejecutando/listo.
- Comandos de voz autorizados intentan mantener visible la app que el usuario estaba usando en lugar de dejar NEXO al frente.
- Wake fallback: ajustes de endpointer, más resultados y feedback temprano con resultados parciales.
- Media coexistence: el fallback SpeechRecognizer no inicia captura continua mientras Android reporta reproducción musical activa, evitando interferencia observada con Spotify. Esto limita temporalmente el wake por voz durante reproducción hasta sustituir el fallback por hotword local dedicado.
- Release: versionCode 19, versionName 3.0-rc3. Workflow firmado #12 (run 37461966363) completado correctamente; firma, identidad, checksum y artefacto validados.


## RC6 — 06-10-2026 · voz/media
- Corregido bloqueo de escucha en segundo plano cuando había música activa: el wake recognizer ya no se suspende por `isMusicActive`.
- Al detectar “NEXO” con música activa, baja temporalmente el volumen multimedia para escuchar la orden y luego lo restaura.
- Overlay de voz ahora refleja estado real: Atento → Te escucho → Procesando → Ejecutando/Listo, con respuesta visual dinámica.
- Al volver el recognizer de segundo plano a estado listo, el overlay deja de quedarse en “Procesando”.
- Spotify: se limpia “música/canciones de <artista>”, se intenta reproducción nativa y, si Spotify solo abre búsqueda, Accessibility continúa hacia el artista y botón Reproducir/Play.
- Release: versionCode 22 / versionName 3.0-rc6.
- QA físico requerido: wake con Spotify reproduciendo, restauración de volumen, comandos en segundo plano, overlay y autoplay de Spotify.


## 15. RC11 y política CI — 07-10-2026
- Release vigente: versionCode 27 / versionName 3.0-rc11.
- Overlay: NEXO usa un renderer gráfico nativo para rostro/ojos/boca y animación, sustituyendo la cara basada en caracteres.
- Wake: al detectar NEXO se solicita encender la pantalla sin omitir el bloqueo; NEXO responde “Dime” y luego abre la ventana de escucha del comando sin exigir repetir el wake word.
- CI: `.github/workflows/release-apk.yml` es la señal válida de Release Candidate para `nexo-agent-v3`.
- El workflow general/legacy `.github/workflows/build-apk.yml` ya no se ejecuta automáticamente en pushes a `nexo-agent-v3`; conserva ejecución en `main` y manual mediante `workflow_dispatch`.
- Motivo: ese workflow conserva validaciones/versiones históricas y podía producir falsos fallos sobre NEXO 3.
- QA físico HONOR/MagicOS continúa pendiente; avance verificable se mantiene en 95%.


## 16. RC12 — conversación y expresividad
- NEXO amplía el rostro gráfico con estados neutral/escucha, pensamiento, ejecución, habla, éxito/felicidad, sorpresa y guiño.
- El personaje permanece visible durante el ciclo activo y no desaparece antes de terminar la acción.
- Tras responder, NEXO vuelve a escucha activa con menor pausa para permitir turnos consecutivos sin repetir el wake word durante la interacción.
- Se conserva el Voice Core actual como fallback.
- Evaluación Live API: Gemini Live soporta audio bidireccional por WebSocket y el nivel gratuito actual incluye modelos Live; una integración cliente directa requiere tokens efímeros para no exponer la credencial. Por seguridad, no se incrusta una clave Gemini permanente en el APK para Live.
- Próximo gate Live: endpoint seguro para emitir tokens efímeros + cliente de audio PCM streaming; hasta entonces RC12 mejora el flujo conversacional sin degradar el sistema estable.
- Release: versionCode 28 / versionName 3.0-rc12.
- QA físico HONOR/MagicOS pendiente; avance verificable permanece en 95%.


### RC12 hotfix de voz/media — 07-10-2026
- TTS wake: “Dime” deja de depender de un retardo fijo; la escucha de la orden arranca desde `UtteranceProgressListener.onDone()`.
- Foreground y background convergen en el flujo: wake → “Dime” → fin real de TTS → escucha de orden.
- Overlay: NEXO permanece visible mientras habla y solo cierra el ciclo visual después del fin real del TTS; el monitoreo de wake vuelve a ser visualmente silencioso.
- Spotify/audio focus RC12: se confirmó por comportamiento físico que el fallback Android `SpeechRecognizer` reabierto continuamente puede interrumpir la reproducción en ciclos. Mientras haya música activa y NEXO no esté dentro de una ventana de comando, el fallback no reabre el recognizer y reintenta de forma espaciada.
- Trade-off temporal: con Spotify/media activa, el wake por voz puede no estar disponible usando el fallback Android. La solución definitiva para wake continuo coexistiendo con música sigue siendo el hotword local dedicado.
- QA físico requerido: Spotify sin cortes cíclicos; “Oye NEXO” → solo “Dime” → orden capturada; rostro visible hasta terminar respuesta y oculto después.


## 17. Entrega de APK y diseño visual aprobado — 09-10-2026

### Regla obligatoria de entrega APK
- Antes de cada entrega, consultar ESTE documento maestro.
- Compilar el APK firmado en GitHub Actions, descargar el artefacto y EXTRAER el archivo .apk del ZIP.
- Entregar al usuario el archivo **APK directo adjunto/enlace sandbox en esta conversación**, con nombre corto `NEXO-RCXX.apk`, **nunca** un ZIP ni una página de artefactos GitHub como opción principal.
- Antes de ofrecer el enlace, confirmar en el entorno actual que `/mnt/data/NEXO-RCXX.apk` existe, no está vacío y corresponde a la versión compilada; comprobar tamaño e integridad cuando sea posible.
- El usuario confirmó que esta modalidad de APK directo le funcionó tras errores «Library not found» y «Comenzando descarga». No cambiarla por iniciativa propia. Si falla, investigar la entrega, sin afirmar que la descarga funciona solo porque el archivo existe.
- Instalar sobre la versión existente, sin desinstalar, para conservar configuración y firma.

### Identidad visual: tamaño y animaciones
- **Tamaño original aprobado de la carita: 132dp × 132dp**, definido en `app/src/main/res/values/dimens.xml` como `nexo_orb_size=132dp`. Mantener esta medida en panel principal y overlay flotante; **no confundir dp con píxeles**.
- El rostro debe conservar su cuadrado coloreado y borde azul, pero **sin fondo negro opaco externo** alrededor del personaje.
- Fuera del cuadrado deben verse **cinco barras por cada lado**, colocadas horizontalmente hacia afuera: la más cercana al cuadro es la más alta y las siguientes disminuyen progresivamente; animación de audio en estados escuchando/hablando/procesando/activado.
- Movimiento flotante multidireccional, expresivo, sin recorrido exclusivamente diagonal; reducir tirones y consumo de CPU cuando sea posible.
- NEXO no debe desaparecer durante escucha, habla ni ejecución; no ocultarlo por temporizador arbitrario antes de terminar la acción.
- El usuario confirmó que RC15 se mueve más naturalmente y las barras aparecen fuera, pero reportó que parecían una sola línea y que el rostro parecía más pequeño. Correcciones de barras escalonadas y unidades dp aplicadas en código después de RC15; requieren nuevo APK y prueba física.

### Bluetooth del carro — requisito pendiente
- Activación exclusivamente al conectar el dispositivo Bluetooth seleccionado del **carro**, no cualquier dispositivo.
- Configurar/recordar dispositivo específico, saludar una sola vez por conexión: «Bienvenido, Eliel, ¿cómo estás? ¿En qué te puedo ayudar el día de hoy? ¿Quieres que te abra Waze o Uber?».
- Respetar restricciones Android 16 para apertura desde segundo plano; no declarar completado hasta implementación y prueba física.

## 18. RC16 — sensibilidad de activación y video a pantalla completa (09-10-2026)
- Reporte físico: hay que alzar demasiado la voz para activar «NEXO»; algunas veces no responde a «Oye NEXO».
- Android SpeechRecognizer no ofrece control fiable de ganancia/sensibilidad física del micrófono. Se ajustaron umbrales temporales de captura (mínimo 450 ms; silencio completo 900 ms; posiblemente completo 650 ms) y se admite activación temprana **solo** para frase de wake completa detectada en resultados parciales; jamás ejecutar órdenes parciales.
- **Limitación crítica vigente:** `AssistantWakeService.startListening()` suspende la escucha del wake cuando `AudioManager.isMusicActive` para evitar cortes repetitivos en Spotify. Por tanto, con música/video activos puede NO activarse por voz. No prometer wake permanente hasta integrar un motor hotword dedicado que coexista con audio.
- NEXO debe ocultar su overlay cuando un video esté realmente a pantalla completa y reaparecer al salir de ese modo. RC16 incorpora una heurística basada en apps de video y ausencia de barras de sistema; requiere prueba física y podría necesitar ajustes según MagicOS/app.
- Mantener rostro original de 132dp y cinco barras escalonadas por lado.
- RC16: versionCode 32 / versionName 3.0-rc16. Solo considerar entregable si GitHub Actions firmado, validación de identidad y artefacto APK son exitosos.
- Entrega obligatoria: APK directo `NEXO-RC16.apk` en el chat, extraído del ZIP, ruta verificada en el entorno actual.

### Corrección crítica de entrega — error «Library not found» (09-10-2026)
- **NO afirmar que el APK es descargable** solo por comprobar que existe en `/mnt/data` o que GitHub Actions terminó correctamente. Eso verifica la compilación, NO el acceso del usuario al enlace.
- El usuario informó repetidamente que enlaces `sandbox:/mnt/data/NEXO-RC16.apk` dan «Library not found» o se quedan en «Comenzando descarga», aunque antes algunos enlaces directos funcionaron. **No repetir el mismo enlace ni sustituirlo por un botón que apunte al mismo destino**.
- En cada entrega: (1) compilar firmado; (2) extraer APK; (3) verificar archivo, tamaño, hash y firma; (4) adjuntar archivo directo en chat; (5) **solicitar confirmación real del usuario** de que descargó e instaló. Si falla, usar un canal alternativo accesible (por ejemplo asset APK de GitHub Release, si existe un método de publicación habilitado), sin prometerlo hasta publicarlo.
- No confundir archivo existente, enlace renderizado y descarga efectivamente completada. La entrega RC16 está **pendiente de confirmación de descarga**, aunque la compilación terminó correctamente.


### Método de entrega alternativo funcional — GitHub Release RC16
- Se habilitó publicación automática del APK firmado en GitHub Releases, desde `.github/workflows/release-apk.yml` con `contents: write` y `gh release create`.
- RC16: workflow exitoso `37969260963`, Release publicado `nexo-rc16`, asset verificado por GitHub API `NEXO-RC16.apk` de 5,762,726 bytes.
- **Enlace HTTPS directo (sin ZIP ni biblioteca ChatGPT):** https://github.com/ejga24/AsistenteAndroid/releases/download/nexo-rc16/NEXO-RC16.apk
- Esta modalidad evita los errores de `sandbox:/mnt/data` («Library not found»). Aún se requiere confirmación del usuario de descarga e instalación física.
- Para próximas versiones: adaptar versión, tag y nombre del APK en el workflow; comprobar `status=success` y que el asset esté realmente publicado antes de enviar el enlace. No afirmar descarga completada hasta confirmación del usuario.


## 19. Referencia visual definitiva y defecto reportado RC16 — 11-10-2026
- El usuario aportó captura del prototipo «NEXO — DISEÑO VISUAL DEL ASISTENTE» y exige **reproducir ese diseño**, no la carita esquemática actual.
- El prototipo define seis etapas: (1) espera, oculto; (2) «Oye NEXO», aparece y saluda «¡Dime!»; (3) escucha, ojos abiertos y barras animadas; (4) procesa, mirada pensativa; (5) ejecuta, guiño y confirmación; (6) finaliza, sonrisa y se minimiza/desaparece.
- Estilo: rostro negro azulado con borde azul neón luminoso, ojos grandes brillantes con pupilas y reflejos, cejas, boca expresiva, profundidad/sombras, barras de audio fuera de la caja; emociones neutral, feliz, escuchando, pensando, sorprendido, guiño.
- Captura física RC16: la cara SÍ aparece dentro del dashboard, pero NO flota en otras aplicaciones. Dashboard muestra «Control de aplicaciones pendiente»; el overlay depende de `MiaAccessibilityService` activo. No dar por resuelto el overlay hasta comprobar el permiso y la aparición tras wake.
- Código actual `NexoFaceView.kt` usa Canvas con geometría sencilla; necesita rediseño fiel del personaje, manteniendo compatibilidad con los estados y sin afectar voz ni comandos. `MiaAccessibilityService.kt` controla overlay `TYPE_ACCESSIBILITY_OVERLAY` y movimiento.
- RC17 pendiente: implementación visual fiel + pruebas de overlay y estados en HONOR Pad X9a/MagicOS 10. No afirmar que la apariencia ya fue implementada sin compilar y verificar.


### RC17 — implementación de rostro expresivo (11-10-2026)
- Reescrito `NexoFaceView.kt`: degradado negro azulado, marco azul neón con halos, ojos grandes con iris/pupilas/reflejos, cejas, expresiones para `idle/ready/listening/activated/processing/executing/speaking/success/surprised/wink`, animación de parpadeo y cinco barras por lado.
- Escala gráfica dentro del componente de 132dp aprobado, compatible con dashboard y overlay accesible.
- `app/build.gradle.kts`: versionCode 33 / versionName 3.0-rc17.
- `.github/workflows/release-apk.yml`: validación RC17 y publicación de APK firmado directo en Release `nexo-rc17` (sujeto a éxito CI).
- **QA física pendiente**: semejanza con prototipo, aparición de overlay durante wake con servicio de accesibilidad activo, estados y funcionamiento de voz. No afirmar flotación resuelta sin prueba; en captura RC16 el servicio de control de apps estaba pendiente.


### RC17 — recurso gráfico real integrado (11-10-2026)
- Se extrajeron cinco expresiones del diseño generado y aprobado en la conversación y se empaquetaron como sprite WebP incrustado en `NexoGraphicSprite.kt` (cinco cuadros de 48x48px).
- `NexoFaceView.kt` dibuja los cuadros gráficos para estados `activated/listening/processing/executing/success` tanto en dashboard como overlay, con fallback vectorial si el sprite falla. Se conserva animación de barras.
- **Limitación de fidelidad**: imágenes recortadas de un collage, con baja resolución; pueden presentar artefactos y no equivalen a assets originales de alta resolución con fondo transparente. Requiere inspección física y posterior mejora.
- Build firmado final pendiente en GitHub Actions; no distribuir release previo de RC17 como si incluyera estos cambios. Verificar SHA de build y asset publicado antes de entrega.


## 16. Revisión de alcance después de RC18 — 11-10-2026 · Panamá

- RC18: versionCode 34 / versionName 3.0-rc18. GitHub Actions completó compilación firmada correctamente; APK publicado en release nexo-rc18.
- Usuario confirma instalación y mejora sustancial de fidelidad visual del personaje flotante.
- Renderer animado nativo: transición de entrada, respiración, ojos/pupilas, parpadeo, barras de escucha, partículas al procesar. `setAudioLevel` existe, pero falta conexión a amplitud real de micrófono.
- Dimensiones: HONOR tablet 120dp, teléfonos 112dp.
- **Prioridad funcional renovada**: volver a la visión original de NEXO Agent OS inspirado en Muse. El éxito visual de RC18 no equivale a validación funcional integral.
- **P0**: wake word local/offline fiable, background y pantalla bloqueada dentro de restricciones Android/MagicOS; evitar interferencia con Spotify y audio Bluetooth; escuchar → comprender → ejecutar → responder → volver a espera.
- **P1**: QA real de skills Waze/Spotify/YouTube/WhatsApp, órdenes encadenadas y modo carro; conexión amplitud de audio a animación; mejorar naturalidad de conversación.
- **P2**: memoria de contexto con privacidad, modos Casa/Trabajo/Kiosco, Automation Hub, integraciones externas, visión avanzada.
- No marcar capacidades como plenamente terminadas por existencia de código sin QA físico. Mantener seguridad SAFE/CONFIRM/BLOCK y nunca automatizar envío de mensajes o acciones sensibles sin confirmación.
- Actualizar la documentación y checklist de QA que aún mencionan RC1/RC12 antes de usarlos para aprobar un nuevo release.

## RC20 — Recuperación del proyecto (06-12-2026 · Panamá)

- Base de comparación: RC19 publicada y probada por Eliel, quien reportó reconocimiento a veces lento.
  La animación y la identidad visual aprobadas se conservan.
- Candidato **3.0-rc20 / versionCode 36**, desarrollado fuera de la rama estable.
- [QA de RC20 para la HONOR Pad X9a](NEXO_QA_RC20.md) reemplaza, para este candidato, los datos
  de versión y el estado de mercado del checklist de RC1. Las secciones de RC1 a RC19 arriba son historia.
- No confundir mejora del motor de voz Android con un detector dedicado de la palabra de activación:
  KWS personalizado requiere modelo español redistribuible y las pruebas de [NEXO_WAKE_DECISION.md](NEXO_WAKE_DECISION.md).
- Kiosco de presentación no equivale a bloquear una tablet administrada. Integraciones remotas deben
  ser opt-in y autorizadas, nunca se habilitan por abrir el centro de rutinas.
- Validar en la HONOR real antes de marcar como cerrado el rendimiento, audio/Spotify, reconexión Bluetooth,
  orientación y TalkBack. Mantener RC19 como referencia de firma e instalación.

Cambios entregados en el candidato:

| Área | Implementado en código | Falta verificar o completar |
| --- | --- | --- |
| Voz | Turnos acotados, tocar la cara para hablar en el dashboard, diagnóstico de latencia sin transcripciones, preferencia por español local instalado cuando Android lo verifica. | Rendimiento en HONOR con ruido/BT y detector local dedicado con música activa. |
| Aplicaciones | Spotify limita botones a la app y al resultado; no afirma que ya suena. WhatsApp pide aclaración cuando hay varios números. | Waze, reproducción real, cambios de interfaz y planes en tablet. |
| Modos | Modo Carro por dispositivo elegido, Casa/Trabajo con accesos, Kiosco de presentación con salida explícita. | QA física de conexión, reconexión y notificación; políticas MDM para kiosco real no incluidas. |
| Memoria | Opcional, cifrada y limitada a una app admitida durante 24 horas; consulta y borrado locales. | Contexto conversacional amplio no habilitado. |
| Rutinas | Editor local, recordatorios sin ejecución y envío manual de un evento HTTPS a Home Assistant. | [QA con un servidor autorizado; webhooks genéricos siguen pendientes](NEXO_AUTOMATION_HUB.md). |
| Visión | Previsualizar y confirmar el envío a Gemini, con modos de descripción, lectura o identificación. | Cámara, rotación y API de Gemini en la tablet. |
| Accesibilidad | Diseño apilado para ventanas estrechas o fuente ampliada; estados anunciables. | TalkBack y escalas en pantalla física. |

## RC21 — Mejoras pendientes (14-12-2026 · Panamá)

- RC19 continúa intacta; RC21 es candidata separada (versionCode 37).
- Voz: al finalizar la frase, un proveedor sin resultado final ya no ocupa toda la ventana de captura. Silencio normal no cuenta como fallo; se recupera el reconocedor ocupado o desconectado sin ejecutar resultados parciales. El detector dedicado con música sigue fuera de producción hasta validarlo en la HONOR con audio real.
- Modo Carro: la desconexión, el apagado de Bluetooth y la pérdida del permiso limpian el estado automático sin abrir Waze o Uber. Probar también audífonos no seleccionados, bloqueo y reconexión.
- Vision: se establece la orientación de la vista y de cada captura desde la pantalla activa; la confirmación de envío y la eliminación de fotos no cambian.
- Home Assistant: aceptación HTTP separada de acción observada; no se reenvía sin revisar el intento anterior. La confirmación de efecto es manual. Pendiente prueba con endpoint propio y acción inocua.
- Validación física: checklist NEXO_QA_RC20.md como base, comparar RC19 y RC21 en la misma tablet. Prioridad: activación y latencia con Spotify, recuperación de voz, permisos y Bluetooth. No declarar estable sin esa validación.
