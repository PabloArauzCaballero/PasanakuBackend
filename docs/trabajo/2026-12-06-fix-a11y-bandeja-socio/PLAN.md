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
| H1.S1.M7 | (agregada en ejecución) test:front de la raíz, como el paso f2 de CI | 16/16 tareas de turbo en verde | `yarn test:front` → `evidencia/05-suites-raiz.txt`, `evidencia/07-raiz-y-movil-salida-cruda.txt` | A MEDIAS — **Qué anda:** en Linux (Flutter 3.44.8, head cce618214) `yarn test:front` de la raíz dio `Tasks: 16 successful, 16 total`, exit 0 (15 tareas repetidas desde la caché de turbo de corridas reales previas; `@aportaya/movil` +1422 corrió de verdad). **Qué no anda:** sin caché (`yarn test:front --force`) falla 2 de 2 `@aportaya/simulado#test:front` (`pruebas/patrones-de-importe.spec.ts`, `SyntaxError: Unexpected end of JSON input`): `turbo.json` hace depender `test:front` de `^build` y no del `build` propio, así que `simulado:build` reescribe `generado/*.json` mientras el test los lee (carrera preexistente, fuera de alcance; no se tocó). **Qué falta:** que el dueño decida corregir la dependencia en `turbo.json` (o aceptar la corrida con caché como DoD) y una corrida en frío 16/16. **Dónde quedó:** solo docs; rama `claude/cierre-goldens-linux`; el CA no se reescribió |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La máquina local es más rápida que el runner de CI | No reproducir el plazo | Limitar CPU (taskpolicy/background) y comparar proporciones con el log de CI |
