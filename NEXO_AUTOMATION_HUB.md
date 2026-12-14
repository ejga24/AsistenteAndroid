# NEXO — Rutinas locales

En **Rutinas**, toca **Crear rutina**. Agrega hasta seis pasos de la lista permitida. Por ejemplo, *Volumen multimedia al 25 %* y después *Abrir Waze*. Solo se puede abrir una app y debe ser el último paso. El Hub no inicia navegación ni pulsa botones de otras apps.

**Revisar y ejecutar** muestra la secuencia completa. Solo **Ejecutar ahora** inicia la rutina en primer plano y con la tablet desbloqueada. Se revisan los permisos de cada capacidad y la disponibilidad de las apps antes del primer efecto; un fallo detiene los pasos restantes. Los pasos que ya se aplicaron no se revierten. El historial de actividad registra el resultado y la cantidad de pasos, no el nombre elegido para la rutina.

**Programar aviso** usa una notificación aproximada, no ejecuta la rutina. Tocarla abre la vista previa; desde ahí se necesita otra acción explícita. Las notificaciones se pueden desactivar. El sistema puede demorar el aviso por batería o reposo; no sobrevive al reinicio ni al cierre forzado del sistema. Sin permiso no se programa. La pantalla bloqueada no revela el nombre ni ejecuta nada.

Las rutinas se guardan cifradas en el dispositivo con el almacén de NEXO. No se transmiten a una IA ni a servidores. El programador local solo conserva el UUID de la rutina y metadatos de horario. El motor de rutinas no admite órdenes libres, enlaces, acciones sensibles ni servicios externos.

## Aceptación en la HONOR Pad

1. Crear la rutina de ejemplo, cerrar y volver a abrir NEXO y comprobar que persiste.
2. Cerrar la vista previa: ni el volumen ni la app deben cambiar. Ejecutar explícitamente: debe ajustarse el volumen y abrir Waze, sin iniciar navegación.
3. Desactivar Navegación en Skills o quitar Waze en una tablet de prueba: la rutina debe detenerse sin tocar el volumen.
4. Programar aviso a un minuto, salir del Hub y recibir el recordatorio (puede retrasarse). Tocar la notificación: no debe ejecutar por sí sola. Probar cancelar y negar la autorización de notificaciones.
5. Verificar modo vertical/horizontal, texto ampliado, rotación y TalkBack. Comprobar modo reposo y reinicio; no reportar exactitud de horario sin prueba física.

## Home Assistant (conexión manual separada)

Opcional y desactivada hasta que guardes una URL propia, TLS válido y ruta exacta `/api/webhook/<id aleatorio de 20 a 128 caracteres>`. No admite HTTP, usuario/contraseña en URL, parámetros, fragmentos, redirecciones, URL arbitrarias ni tokens administrativos. En Home Assistant, limita el webhook a red local, fabrica un ID aleatorio y configura una automatización de bajo riesgo. No lo vincules a puertas, cerraduras, alarmas ni a acciones sensibles.

La URL se guarda cifrada y nunca se muestra ni se escribe en el historial. Guardar no emite conexiones. Al revisar y pulsar **Enviar una vez** se transmite solo `{}` por POST, en primer plano y con la tablet desbloqueada. Un 2xx solo confirma que se recibió el evento. NEXO no lee el cuerpo ni revierte la acción remota. El botón **Registrar lo que observé** permite distinguir el envío de lo que tú confirmaste en Home Assistant o en el dispositivo. Mientras esté pendiente de revisión, no se puede repetir el envío desde la pantalla; si se cierra la app, el estado de revisión se conserva cifrado sin URL, payload, hora ni historial de automatizaciones. Una redirección no se sigue y los resultados inciertos también requieren revisar antes de repetir. Quitar la conexión elimina la URL y el último estado de revisión de NEXO.

Para cerrar QA falta una prueba autorizada en la HONOR contra un caso de Home Assistant de bajo riesgo que gestione el usuario, con el endpoint y consentimientos configurados localmente. No se incluyeron pruebas de red externas. Quedan pendientes conectores y webhooks arbitrarios, múltiples endpoints, disparadores remotos y acciones automáticas.

Prueba física adicional: con un evento de bajo riesgo y sin datos sensibles, cancela primero la confirmación. Verifica que un 2xx deje el estado pendiente y no permita reenviar; rota la tablet, observa el efecto en Home Assistant y marca el resultado. Comprueba que un error de servidor conserve un estado incierto, no que declare éxito.
