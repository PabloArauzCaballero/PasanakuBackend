# Oportunidades de movimiento — auditoría por flujo (H5.S1.M1)

Método: por cada flujo del plan (H6), se nombra el momento, el propósito (¿de dónde salió? / ¿me hizo caso?) y la
pieza. «Existe» = hay uso verificado por `grep` en `apps/movil/lib` (2026-12-08). «Falta» = no hay pieza usada hoy.
Regla de la casa: nada disparado por la persona pasa de 320 ms (`Movimiento`, `packages/diseno_flutter/lib/atomos/movimiento.dart`)
y todo se apaga con `reducirMovimiento`. La decisión «no animar» también cuenta como decisión.

| Flujo | Momento | Propósito | Pieza | Estado | Decisión |
|---|---|---|---|---|---|
| Portada / tour | Entrada de la portada | ¿de dónde salió? | `AparicionEscalonada` (pantalla_portada, `escalonDePortada` 40 ms) | Existe | Animar (40 ms de paso) |
| Portada / tour | Cambio de lámina del tour | ¿de dónde salió? | `BarraDePuntos` | Existe, sin resorte | Animar: indicador con resorte crítico (H6.S3.M2, pendiente) |
| Ingreso | Credencial rechazada | ¿me hizo caso? | `sacudida_de_credenciales` (300 ms) | Existe | Animar |
| Ingreso | Entrada del formulario | ¿de dónde salió? | `AparicionEscalonada` (pantalla_sesion) | Existe | Animar |
| Alta (6 pasos) | Captura guardada | ¿me hizo caso? | `popDeCaptura` / `destelloDeCaptura` + `HundidoAlTocar` (riel de capturas) | Existe | Animar |
| Alta | Cuenta creada | éxito | `CelebracionDeExito` (mostrar_celebracion_de_alta) | Existe | Animar, solo éxito |
| Navegación | Cambio de pestaña | ¿de dónde salió? | `BarraPestanas` con píldora de resorte (shell) | Existe | Animar |
| Navegación | Cambio de pantalla | dirección | `TransicionDeMarca` (rutas de entrada); `TransicionDeEje` sin uso en `apps/movil/lib` | Parcial | Animar solo donde ya hay `TransicionDeMarca`; el eje compartido queda pendiente (H3.S1.M4) |
| Inicio (saldo) | Carga inicial | no parecer roto | `EsqueletoBrillante` | Existe | Animar (se apaga con reducir movimiento) |
| Inicio (saldo) | Refrescar | ¿me hizo caso? | `RefreshIndicator` de fábrica | Existe (de fábrica) | Falta la versión de marca (H5.S2.M6) |
| Inicio (saldo) | Ocultar / mostrar saldo | ¿me hizo caso? | desenfoque + fundido 160 ms (`encabezado_de_saldo`) | Existe | Animar |
| Inicio (saldo) | Cifra que cambia | ¿qué cambió? | `MontoQueSube` en recarga; en el héroe: falta | Parcial | Animar el héroe al refrescar (H5.S2.M2, pendiente) |
| Inicio (feed) | Filas de movimientos | ¿de dónde salió? | `AparicionEscalonada(escalon: 30 ms)` (lista_de_movimientos) | Existe | Animar |
| Recargar | Espera de confirmación | estado honesto | `SuperficieViva` (latido_de_espera) | Existe | Animar con calma; texto «esperando confirmación» manda |
| Recargar / retirar | Monto tecleado | ¿me hizo caso? | `MontoQueSube` | Existe en recarga | No animar cada tecla; sí al fijar el monto |
| Transferir / retirar | Hoja de confirmación | ¿de dónde salió? | `HojaDeConfirmacion` | Falta | Animar con resorte (H4.S3.M5, pendiente) |
| Aportar | Aporte confirmado por la pasarela | éxito de dinero | `CelebracionDeExito` (hoy solo en el alta) | Falta | Animar solo tras confirmación del webhook, nunca por el `return_url` (regla 91.3) |
| Grupos | Lista de grupos | ¿de dónde salió? | sin pieza | Falta | No animar la lista; sí la tarjeta nueva al crearla (pendiente) |
| Sorteo | Resultado | momento protagonista | rueda (`pintor_de_rueda`) | Existe | Animar; la verificación explicada va en texto, no en movimiento |
| Notificaciones | Bandeja | lectura | sin pieza | — | No animar: lista de lectura |
| Perfil / ayuda | Tutorial guiado | ¿dónde mirar? | `FocoDeTutorial` (capa_de_tutorial) | Existe | Animar |
| Candado / bloqueo | Cubierta de sesión | ¿qué pasó? | `saleCandado` 160 ms | Existe | Animar (salida más corta que entrada) |
| Todas | Escala de pantalla completa | — | — | — | Prohibido: los objetos se desplazan y aparecen, no se inflan |

**Cobertura:** 17 flujos (nombres distintos en la tabla), 23 decisiones: 18 «animar» y 5 «no animar / prohibido / según pieza».
6 filas con pieza faltante o parcial (eje compartido, hoja de confirmación, rodillo del héroe, refrescar de marca,
celebración de aporte, lista/tarjeta de grupo nueva) quedan como pendientes de H3/H4/H5/H6, ya en el plan.
No cubierto: ninguna decisión se validó con video (los MP4 los pide cada microtarea de H5.S2).
