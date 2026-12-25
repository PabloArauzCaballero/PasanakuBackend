# Plan — Portal del socio: dos fallas del E2E contra TEST

- Fecha: 2026-12-07 · Repos afectados: PasanakuBackend (`apps/portal-socios`) · Predecesor: `2026-12-07-portal-socios-e2e-test`
- Resultado observable: el E2E contra TEST (`test:e2e:test-env`) deja de fallar por (1) un teléfono inválido que no se pinta junto a su campo y (2) el menú sin «Retirar» con retiros deshabilitados.
- Kill-test: `perfil` con `telefonoContacto="12"` y el servidor devolviendo 400 AP-VAL-02 sin `detalle.campo` → el input sigue sin `aria-invalid` (vista-de-perfil.spec).

## Alcance
- IN: `apps/portal-socios/src/app/rutas/perfil/`, `src/app/nucleo/errores-de-campo.ts` (solo si hace falta), `e2e-test/**`.
- OUT: backend (ningún servicio cambia), contratos, flags de retiro, saldos/dinero (regla 91), TEST (sin credenciales: el orquestador corre el E2E).
- Hallazgos (descubrimiento):
  - `ManejadorGlobalDeErrores` (`plataforma/comun-web/.../ManejadorGlobalDeErrores.java:183-236`): `MethodArgumentNotValid` → AP-VAL-01 con mapa campo→mensaje; `ConstraintViolation`/`HandlerMethodValidation`/`HttpMessageNotReadable` → AP-VAL-02 SIN detalle. Ningún servicio pone `detalle.campo` en validación de esquema; solo errores de dominio (AP-CU146-01, `RutasDelExpedienteDeSocio:245`). `publicidad.yaml` declara el pattern `^\+?\d{7,15}$` (líneas 2877) pero no `detalle.campo` para AP-VAL-02. → decisión (regla 00.1.4): arreglo mínimo en el portal, sin tocar contrato.
  - `retirosHabilitados` es bandera de ENTORNO (`aportaya.socios.retiros.habilitados`, default false: `application.yml:102`, `docker-compose.coolify.yml:799`; contrato `nucleo-financiero.yaml:2395`). Seed 22 no la toca. El menú oculta «Retirar» (`socio-activo.ts:49`, CU-149). → TEST_BUG.
- Ambigüedad: si TEST tiene `SOCIOS_RETIROS_HABILITADOS=true`, el test cubre ambas ramas (menú con o sin Retirar según el contrato). Confirmar con el orquestador al correr.

## H1 — Un error de validación del servidor llega a su campo (PRODUCT_BUG)
**CA:** Dado el perfil en edición, cuando la persona escribe un teléfono que el contrato no admite, entonces el campo queda `aria-invalid` con su mensaje, sin enviar el PATCH y sin perder lo escrito; y si el servidor igual responde AP-VAL-02 con un solo campo cambiado, el error se pinta en ese campo.
**DoD:** `yarn workspace @aportaya/portal-socios typecheck`, `lint`, `test:front` en verde; spec nuevos PASS.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Validar en `guardar()` los pattern/largos del contrato (teléfono, correo ≤120, rubro ≤60) antes de enviar | teléfono "12" → `aria-invalid` + sin PATCH | spec `vista-de-perfil` → PASS | HECHO |
| H1.S1.M2 | AP-VAL-02/AP-VAL-01 sin campo con un único campo cambiado → ese campo | PATCH 400 AP-VAL-02 con un cambio → error en el campo | spec → PASS | HECHO |
| H1.S1.M3 | Ajustar el E2E de TEST (el rechazo ahora es del cliente; sin PATCH) sin debilitar | test lista y tipa | `playwright test --list -c playwright.test-env.config.ts` | HECHO |

## H2 — El E2E de retiro respeta CU-149 (TEST_BUG)
**CA:** Dado un socio con retiros deshabilitados, cuando entra al portal, entonces el contrato (GET billetera) dice `retirosHabilitados=false` y el menú no ofrece «Retirar»; con retiros habilitados, la pantalla resuelve su estado. En ambos casos el servidor rechaza un retiro sin saldo con 4xx+código y step-up.
**DoD:** typecheck + `--list` + E2E simulado existente verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | `irA` a Retirar solo si el contrato lo habilita; si no, afirmar GET billetera + menú sin link | rama deshabilitada afirma contrato+menú | typecheck + `--list` | HECHO |
| H2.S1.M2 | `iniciarSesion`: capturar el token con `waitForResponse` (sin carrera al leer el cuerpo) | sin `page.on('response')` async | typecheck + `--list` | HECHO |

## H3 — Cierre
| ID | Microtarea | DoD | Estado |
|---|---|---|---|
| H3.S1.M1 | Regresión: E2E simulado + REPORTE.md + PR a dev | `yarn workspace @aportaya/portal-socios test:e2e` | HECHO (parte simulado) — `yarn workspace @aportaya/portal-socios test:e2e --workers=1` → `46 passed (2.6m)`, exit 0 (`evidencia/01-e2e-simulado-crudo.txt`). El E2E contra TEST sigue sin correrse (sin credenciales; ver REPORTE) |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El E2E contra TEST no se corre acá | Peldaño máx. TESTED/RUNS | Declarado; lo corre el orquestador |
