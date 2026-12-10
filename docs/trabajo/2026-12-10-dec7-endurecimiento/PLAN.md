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
| H1.S1.M1 | H14.S1.M5: `entrega_simulada.sh frontend` | RESUMEN.md sin FAIL | `evidencia/H1.S1.M1-RESUMEN.md` | A MEDIAS (dec8 lote2) · **Qué anda:** 16 de 17 pasos PASS (`evidencia/entrega-frontend-dec8/RESUMEN.md`): instalar con corepack/yarn 4.18, tokens, simulado 536/536, tipos, lint, pruebas y a11y de backoffice y web, y **`rutas-vs-contratos` ahora PASA** (arreglado en `scripts/verificar_rutas_frontend.py`: resuelve la `const base` local, ignora los ayudantes `.pruebas.ts`, expande `decision` de `crearDecidirRecuperacion` y retira 3 «conocidas» que ya tienen contrato; 163 rutas, 162 con contrato, 1 conocida). Requiere `./gradlew generarClienteAngular` antes (clientes `clientes/angular/*` son generados). **Qué no anda:** `aceptacion-mock` 8 de 19 en rojo (F2 aceptar, F3 rechazar ×2, F4 límites ×5): el formulario de resolución no muestra los errores por campo tras `Resolver solicitud` y la consola de B registra 401/404/422 del doble (`evidencia/entrega-frontend-dec8/corrida-bo-mock.log`); además `aceptacion.sh` llama a `powershell.exe` (línea 15, no existe en Linux) y no pudo bajar un puerto. Clasificación provisional TEST_BUG/ENVIRONMENT, **sin reproducir en aislamiento**. **Qué falta:** reproducir F2 solo con trace, alinear el doble con los endpoints actuales de admisión y reemplazar `powershell.exe` por un equivalente portable. **Dónde quedó:** `scripts/verificar_rutas_frontend.py` modificado y verde; resto sin cambios |
| H1.S1.M2 | H3.S1.M4: humo del simulado en tres niveles (válido, límite, inválido) | los tres niveles observados | `evidencia/H1.S1.M2-humo.txt` | HECHO (dec8 lote2, contra el SIMULADO) · humo en tres niveles sobre `POST /sesiones/desafios` contra el servidor simulado local (Scalar sobre los contratos, `packages/simulado`): correcto 201 con el ejemplo del contrato; límite 201 sin el campo opcional y 422 `recurso` no-uuid; inválido 422 cuerpo vacío, 422 sin `Idempotency-Key`, 404 ruta inexistente (`evidencia/H1.S1.M2-humo-simulado-dec8.txt`; el nivel «sin token» devolvió 422 y no 401 en esta operación, tal cual). **No cubierto:** persistencia y recorrido cliente→dominio real (el simulado no persiste; exige el stack real con credenciales sembradas, que opera Pablo). Servidor detenido al terminar |
| H1.S1.M3 | H12.S1.M4 (parte automática): axe en web/backoffice | 0 violaciones o lista | `evidencia/H1.S1.M3-a11y.txt` | A MEDIAS (dec8 lote2) · **Qué anda:** `backoffice-a11y` y `web-a11y` (axe sobre componentes) PASAN en la entrega frontend (`evidencia/entrega-frontend-dec8/12-backoffice-a11y.log`, `16-web-a11y.log`). **Qué no anda:** la aceptación con axe estricto no llega a capturar en 8 pruebas (ver M1); sin lector de pantalla ni teléfono reales. **Qué falta:** cerrar M1 y repetir con `AXE_ESTRICTO=1`; lector de pantalla/teléfono (hardware, lo hace Pablo). **Dónde quedó:** sin cambios de código en esta fila |
| H1.S1.M6 | Hallazgo de M3 (agregado al plan): el botón del menú de cuenta no tenía nombre accesible en móvil | spec 1/1; axe sin `button-name` | `evidencia/H1.S1.M6-spec.txt` | HECHO · `aria-label="Cuenta: <rol>"` en `menu-de-usuario.ts`; `menu-de-usuario.spec.ts` 1/1 |
| H1.S1.M5 | Hallazgo de la corrida 1 (PRODUCT_BUG, agregado al plan): el generador de ejemplos del simulado emite un 410 con forma `error` aun cuando el contrato declara problem+json (`transparencia/publicarResena`) | `vitest run` de simulado 536/536 | `evidencia/H1.S1.M5-simulado.txt` | HECHO · 536/536 (antes 535/536), generador y ejemplo corregidos |
| H1.S1.M4 | H6.S1.M10 kong: e2e invitación `--repeat-each 50` | N/N o causa | `evidencia/H1.S1.M4-repeat.txt` | HECHO · no reproducible: `--repeat-each 50` → 250 passed (línea 71 incluida), `evidencia/H1.S1.M4-repeat.txt`; más 0/360 de sesiones previas. Sin causa demostrada (supuesto a confirmar con Pablo) |

## H2 — Gates y PR
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Gates, merge de `origin/dev`, PR a dev | gates sin FAIL | `evidencia/H2-gates.txt` | HECHO · testBarrido rc=0, verificar_criterios rc=0, matriz negativa rc=0 (218/67), catálogo sin diff, spotlessApply rc=0; generadores sin diff salvo `generar_boveda` (origin/dev ya diverge en 182 archivos, preexistente). `evidencia/H2-*` |
