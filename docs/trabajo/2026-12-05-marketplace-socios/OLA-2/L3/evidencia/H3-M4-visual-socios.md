# L3.H3.M4 — prueba visual del alta del socio (backend simulado)

Comando: `cd apps/backoffice && yarn playwright test e2e/socios --workers=1 --retries=0 --trace off` → **EXIT=0, 15 passed**
(3 del recorrido funcional + 12 visuales). Cada visual exige consola sin errores y `scrollWidth ≤ clientWidth`.

Capturas (24, NO van al repo: `.playwright/backoffice/visual/socios/`, gitignored; artifact de CI): `bandeja`, `ficha`,
`importacion`, `bandeja-error` × `movil` 360×800 · `tablet` 768×1024 · `escritorio` 1280×800 × `light` · `dark`,
con `reducedMotion: 'reduce'`.

## Lo que se MIRÓ (y lo que cambió por mirarlo)

| Captura | Observación | Acción |
|---|---|---|
| ficha.escritorio.light | Jerarquía correcta; faltantes con chip + texto («Cumplido»/«Pendiente»), no solo color; cuenta enmascarada con enfriamiento | — |
| ficha.escritorio.light | La cabecera repetía la descripción de la bandeja | Descripción propia de la ficha |
| importacion.movil.dark | Las celdas con error quedaban fuera de vista (la tabla se desplaza dentro de su caja) | Resumen «Errores por celda» bajo la tabla (fila · columna: mensaje, con ícono) |
| importacion.* | «1 válidas y 1 con errores» | Plurales correctos («1 válida y 1 con error») |
| importacion.escritorio.light | Celda con error: borde, ícono y «Error: …» en texto | — |
| ficha.movil.dark | Una columna, sin desborde, contraste correcto en oscuro | — |
| bandeja.movil.light | La tabla pasa a tarjetas y conserva «Abrir expediente» por fila | — |
| bandeja-error.tablet.dark | Error accionable con código de seguimiento y «Volver a intentar», sin cuerpo crudo | — |
| ficha / importacion (todas) | El botón nativo del `<input type=file>` conserva el aspecto del navegador y su idioma («Choose File», Chromium de prueba en inglés) pese al estilo con tokens de `::file-selector-button` | Observación menor registrada en el REPORTE (no hay átomo de archivo en `@aportaya/ui`) |

Re-corrida tras los cambios: vitest de socios 39/39 (sin la de rutas), lint + `verificar_frontend.py` EXIT=0, E2E 15/15.
