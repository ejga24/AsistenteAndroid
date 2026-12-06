# NEXO RC20 | Validación para la HONOR Pad X9a

Base: [RC19](https://github.com/ejga24/AsistenteAndroid/releases/tag/nexo-rc19).
RC19 está instalada en la tablet de referencia y Eliel confirmó que responde, con demora
intermitente. Sigue siendo el punto de comparación. Un check de compilación no sustituye
esta hoja ni prueba que Android o una aplicación externa completaron una acción.

## Instalación sin perder configuración

1. Identificar la versión y el SHA del candidato y comprobar la firma contra RC19.
2. Si coincide la identidad de firma, instalar encima de RC19. Ante un error de firma,
   no desinstalar: registrar el error, conservar datos y verificar el APK.
3. Confirmar versión, permisos, credencial de IA, modos y preferencias después de actualizar.
   Para instalación limpia usar otro dispositivo o un perfil de prueba.
4. Estado de este documento al crearlo: **sin aprobación física de RC20**.

## Pruebas cortas, en orden

| Área | Prueba | Criterio |
| --- | --- | --- |
| Voz primera | Realizar diez turnos en una sala tranquila: «Oye NEXO» → «Dime» → «abre Waze». Repetir dentro del dashboard y con otra app en primer plano. | Registrar latencia de activación y de comando por separado, aciertos de diez, y si aparece la cara solo durante el turno. Comparar con RC19 en la misma tablet. |
| Voz natural | Decir «Oye NEXO, abre Spotify» sin pausa; luego hacer otro turno esperando «Dime». Dejar un turno sin comando. | Cada orden se ejecuta a lo sumo una vez; la sesión sin comando vence y vuelve a espera. |
| Voz segura | Dejar TV o conversación de fondo sin invocar al asistente; probar habla cerca de la frase de activación. | No ejecuta órdenes ambientales ni repite su propia voz. |
| Música y pantalla | Repetir con Spotify activo, pantalla bloqueada, después de desbloquear, y tras quitar y reconectar Bluetooth. | No se corta música por bucles de reconocimiento, no se omite el bloqueo. Si la disponibilidad de voz cambia, registrar si se recupera al detener música. |
| Ajustes MagicOS | Probar pausa/reanudar, permiso de micrófono retirado, cambio entre apps, reinicio y tiempo en reposo. | Estado coherente, no bucles. Tras reinicio, probar la reactivación permitida por Android; no asumir acceso permanente. |
| Waze | Abrir destino de prueba y confirmar en Waze que aparece el destino correcto, sin iniciar marcha. | Distinguir enlace enviado, destino mostrado y navegación iniciada. |
| Spotify y YouTube | Buscar un artista o título exacto; observar app abierta, resultado encontrado y audio reproducido por separado. | No pulsar Reproducir de otro resultado ni marcar audio verificado por lanzar un intent. |
| WhatsApp | Abrir contacto de prueba único y luego dos contactos con el mismo nombre. | Abre solo el chat único; ante duda pide aclaración; nunca envía un mensaje durante esta prueba. |
| Órdenes encadenadas | Plan de dos pasos permitido, plan cancelado y plan con acción fallida. | Orden correcto, se puede detener y no continúa por una ruta incierta. |
| Bluetooth del carro | Configurar el equipo del carro. Conectar audífonos y luego el carro estacionado; repetir conexión/desconexión. | Solo se activa para ese equipo, un saludo por conexión, sin abrir apps por sí solo, recupera el modo anterior cuando corresponda. |
| Casa/Trabajo/Kiosco | Entrar y salir de cada modo. Probar botón Atrás, rotación y reabrir dashboard. | Accesos del perfil funcionan; Kiosco de presentación tiene salida y no actúa como modo administrado del dispositivo. |
| Memoria | Con memoria apagada invocar «abre la última app». Activar, abrir una app permitida, repetir tras reiniciar NEXO y luego borrar memoria. | Sin guardado por defecto; recupera solo dato permitido, no queda historial tras borrar/desactivar; no envía recuerdos al motor de IA. |
| Rutinas | Crear y ejecutar localmente una rutina de prueba. Programar un aviso; luego cancelar otro. | Muestra vista previa; el aviso abre el centro, nunca ejecuta acciones por sí solo. Validar permisos, Doze y que no cambia si hay un error. |
| Home Assistant | Configurar un endpoint propio HTTPS de bajo riesgo, guardar sin hacer red, cancelar el envío y luego aprobar uno explícitamente. | Solo el último emite un evento, no se revela la URL, no se aceptan redirecciones. Probar con un caso autorizado. |
| Visión | Intentar con tablet bloqueada; desbloquear, abrir la cámara y confirmar explícitamente análisis de un objeto no sensible. Negar permiso y probar sin red. | No captura automáticamente, avisa cuando se envía imagen, ofrece salida y recupera errores. |
| Accesibilidad | Horizontal, vertical, ventana dividida, tamaño de texto de 130 % y 200 %, TalkBack. | Sin texto cortado, acciones alcanzables por desplazamiento y estados anunciados sin leer la cara decorativa. |
| Sesión prolongada | Usar en reposo y con música, anotar temperatura y batería de inicio/final en un intervalo comparable. | No regresión evidente frente a RC19; repetir antes de habilitar una escucha dedicada continua. |

Detener y reportar inmediatamente un envío o acción sensible no confirmada, ejecución ambiental,
actividad fuera de la app autorizada, exposición de datos o caída repetida del servicio.
