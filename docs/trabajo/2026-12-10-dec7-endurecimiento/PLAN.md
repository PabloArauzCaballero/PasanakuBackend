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
| H1.S1.M1 | H14.S1.M5: `entrega_simulada.sh frontend` | RESUMEN.md sin FAIL | `evidencia/H1.S1.M1-RESUMEN.md` | HECHO (dec9-lote8 2026-12-10). `bash scripts/entrega_simulada.sh frontend` → 17 de 17 PASS, «TODOS LOS PASOS EN VERDE» (`evidencia/entrega-frontend-dec9/RESUMEN.md`), incluida `aceptacion-mock`: 19 de 19 en verde con `AXE_ESTRICTO=1` (`evidencia/aceptacion-completa/corrida.log`; el #9 «DESEADO» es el fallo esperado documentado). **Causa raíz reproducida en aislamiento** (F2 solo, `evidencia/aceptacion-f2` retirada tras pasar): no era el formulario sino el doble desalineado — la pantalla actual consulta `GET /grupos/solicitudes` (bandeja), `/grupos/solicitudes-escaladas`, `/identidad/tutoriales/progreso` y `/desembolsos`, que el doble no tenía (404) y `httpResource.value()` en error dejaba el esqueleto «Cargando» para siempre. Clasificación: TEST_BUG (doble obsoleto) + F4 con texto de vacío viejo (el producto pasó a «decisión directa»). Arreglos: `apps/backoffice/e2e/aceptacion/apoyo/doble-con-estado.ts` (4 rutas del contrato), `f4-limites.aceptacion.e2e.ts` (texto vigente, sin debilitar), `aceptacion.sh` portable (lsof/kill en Linux, baja por PID lo lanzado; antes `powershell.exe`). Entorno: un OOM-kill de `ng serve` por huérfanos propios, resueltos. Sigue siendo VERIFIED_FUNCTIONAL_ONLY (doble, no servicios reales). Falta: nada de esta fila |
| H1.S1.M2 | H3.S1.M4: humo del simulado en tres niveles (válido, límite, inválido) | los tres niveles observados | `evidencia/H1.S1.M2-humo.txt` | HECHO (dec8 lote2, contra el SIMULADO) · humo en tres niveles sobre `POST /sesiones/desafios` contra el servidor simulado local (Scalar sobre los contratos, `packages/simulado`): correcto 201 con el ejemplo del contrato; límite 201 sin el campo opcional y 422 `recurso` no-uuid; inválido 422 cuerpo vacío, 422 sin `Idempotency-Key`, 404 ruta inexistente (`evidencia/H1.S1.M2-humo-simulado-dec8.txt`; el nivel «sin token» devolvió 422 y no 401 en esta operación, tal cual). **No cubierto:** persistencia y recorrido cliente→dominio real (el simulado no persiste; exige el stack real con credenciales sembradas, que opera Pablo). Servidor detenido al terminar |
| H1.S1.M3 | H12.S1.M4 (parte automática): axe en web/backoffice | 0 violaciones o lista | `evidencia/H1.S1.M3-a11y.txt` | HECHO (dec9-lote8 2026-12-10; parte automática, que es lo que la fila declara). axe sobre componentes de backoffice y web PASA (`evidencia/entrega-frontend-dec9/12-backoffice-a11y.log`, `16-web-a11y.log`) y la aceptación con `AXE_ESTRICTO=1` corre 19 de 19 sin violaciones (`evidencia/aceptacion-completa/corrida.log`). Lector de pantalla y teléfono reales son hardware y siguen en la fila H12.S1.M4 de su plan (Pablo), no aquí |
| H1.S1.M6 | Hallazgo de M3 (agregado al plan): el botón del menú de cuenta no tenía nombre accesible en móvil | spec 1/1; axe sin `button-name` | `evidencia/H1.S1.M6-spec.txt` | HECHO · `aria-label="Cuenta: <rol>"` en `menu-de-usuario.ts`; `menu-de-usuario.spec.ts` 1/1 |
| H1.S1.M5 | Hallazgo de la corrida 1 (PRODUCT_BUG, agregado al plan): el generador de ejemplos del simulado emite un 410 con forma `error` aun cuando el contrato declara problem+json (`transparencia/publicarResena`) | `vitest run` de simulado 536/536 | `evidencia/H1.S1.M5-simulado.txt` | HECHO · 536/536 (antes 535/536), generador y ejemplo corregidos |
| H1.S1.M4 | H6.S1.M10 kong: e2e invitación `--repeat-each 50` | N/N o causa | `evidencia/H1.S1.M4-repeat.txt` | HECHO · no reproducible: `--repeat-each 50` → 250 passed (línea 71 incluida), `evidencia/H1.S1.M4-repeat.txt`; más 0/360 de sesiones previas. Sin causa demostrada (supuesto a confirmar con Pablo) |

## H2 — Gates y PR
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Gates, merge de `origin/dev`, PR a dev | gates sin FAIL | `evidencia/H2-gates.txt` | HECHO · testBarrido rc=0, verificar_criterios rc=0, matriz negativa rc=0 (218/67), catálogo sin diff, spotlessApply rc=0; generadores sin diff salvo `generar_boveda` (origin/dev ya diverge en 182 archivos, preexistente). `evidencia/H2-*` |
