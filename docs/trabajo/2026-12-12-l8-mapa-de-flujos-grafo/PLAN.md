# Plan — L8 · Mapa de flujos como grafo

- Fecha: 2026-12-12 · Repos afectados: PasanakuBackend · Rama: `claude/l8-mapa-de-flujos-grafo-20261212` · Base: `dev`
- Predecesor: ninguno (carril L8 de la tanda del 2026-12-12, 8 sesiones con lotes disjuntos)
- Resultado observable: en el backoffice, `/sistemas/flujos` muestra cada flujo como un grafo de pasos con sus
  bifurcaciones (éxito, condiciones, errores), con zoom, navegable por teclado, legible en móvil, y cada nodo lleva a
  `/sistemas/operaciones/:id`. El catálogo de operaciones atribuye cada operación a su servicio real.
- Kill-test: `python3 -c` sobre `operaciones.json` cuenta `servicio == "src"` > 0, o `flujos.json` tiene un flujo sin
  nodos; o la pantalla de flujos sigue siendo una lista plana.

## Alcance
- IN: `scripts/generar_catalogo_operaciones.py`, `scripts/validar_flujos.py`, `docs/catalogo-de-flujos/*`,
  `apps/backoffice/src/app/rutas/sistemas/flujos/*`, `apps/backoffice/src/app/rutas/sistemas/operaciones/*`,
  `apps/backoffice/package.json` y `yarn.lock` (solo la dependencia del grafo).
- IN (artefacto generado acoplado): `servicios/auditoria/src/main/resources/catalogo/catalogo-operaciones.json`.
  Lo escribe el mismo generador y CI (`ci.yml:328`) exige que esté al día; regenerarlo es parte del arreglo del bug.
- OUT: contratos OpenAPI, código Java, otras pantallas del backoffice, tokens (`packages/tokens`), rutas
  (`sistemas.routes.ts`).
- Ambigüedades registradas:
  - A1 · Los `cus` de `FLUJOS_CATALOGO` no tienen fuente (p. ej. CU-61/62/63 para inversiones). Supuesto: los CU de
    cada flujo salen del YAML, escrito desde contratos/código; lo que no se sostiene se marca como hueco. Confirmar: Pablo.
  - A2 · Una operación que no es paso de ningún YAML: se asigna al flujo de su servicio con `asignacion: por-servicio`
    (no se finge que es un paso). Servicios sin flujo (si los hay) quedan con flujo `null`. Confirmar: Pablo.
  - A3 · Las «decisiones» de cada operación: solo las respuestas que el contrato declara para esa operación y los
    códigos AP del caso de uso con el HTTP que el contrato escribe; sin 401/403/422 de relleno. Confirmar: Pablo.

## Decisión de librería de grafos (registrada acá y en el REPORTE)
- Candidatas: `@foblex/flow@19.4.0` (peer `@angular/core >=17.3`, 3,9 MB desempaquetado, componentes propios de
  arrastre y conexión) vs `@dagrejs/dagre@3.1.3` (solo cálculo de layout, 1,4 MB desempaquetado, sin dependencia de
  framework) + SVG y nodos Angular propios.
- Elegida: **dagre 3.1.3 (versión fijada, publicada 2026-10-24, más de dos semanas) + SVG + nodos Angular**. Motivo: no
  depende de la versión de Angular (22), el nodo es un `<a routerLink>` nativo (teclado y lector de pantalla sin
  adaptar una librería de edición), y el tamaño es menor. Foblex está pensado para editores (arrastrar, conectar), que
  este mapa de solo lectura no usa.

## H1 — El catálogo atribuye cada operación a su servicio y su flujo reales
**CA:** Dado el generador, cuando corre, entonces ninguna operación tiene `servicio:"src"`, cada flujo con YAML tiene
sus operaciones-paso, y las decisiones salen del contrato.
**DoD:** generador corre con exit 0; conteos por servicio y flujo pegados; CI paso de divergencia reproducido.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Corregir `svc` (un `.parent` más) | 0 operaciones con `servicio:"src"` | `python3 scripts/generar_catalogo_operaciones.py` + conteo `Counter(servicio)` | HECHO |
| H1.S1.M2 | Asignar flujo desde los pasos de los YAML, si no por servicio | ninguna op-paso de un YAML cae en otro flujo | script de conteo por flujo pegado | HECHO |
| H1.S1.M3 | Decisiones solo desde el contrato (sin relleno) | 0 decisiones `AP-SISTEMA-01`; 401/403 solo si el contrato los declara | `grep -c AP-SISTEMA operaciones.json` → 0 | HECHO |

## H2 — Los 15 flujos tienen grafo real
**CA:** Dado `docs/catalogo-de-flujos/`, cuando se valida, entonces hay 15 YAML que pasan `validar_flujos.py`; lo no
sostenible está en `huecos`.
**DoD:** `python3 scripts/validar_flujos.py` → «Sin fallas.»; `--self-test` OK.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Validador acepta `huecos` del flujo y `hueco` en un caso sin prueba (aviso, no falla) | self-test cubre el caso | `python3 scripts/validar_flujos.py --self-test` → OK | HECHO |
| H2.S2.M1 | YAML onboarding-kyc-cuenta | valida | `validar_flujos.py docs/catalogo-de-flujos/onboarding-kyc-cuenta.yaml` | HECHO |
| H2.S2.M2 | YAML creacion-y-sorteo-grupo | valida | idem | HECHO |
| H2.S2.M3 | YAML garantia-incumplimiento-cobranza | valida | idem | HECHO |
| H2.S2.M4 | YAML administracion-usuarios-y-permisos | valida | idem | HECHO |
| H2.S2.M5 | YAML gobierno-catalogo-y-metadatos | valida | idem | HECHO |
| H2.S2.M6 | YAML reportes-y-cumplimiento-uif | valida | idem | HECHO |
| H2.S2.M7 | YAML contabilidad-y-cierre | valida | idem | HECHO |
| H2.S2.M8 | YAML inversiones-reserva-custodia | valida | idem | HECHO |
| H2.S2.M9 | YAML publicidad-y-campanas | valida | idem | HECHO |
| H2.S2.M10 | YAML tarifas-y-comisiones | valida | idem | HECHO |
| H2.S2.M11 | YAML transparencia-y-reputacion | valida | idem | HECHO |
| H2.S2.M12 | YAML notificaciones-y-mensajeria | valida | idem | HECHO |
| H2.S3.M1 | `flujos.json` generado desde los YAML (nodos y aristas) | 15 flujos, ninguno sin nodos; toda arista apunta a un nodo o FIN | script de chequeo pegado | HECHO |

## H3 — Vista de grafo en el backoffice
**CA:** Dado `/sistemas/flujos`, cuando se elige un flujo, entonces se ve su grafo con bifurcaciones, zoom, cada nodo
navega a su operación, todo operable por teclado, legible a 390 px, en claro y oscuro.
**DoD:** typecheck, lint, `ng test` dirigido, Playwright con capturas (claro/oscuro × escritorio/móvil) miradas.
**Estado:** A MEDIAS (falta H3.S1.M9)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Dependencia `@dagrejs/dagre@3.1.3` en el backoffice | `yarn install` exit 0; lockfile actualizado | salida de `yarn install` | HECHO |
| H3.S1.M2 | Tipos y servicio de flujos con nodos/aristas | typecheck verde | `yarn workspace @aportaya/backoffice typecheck` | HECHO |
| H3.S1.M3 | Layout dagre (función pura) + spec | spec verde | `ng test --include=...layout...spec.ts` | HECHO |
| H3.S1.M4 | Componente grafo SVG con nodos Angular, zoom, teclado + spec | spec verde | `ng test` dirigido | HECHO |
| H3.S1.M5 | `pantalla-flujos.ts` reemplaza la lista plana + spec | spec verde | `ng test` dirigido | HECHO |
| H3.S1.M6 | Variables CSS inexistentes → tokens reales en flujos/* y operaciones/* | 0 usos de `--fondo-tarjeta`, `--borde-tarjeta`, `--text-apagado`, `--f-mono` | `grep -rn` → vacío | HECHO |
| H3.S1.M7 | Prueba visual Playwright (4 capturas) | capturas miradas, consola sin errores | `playwright test` dirigido | HECHO |
| H3.S1.M8 | Lint y 200 líneas por archivo | lint verde | `yarn workspace @aportaya/backoffice lint` | HECHO |
| H3.S1.M9 | Capturas publicadas como adjunto del PR o artifact de CI (regla 40) | las 8 capturas enlazadas desde el REPORTE | enlace en el PR | A MEDIAS — S1 2026-12-25. Qué anda: el CI verde de #960 publica el grafo de `/sistemas/flujos` en 3 viewports × 2 temas (6 PNG `l5/cierre-flujos-*`, artifact `backoffice-capturas-…` 17058429652 del run 49915618003: https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/49915618003/artifacts/17058429652); miré escritorio claro, tablet oscuro y móvil claro y oscuro. Hallazgo a 390 px: `(UsuariosInternosControllerWebTest);` sobrepasa el borde derecho del recuadro de huecos (palabra larga sin corte), registrado en `../2026-12-25-s1-ci-filas/REPORTE.md`. Qué no anda: las 2 de «móvil ajustado» (claro/oscuro) no están en ningún artifact ni adjunto. Qué falta: agregar esa variante a `apps/backoffice/e2e/visual-l5-visuales-rotos.e2e.ts` (o adjuntar las 2 al PR) y enlazarlas desde el REPORTE; `apps/` queda fuera del lote S1 (`../2026-12-25-s1-ci-filas/evidencia/filas-l5-l8.txt`) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Otro carril cambia un OpenAPI | Catálogo desfasado en CI tras el merge | Regenerar al rebasar; anotado en el REPORTE |
| Un flujo sin pruebas reales para algún nivel | No se puede citar prueba | `hueco` declarado en el caso (aviso del validador), nunca una prueba inventada |
| Subagentes (hasta 4, CLAUDE.md) escriben YAML | Choque de archivos | Lotes disjuntos: cada agente solo escribe sus YAML |

## Desvíos registrados durante la ejecución
- H2.S2.M1–M12 los escribieron 3 subagentes en paralelo (4 YAML cada uno, lotes disjuntos; CLAUDE.md autoriza hasta 4).
  Sin git propio: la sesión principal validó y subió cada lote.
- Además de las 4 variables nombradas, había otras 10 inexistentes en `flujos/*` y `operaciones/*` (`--fondo-control`,
  `--text-suave`, `--borde-control`, `--brand-borde`, `--color-ok`, ...): se mapearon también a tokens reales (H3.S1.M6).
- `docs/catalogo-de-flujos/matriz.md` se regeneró (`scripts/matriz_de_pruebas.py`): su columna «Flujos» sale de los YAML.
- La prueba visual vive en `docs/trabajo/.../visual/` con su propio config: `apps/backoffice/e2e/` no es de este carril.
