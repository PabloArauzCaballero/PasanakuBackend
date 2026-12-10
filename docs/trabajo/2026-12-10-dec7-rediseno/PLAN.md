# Plan — dec7 rediseño bancario (sesión autónoma, unificación de dec5 + dec6)

- Fecha: 2026-12-10 · Repos: PasanakuBackend · Rama: `claude/dec7-rediseno-20261210` (desde `origin/pablo/tren2-20261210`) · Predecesor: dec5, dec6-rediseno-h6, dec6-rediseno-resto
- Planes de fondo: [rediseño bancario](../2026-10-21-rediseno-bancario/PLAN.md) y [dec5](../2026-12-10-dec5-rediseno/PLAN.md) (el estado vivo de cada fila está en ellos).
- Resultado observable: las tres ramas del rediseño quedan en una sola, «Crear grupo» conserva lo de las dos reescrituras y se ve bien en 3 anchos × 2 temas; las filas abiertas que dependen de dispositivo quedan declaradas.
- Kill-test: `flutter analyze` con errores, o un test de crear grupo en rojo, o una captura de crear grupo que se corte/desborde.
- Alcance IN: merge de las dos ramas dec6 y resolución de conflictos; filas abiertas de los dos planes. OUT: iPhone/cámara real/splash nativo, firma de Pablo.
- Ambigüedades/decisiones tomadas sin confirmar (a confirmar con Pablo): (1) de las tres extracciones del pie de «Crear grupo» (`acciones_de_crear_grupo.dart`, `crear_grupo_pie.dart`, pie en línea) se conserva `AccionesDeCrearGrupo` y se elimina `PieDelAsistenteDeGrupo` por duplicado (regla 95.1.3); (2) en `DesvanecidoInferior` se conserva el token (`Tokens.of(context).text`) y no el literal `Colors.transparent.withValues`; (3) `revision-final.md`: se conservan la de dec5 y la de dec6 (`revision-final-dec6.md`).

## H1 — Unificar y cerrar el rediseño

**CA:** Dado el árbol con dec5 y las dos ramas dec6, cuando se analiza y se corre la suite de la app, entonces no hay errores y «Crear grupo» muestra los tres pasos con las dos funcionalidades.
**DoD:** `flutter analyze`, tests dirigidos de crear grupo, suite completa de la app, capturas miradas, gates del repo.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Merge de `dec6-rediseno-h6` y `dec6-rediseno-resto` con conflictos resueltos | sin marcas de conflicto, `flutter analyze` limpio | `flutter analyze` → «No issues found» | HECHO |
| H1.S1.M2 | «Crear grupo» unificado: probado y mirado | 23 tests dirigidos en verde; 18 capturas (3 pasos × 3 anchos × 2 temas) miradas | `flutter test` dirigido + capturas | HECHO |
| H1.S1.M3 | Suite completa de la app en serie | verde | `evidencia/movil-suite.txt` → `+2324 ~1: All tests passed!`; diseño (unidad+widget +455, a11y +16, goldens +56) en `evidencia/diseno-suite.txt` | HECHO |
| H1.S1.M4 | Cierre de filas: las que exigen dispositivo/persona quedan declaradas | cada fila abierta con motivo | PLAN de fondo | HECHO |
| H1.S1.M5 | Gates del repo, merge `origin/dev`, UN PR a dev | gates en verde | salidas | HECHO (matriz negativa, criterios, catálogo de datos, spotlessApply, generadores sin diff y testBarrido exit 0; `evidencia/testBarrido.txt`) |
