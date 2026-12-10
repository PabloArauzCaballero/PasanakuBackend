# Plan — Dec7: endurecimiento, filas abiertas (cierre autónomo)

- Fecha: 2026-12-10 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-10-dec6-endurecimiento`
- Rama: `claude/dec7-endurecimiento-20261210` (desde `origin/pablo/tren2-20261210`)
- Resultado observable: cada fila abierta de los siete planes de origen queda HECHO con salida literal, o con veredicto honesto y lo que falta; ninguna se presenta verde por un doble.
- Kill-test: `bash scripts/entrega_simulada.sh frontend` desde esta rama no llega a `RESUMEN.md` con todos los pasos PASS → H14.S1.M5 (modo frontend) no está hecha.

## Alcance
- IN: H14.S1.M5, H3.S1.M4, H14.S1.M4, H12.S1.M4 (parte axe/teclado), H6.S1.M10 (kong) de los planes de origen; este directorio.
- OUT: H15.S1.*, H16.S1.M3/M4; iPhone (H3.S1.M2 deep-link); ticket GitHub Support (H1.S3.M5, D20, lo ejecuta Pablo); redespliegue a TEST (H17.S7.M3, clave SSH del dueño); lector de pantalla/teléfono reales; producción/TEST; merge/push a dev/test/main.
- Ambigüedades: ninguna nueva.

## H1 — Filas ejecutables sin stack de servicios
**CA:** Dado un clon con dependencias, cuando corre la entrega simulada en modo frontend, entonces cada paso queda PASS/FAIL con su log y los límites declarados.
**DoD:** salidas en `evidencia/`. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | H14.S1.M5: `entrega_simulada.sh frontend` | RESUMEN.md sin FAIL | `evidencia/H1.S1.M1-RESUMEN.md` | A MEDIAS · Qué anda: 16 de 18 pasos PASS (instalar, tokens, simulado 536/536, tipos, lint, pruebas y a11y de backoffice y web). Qué no anda: `rutas-vs-contratos` FALLA (14 rutas de `publicidad/socios/dominio` sin contrato) y `aceptacion-mock` falla 9 de 21: el doble con estado no implementa `GET /grupos/solicitudes` ni los endpoints actuales de admisión (queda en «Cargando el expediente»; TEST_BUG, doble desactualizado). Qué falta: actualizar el doble y las specs F2–F5 al contrato actual y contratar o quitar las 14 rutas. Dónde quedó: `evidencia/entrega-frontend/`, `evidencia/H1.S1.M3-aceptacion-corrida2.log` |
| H1.S1.M2 | H3.S1.M4: humo del simulado en tres niveles (válido, límite, inválido) | los tres niveles observados | `evidencia/H1.S1.M2-humo.txt` | A MEDIAS · Qué anda: nada nuevo. Qué no anda: las colecciones de `postman/humo` apuntan a los servicios reales, no al simulado; H3.S1.M4 exige recorrido cliente→dominio con persistencia. Qué falta: stack real con credenciales sembradas. Dónde quedó: sin cambios |
| H1.S1.M3 | H12.S1.M4 (parte automática): axe en web/backoffice | 0 violaciones o lista | `evidencia/H1.S1.M3-a11y.txt` | A MEDIAS · Qué anda: axe estricto halló un `button-name` crítico real (ver M6); tras el arreglo no se generó `axe-mock.jsonl` (0 violaciones) en las 12 pruebas que corren. Qué no anda: 9 pruebas de aceptación no llegan a capturar (ver M1). Qué falta: arreglar el doble, repetir, y lector de pantalla/teléfono reales. Dónde quedó: `evidencia/aceptacion-mock/` |
| H1.S1.M6 | Hallazgo de M3 (agregado al plan): el botón del menú de cuenta no tenía nombre accesible en móvil | spec 1/1; axe sin `button-name` | `evidencia/H1.S1.M6-spec.txt` | HECHO · `aria-label="Cuenta: <rol>"` en `menu-de-usuario.ts`; `menu-de-usuario.spec.ts` 1/1 |
| H1.S1.M5 | Hallazgo de la corrida 1 (PRODUCT_BUG, agregado al plan): el generador de ejemplos del simulado emite un 410 con forma `error` aun cuando el contrato declara problem+json (`transparencia/publicarResena`) | `vitest run` de simulado 536/536 | `evidencia/H1.S1.M5-simulado.txt` | HECHO · 536/536 (antes 535/536), generador y ejemplo corregidos |
| H1.S1.M4 | H6.S1.M10 kong: e2e invitación `--repeat-each 50` | N/N o causa | `evidencia/H1.S1.M4-repeat.txt` | HECHO · no reproducible: `--repeat-each 50` → 250 passed (línea 71 incluida), `evidencia/H1.S1.M4-repeat.txt`; más 0/360 de sesiones previas. Sin causa demostrada (supuesto a confirmar con Pablo) |

## H2 — Gates y PR
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Gates, merge de `origin/dev`, PR a dev | gates sin FAIL | `evidencia/H2-gates.txt` | HECHO · testBarrido rc=0, verificar_criterios rc=0, matriz negativa rc=0 (218/67), catálogo sin diff, spotlessApply rc=0; generadores sin diff salvo `generar_boveda` (origin/dev ya diverge en 182 archivos, preexistente). `evidencia/H2-*` |
