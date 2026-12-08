# Plan — test:a11y de la bandeja del socio vence por plazo en CI

- Fecha: 2026-12-06 · Repos afectados: PasanakuBackend (solo `packages/chat-socios`) · Predecesor: PR #633 (alta del paquete)
- Resultado observable: el job «Frontend — Flutter y Angular (ADR-044)», paso `f3 · test:a11y`, deja de fallar por cronómetro en `bandeja-del-socio.a11y.spec.ts`, con los mismos casos y aserciones.
- Kill-test: `yarn workspace @aportaya/chat-socios test:a11y` (y bajo CPU limitada) sigue mostrando `Test timed out in 5000ms`.

## Alcance
- IN: `packages/chat-socios/src/bandeja-del-socio/bandeja-del-socio.a11y.spec.ts`; este directorio de trabajo.
- OUT: cualquier otro paquete, app o rama de PR; la configuración de vitest/turbo; el componente.
- Ambigüedades registradas: ninguna.

## H1 — El gate a11y de chat-socios mide accesibilidad, no el cronómetro
**CA:** Dado el spec de a11y de la bandeja, cuando corre en CI bajo carga, entonces los 20 casos (claro/oscuro, incluido el borde de 30 carpetas) pasan axe sin violaciones y ninguno falla por plazo.
**DoD:** test:a11y y test:front del paquete en verde; lint y typecheck en verde; evidencia en `evidencia/`.
**Estado:** A MEDIAS (ver H1.S1.M7)

### H1.S1 — Causa demostrada y corrección mínima
**CA:** La causa del exceso de 5 s está medida (dónde va el tiempo) y la corrección actúa sobre ella sin debilitar ningún caso.
**DoD:** salidas de medición y de las suites pegadas en `evidencia/`.
**Estado:** A MEDIAS (ver H1.S1.M7)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir y medir por test (normal y con CPU limitada) y separar montar vs axe | Hay números por fase para «datos» y «30 carpetas», en primera y segunda corrida | `yarn workspace @aportaya/chat-socios test:a11y` + medición instrumentada → `evidencia/01-medicion.txt` | HECHO |
| H1.S1.M2 | Corrección mínima según la causa, siguiendo el patrón del repo | Mismos 20 casos, mismas aserciones; cambio solo en el spec | `git diff --stat` → solo el spec | HECHO |
| H1.S1.M3 | test:a11y del paquete en verde (normal y con CPU limitada) | 20/20 PASS | `yarn workspace @aportaya/chat-socios test:a11y` → `evidencia/02-test-a11y.txt` | HECHO |
| H1.S1.M4 | test:front del paquete en verde | todos PASS | `yarn workspace @aportaya/chat-socios test:front` → `evidencia/03-test-front.txt` | HECHO |
| H1.S1.M5 | lint y typecheck del paquete en verde | exit 0 | `yarn workspace @aportaya/chat-socios lint && ... typecheck` → `evidencia/04-lint-typecheck.txt` | HECHO |
| H1.S1.M6 | (agregada en ejecución) test:a11y de la raíz, como el paso f3 de CI | 16/16 tareas de turbo en verde | `yarn test:a11y` → `evidencia/05-suites-raiz.txt` | HECHO |
| H1.S1.M7 | (agregada en ejecución) test:front de la raíz, como el paso f2 de CI | 16/16 tareas de turbo en verde | `yarn test:front` → `evidencia/05-suites-raiz.txt`, `evidencia/07-raiz-y-movil-salida-cruda.txt` | HECHO — causa: `simulado#test:front` no dependía de su propio `build` (que genera `generado/*.json`); en frío corría sin `generado/` o en carrera con `simulado:build` disparado como `^build` de sus consumidores (reproducido: 3 fallos en patrones-de-importe y otros, `evidencia/08`). Fix: `packages/simulado/turbo.json` (`extends //`, `test:front` dependsOn `^build`,`build`); el test no se tocó. Cold run `yarn test:front --force` → `Tasks: 16 successful, 16 total`, exit 0, 0 cached (`evidencia/10-test-front-force-completo.txt`, `09`, `11`). Prerrequisitos de entorno (como f0d de CI, no están en el grafo de turbo): `./gradlew generateOpenApiClients --no-parallel` y `yarn workspace @aportaya/movil build` (build_runner) — sin ellos chat-socios/movil fallan por clientes gitignored ausentes. |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La máquina local es más rápida que el runner de CI | No reproducir el plazo | Limitar CPU (taskpolicy/background) y comparar proporciones con el log de CI |
