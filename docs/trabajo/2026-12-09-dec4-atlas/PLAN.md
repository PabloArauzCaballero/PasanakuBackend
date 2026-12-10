# Plan — dec4 atlas: filas abiertas de alta-atlas, campaña, portar-atlas y recorrido-real-local

- Fecha: 2026-12-09 · Repos afectados: este (docs/evidencia) · Predecesor: `2026-12-09-dec3-alta-atlas`, `2026-12-09-dec3-atlas-campania`
- Resultado observable: cada fila abierta queda HECHO con salida pegada, o A MEDIAS/BLOQUEADO con causa demostrada y simulación de tres niveles (regla 65). El único trabajo ejecutable en este contenedor es H2.S2.M2 de `recorrido-real-local` (backoffice servido contra el stack local).
- Kill-test: `curl :8081/actuator/health/readiness` y `ng serve` del backoffice; sin stack y sin backoffice servido no hay recorrido.

## Alcance
- IN: filas A MEDIAS de `2026-10-11-alta-atlas-sesion-premium` (H6.S3.M8, H10.S2.M2, H10.S2.M4), dec3-alta-atlas (M4, M6, M8, M9), dec3-atlas-campania (H2.S2.M2, H3.S3.M1, H4.S1.M1), recorrido-real-local H2.S2.M2.
- OUT: H6.S2.M3 (es de Pablo, teléfono real), TEST/producción, merge, despliegues, cambios de producto.
- Ambigüedades: arranque en frío con candado en web (`bloquearAlArrancar` retorna con `kIsWeb`) — a confirmar con Pablo; no se cambia.

## H1 — Entorno y recorrido del backoffice
**CA:** Dado el stack local y el backoffice servido, cuando se recorren las rutas, entonces queda registro por ruta/viewport/tema y los hallazgos.
**DoD:** salidas en `evidencia/`; `python3 .claude/hooks/plan_status.py --path <este PLAN>`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Docker, stack local y backoffice servido | readiness UP y `/ingreso` responde 200 | `evidencia/recorrido-3x2.md` (stack 8 servicios UP, `ng serve` 200) | HECHO |
| H1.S1.M2 | Recorrido del backoffice: rutas × 3 viewports × claro/oscuro | tabla por ruta con final, consola y red | `evidencia/recorrido-*.md` | HECHO |
| H1.S1.M3 | Clasificar con regla 65 las filas de dispositivo (H6.S3.M8, H10.S2.M2, H10.S2.M4, campaña H3.S3.M1) | cada una con doble en 3 niveles o causa | `evidencia/clasificacion.md` | A MEDIAS |
| H1.S1.M4 | REPORTE.md, gates, PR a dev | PR abierto | `gh api` | A MEDIAS · 2026-12-10 (dec5): qué anda: el PR #840 a dev está abierto (`gh api`). Qué no anda: el plan quedó EN CURSO al cerrar la sesión de origen; M3 sigue A MEDIAS. Qué falta: que la sesión de dec4-atlas o Pablo confirme gates y cierre del PR. Dónde quedó: sin cambios de código, solo el estado de esta fila |
