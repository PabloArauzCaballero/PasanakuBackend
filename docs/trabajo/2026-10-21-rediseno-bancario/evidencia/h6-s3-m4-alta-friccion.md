# H6.S3.M4 — Alta: auditoría de fricción y ayuda en contexto (2026-12-09)

Skill `signup` aplicada sobre los seis pasos reales (`PasoAlta`), leyendo los campos del código
(`pasos_alta/*.dart`). No se quitó ningún campo: los de identidad los exige el expediente (CU-01) y
decidir qué dato se pide es una decisión de negocio/cumplimiento, no de esta fila.

| Paso | Campos que pide | Qué ya reduce la fricción | Cambio de hoy |
|---|---|---|---|
| 1 cuenta | celular, correo, contraseña, repetir contraseña | ojo para ver la clave, reglas visibles, advertencia de estafa | sin cambio (ya traía `registroIntro`) |
| 2 código | 6 dígitos (celdas) | reenvío, «no me llega» | celdas con estado lleno (H6.S3.M3) |
| 3 documento | número de CI, expedido en, vence el, fotos | «Saltar por ahora» (el carnet se puede dejar para después) | **línea de contexto** `introDocumento` |
| 4 datos | nombres, apellidos, fecha de nacimiento | cotejo en el paso siguiente | **línea de contexto** `introDatos` |
| 5 actividad | origen de fondos (+detalle), actividad (+detalle), monto estimado | el monto es opcional | **línea de contexto** `introActividad` |
| 6 contrato | tres casillas de aceptación | «Último paso» | sin cambio (ya se explica) |

Progreso visible: cabecera «FASE n DE 4» con barra (`CabeceraDeFase`), ya existente.

Lo que NO se hizo, con motivo:
- Quitar o fusionar campos: `DECISION_REQUIRED` (cumplimiento / negocio). Candidatos a plantear a
  Pablo: «repetir contraseña» (D de 2026-12-04 lo pidió expresamente, no se toca) y los campos de detalle
  de origen/actividad cuando se elige una opción cerrada.
- Afirmar por qué la normativa pide el origen de fondos: sin fuente en el repo no se escribe (regla 00).

Verificación: `flutter test test/identidad test/goldens/h10_alta_*_test.dart test/goldens/h8_alta_oscura_test.dart`
→ ver `h6-s3-m4-alta-friccion.txt`. Goldens h10 de documento, datos y actividad (claro/oscuro × 360/412/600)
y h8 oscuro regenerados en Linux y mirados.
