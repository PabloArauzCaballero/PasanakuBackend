> **AVANCE: 6 / 6 — 100,0 %.** (H3.S1.M1 `HECHO` contra el backend simulado: 46 E2E en verde, 1 worker. El E2E contra TEST sigue SIN correrse —no hay credenciales—, queda en «No cubierto».)

# Reporte — Portal del socio: dos fallas del E2E contra TEST

- Fecha: 2026-12-07 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/portal-socio-e2e-test-fallas` (PR a `dev`, sin mergear)
- Peldaño de evidencia: front `TESTED` (typecheck, lint, 125 unit, 46 E2E simulado); E2E simulado `TESTED` (46 passed, Playwright, 1 worker, sin prueba visual: el cambio no toca estilos); E2E contra TEST `WRITTEN` + `--list` (no hay credenciales acá).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El portal valida teléfono (`^\+?\d{7,15}$`), correo ≤120 y rubro ≤60 antes de enviar | `yarn workspace @aportaya/portal-socios test:front` | PASS: 16 archivos, 125 tests |
| H1.S1.M2 | Un 400 `AP-VAL-0x` sin `detalle.campo`, con UN solo campo cambiado, se pinta en ese campo; con dos, queda el error general | idem | PASS (3 specs nuevos en `vista-de-perfil.spec.ts`) |
| H1.S1.M3 | El E2E de TEST espera `aria-invalid` + mensaje + 0 PATCH + valor conservado | `npx playwright test --list -c playwright.test-env.config.ts` | lista 15 pruebas; `typecheck` exit 0 |
| H2.S1.M1 | El E2E de retiro lee el contrato (GET billetera) y afirma menú con/sin «Retirar» según `retirosHabilitados` | idem | idem |
| H2.S1.M2 | Token de sesión vía `waitForResponse` + `.json()` encadenado; falla fuerte si no llega | idem | idem |
| H3.S1.M1 | Regresión E2E del portal contra el backend simulado (parte simulado) | `yarn workspace @aportaya/portal-socios test:e2e --workers=1 --trace=off` | PASS: `46 passed (2.6m)`, exit 0 — `evidencia/01-e2e-simulado-crudo.txt` |

Evidencia: `typecheck` exit 0; `lint` «TODO OK» exit 0; `test:front` 16 files / 125 tests passed; `playwright test` (simulado) 46 passed.

## A medias
Ninguno. (H3.S1.M1 cerrado en su alcance simulado; lo de TEST va en «No cubierto».)

## Pendiente
Ninguno.

## No cubierto
- Consola y red del navegador no se inspeccionaron aparte de lo que ya aserta la suite; sin capturas visuales nuevas (sin cambio de estilos).
- Corrida hecha en Linux/Chromium 1243 preinstalado, un solo navegador.
- Ninguna prueba contra TEST real (sin credenciales). En especial: el servidor ya no recibe el teléfono "12" (lo frena el cliente), así que el E2E de TEST ya no ejercita el 400 del servidor en perfil; ese camino (AP-VAL-02 → campo) queda cubierto solo por spec con respuesta simulada.
- Rama `retirosHabilitados=true` del test de retiro: no ejercitada (TEST casi seguro tiene false).
- La carrera del token: el cambio elimina el manejador suelto, pero no se reprodujo antes/después (sin TEST).

## Desvíos del plan
Para correr typecheck/test se generaron localmente (git-ignorados) `clientes/angular/{identidad,publicidad,nucleo-financiero}` con gradle y `@aportaya/tokens` build.

## Riesgos residuales
- El atributo «un solo campo cambiado» es una heurística de cliente; un AP-VAL de un campo no cambiado no ocurre porque el PATCH solo envía lo cambiado.
- La verdadera solución (detalle.campo desde el manejador común) queda como deuda de backend: afectaría el contrato de errores de todos los servicios (regla 96.4).

## Decisiones y ambigüedades
- Decisión (00.1.4): ningún servicio emite `detalle.campo` para validación de esquema (`ManejadorGlobalDeErrores:183-236` → AP-VAL-01 con mapa / AP-VAL-02 sin detalle); `publicidad.yaml` no lo declara. Se eligió el arreglo en el portal; no se tocó ningún contrato.
- FALLA 2 = TEST_BUG: `retirosHabilitados` es bandera de entorno, default false (`application.yml:102`, `docker-compose.coolify.yml:799`, `nucleo-financiero.yaml:2395`); el seed 22 no la toca. No se cambió ninguna bandera ni se movió dinero (regla 91).
- Confirmar con el orquestador el valor real de `SOCIOS_RETIROS_HABILITADOS` en TEST.
