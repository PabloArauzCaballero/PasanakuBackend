> **AVANCE: ver cada trabajo.** Este archivo solo dice qué viaja junto y por qué.

# Tren del 31/12: unión para el segundo pase a TEST

`dev` estaba en rojo por una tarea sin pantalla y por dos pruebas de la app: cada PR suelto habría dado rojo. Se prueban juntos.

| Trabajo | PR | Reporte |
|---|---|---|
| Partidas a aclarar | #1284 | `2026-12-30-partidas-a-aclarar-pantalla` |
| App del alta | #1282 | `2026-12-30-alta-codigo-claro` |
| Pruebas de la app | #1285 | `2026-12-31-app-en-verde` |
| Capturas intermitentes | #1279 | `2026-12-31-captura-intermitente` |
| Cuota por QR, apagada | #1283 | `2026-12-30-qr-cierre` |

Sobre la unión, en local: `regenerar.sh --rapido` sin diferencias, `verificar_*.py` en verde y 132 pruebas dirigidas de la app. Lo demás lo dice la CI de este PR.

**No cubierto:** teléfono real y TEST.
