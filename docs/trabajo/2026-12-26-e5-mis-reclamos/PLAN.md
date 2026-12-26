# Plan — Mis reclamos en la app

- Fecha: 2026-12-26 · Repos afectados: pasanakubackend · Rama: `claude/e5-soporte-20261225-h29` · Predecesor: `2026-12-25-e5-soporte`
- Resultado observable: la persona ve sus reclamos, hasta cuándo le tienen que responder y la respuesta.
- Kill-test: pedir la lista con el token de otra persona y ver un reclamo ajeno.

## Alcance
- IN: traer `89a323fef` a la unión para TEST (`b327a4b0f`).
- OUT: cambios de diseño.
- Ambigüedades registradas: el número de versión de `cumplimiento` (puse 3.5.0) lo fija quien arma la unión.

## H1 — Mis reclamos
**CA:** Dada una persona con reclamos, cuando abre «Mis reclamos», entonces ve solo los suyos. **DoD:** pruebas del servidor y de la app. **Estado:** A MEDIAS
### H1.S1 — Traerlo a la unión
**CA:** ídem. **DoD:** ídem. **Estado:** A MEDIAS
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Servidor: `listarMisReclamos` | ajeno no se ve | `:servicios:cumplimiento:{check,integrationTest}` | HECHO |
| H1.S1.M2 | App: pantalla y accesos | analiza y pasa | `flutter analyze`, `flutter test` | A MEDIAS: el código está, no se probó sobre esta unión |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La app cambió desde `89a323fef` | una prueba falla | correr toda la suite antes de unir |
