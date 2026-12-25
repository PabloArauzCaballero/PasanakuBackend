# Revisión — flujo «sistema» (bandeja de notificaciones), H6.S4.M4

Capturas miradas una por una (Linux, Flutter 3.44.8, fuentes reales, datos SINTÉTICOS), en
`evidencia/despues/sistema/` (los PNG no se versionan: `scripts/ci/sin_capturas.sh`).
Se regeneran con `bash apps/movil/scripts/test_capturas.sh` (arnés general) y
`test/capturas/rediseno/bandeja_con_avisos_capturas_test.dart` (bandeja con avisos).

| Captura | Viewports | Temas | Visto |
|---|---|---|---|
| `notificaciones__{cargando,datos,vacio,error}` (arnés: la bandeja es local, «datos» sale vacío) | 360/412/600 | claro/oscuro | vacío orienta: círculo con campana, «Todavía no tenés avisos» y explicación |
| `notificaciones-con-avisos__datos` | 360/412/600 | claro/oscuro | «Hoy · 1 sin leer», «Ayer · 1 sin leer», `03/11/2026`; punto rojo además del texto; ícono con tono por aviso |
| `notificaciones-con-avisos__peorCaso` (300 avisos, título de 3 líneas) | 360/412/600 | claro/oscuro | el título largo parte en líneas sin romper la fila; encabezado «Hoy · 13 sin leer» |

Hallazgos sin corregir (fuera de esta microtarea): el ícono del aviso sigue siendo el de Material
(H4.S1.M9, barrido de `Icons.`); la hora de los avisos de ayer sale como fecha `07/12`.
