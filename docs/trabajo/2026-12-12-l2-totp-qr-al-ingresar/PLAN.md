# Plan — L2 · TOTP con QR al ingresar y rotación desde «Mi perfil»

- Fecha: 2026-12-12 · Repos afectados: PasanakuBackend (identidad + backoffice) · Rama: `claude/l2-totp-qr-al-ingresar-20261212` · Base: `dev`
- Predecesor: F1.S3.M2 (enrolamiento TOTP del titular), GU-C (invitación con QR), D39 (login de operador por correo en TEST).
- Resultado observable: un operador que entra al backoffice **sin** un TOTP confirmado no llega a ninguna pantalla del
  shell: lo espera `/ingreso/autenticador`, que le muestra el QR y le pide el primer código; recién al confirmarlo
  sigue a donde iba. Un operador con TOTP puede ir a «Mi perfil → Autenticador» y cambiarlo, probando primero el
  código de su autenticador actual.
- Kill-test: con la sesión abierta de un operador cuyo `GET /sesion/factores/totp` dice `confirmado: false`, navegar a
  `/tablero` y ver el tablero (en vez del enrolamiento) demuestra que esto NO está hecho.

## Decisión del dueño (del pedido)

Un operador sin autenticador TOTP confirmado tiene que enrolarlo con QR en su primer ingreso y no puede seguir sin
confirmarlo. Además puede rotarlo desde «Mi perfil».

## Descubrimiento (hechos con ruta)

- `EnrolarTotp.iniciar` rechaza con AP-CU04-09 si ya hay TOTP confirmado (`aplicacion/EnrolarTotp.java:75`).
- `FactorTotpRepositorio.confirmar` activa y marca principal el factor, sin tocar otros (`infraestructura/FactorTotpRepositorio.java`).
- El enfriamiento de ADR-038 §5 ya existe: `AccesoRepositorio.factorReinscritoDesde` + `aportaya.acceso.recuperacion.enfriamiento-factor` (PT24H) en `CU04StepUp.java:173` → AP-CU04-11.
- `POST /sesion/factores/totp` y `/{factorId}/confirmacion` (`web/SesionController.java:122-146`), en `identidad.yaml` 2.3.0.
- El front de la invitación ya tiene `EnrolamientoTotp` (QR + semilla) y `@aportaya/ui/codigo-qr`, `@aportaya/ui/campo-otp`.
- No hay pantalla de perfil (`layout/menu-de-usuario.ts:13`). El shell se protege con `requiereSesion()` (`nucleo/permisos.ts`).
- E2E: Prism sirve los contratos (`@aportaya/simulado`, ejemplos en `packages/simulado/ejemplos/identidad/*.json`).

## Alcance

- IN: contrato y endpoints nuevos en identidad (estado del TOTP, rotación con step-up); confirmación que reemplaza al
  factor anterior; caso de uso `RotarTotp`; guardia y pantalla de enrolamiento obligatorio; pantalla «Mi perfil →
  Autenticador»; enlace «Mi perfil» en el menú de usuario; ruteo en `app.routes.ts`; ejemplos de Prism de las dos
  operaciones nuevas; pruebas unitarias, de integración y e2e.
- OUT: `EmisorDeInvitaciones.java`, `application.yml` de identidad, `docker-compose*` (L4); `rutas/sistemas/*`;
  `ActoDeGobierno` y el step-up v2 (no se agrega un acto nuevo); la app móvil; el reenrolamiento asistido a cuatro
  ojos de ADR-038 §5 (pérdida del teléfono, sigue por recuperación).
- Archivos compartidos que se tocan con cambio mínimo y declarado: `apps/backoffice/src/app/app.routes.ts` (canMatch
  del shell + 2 rutas), `apps/backoffice/src/app/layout/menu-de-usuario.ts` (entrada «Mi perfil»).

## Ambigüedades registradas

| # | Pregunta | Supuesto tomado | A quién confirmar |
|---|---|---|---|
| A1 | «re-enrolamiento con step-up»: ¿evidencia v2 atada (acto nuevo en `ActoDeGobierno`) o código del factor actual? | Step-up **en línea**: la rotación exige un código vigente del TOTP actual, con antirreuso (`marcarUso`). Es reautenticación del mismo factor en el momento; no agrega acto nuevo al enum compartido con otros carriles. | Pablo |
| A2 | ¿La rotación propia abre un enfriamiento nuevo? | No: ADR-038 §5 lo pide para el reenrolamiento **asistido** (sin el factor viejo). La rotación propia sí se **bloquea** mientras corre el enfriamiento de una reinscripción asistida (AP-CU04-11). Guardar el plazo de una rotación propia exige columna nueva (cambio de modelo). | Pablo |
| A3 | ¿Qué hace la guardia si no puede leer el estado (red caída)? | Falla cerrada: lleva a la pantalla de enrolamiento, que muestra el error y deja reintentar. | Pablo |

## H1 — Identidad: estado del TOTP y rotación con step-up

**CA:** Dado un operador con sesión, cuando consulta su TOTP, entonces sabe si está confirmado; dado uno con TOTP,
cuando presenta un código vigente del actual, entonces recibe una semilla nueva y, al confirmarla, el viejo deja de valer.
**DoD:** `./gradlew :servicios:identidad:test` en verde (pegar) · integración contra PostgreSQL real de la rotación · contrato actualizado.
**Estado:** HECHO

### H1.S1 — Contrato y casos de uso

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Contrato `identidad.yaml` 2.4.0: `GET /sesion/factores/totp` (`consultarFactorTotp`) y `POST /sesion/factores/totp/rotacion` (`iniciarRotacionTotp`) | Las dos operaciones generan su interfaz | `./gradlew :servicios:identidad:compileJava` exit 0 | HECHO (compileJava exit 0) |
| H1.S1.M2 | `EnrolarTotp.estado` + endpoint `consultarFactorTotp` | Sin TOTP → `confirmado:false`; con TOTP → `true` | `SesionControllerWebTest`/`RotacionTotpWebTest` en verde | HECHO (evidencia/H1S1M2-M5-web.txt) |
| H1.S1.M3 | Caso de uso `RotarTotp` (enfriamiento → factor actual → código vigente con antirreuso → pendiente nuevo) | Código malo → AP-CU04-04; sin TOTP → AP-CU04-06; enfriamiento → AP-CU04-11; bueno → semilla nueva | `RotarTotpTest` (unitario) en verde | HECHO (evidencia/H1S1M3-rotar-totp-unitario.txt) |
| H1.S1.M4 | Confirmar un pendiente desactiva el TOTP anterior en la misma transacción | Tras confirmar la rotación, solo el nuevo queda `activo` | `CU04RotacionTotpTest` (PostgreSQL real) en verde | HECHO (evidencia/H1S1M4-integracion-rol-real.txt) |
| H1.S1.M5 | Endpoint `iniciarRotacionTotp` (201, `no-store`) | Responde la semilla nueva; 422 con código del contrato | `RotacionTotpWebTest` en verde | HECHO (evidencia/H1S1M2-M5-web.txt) |

## H2 — Backoffice: enrolamiento obligatorio y «Mi perfil → Autenticador»

**CA:** Dado un operador sin TOTP, cuando entra, entonces ve el QR y no puede abrir el shell hasta confirmar; dado uno
con TOTP, cuando va a «Mi perfil → Autenticador», entonces puede rotarlo.
**DoD:** `yarn typecheck` · eslint de lo tocado · `ng test` de lo afectado · `verificar_frontend.py backoffice` · Playwright con capturas.
**Estado:** HECHO (contra Prism y dobles declarados; ver REPORTE «No cubierto»)

### H2.S1 — Dominio, guardia y pantalla obligatoria

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | `rutas/ingreso/autenticador/dominio/factor-totp.ts`: llamadas tipadas + `EstadoDelAutenticador` (señal cacheada) | Consulta una vez y recuerda la confirmación | `ng test --include` del spec en verde | HECHO (evidencia/H2-ng-test-dirigido.txt) |
| H2.S1.M2 | Guardia `requiereAutenticador()` y su enchufe en el shell (`app.routes.ts`) | Sin TOTP → `/ingreso/autenticador?volverA=`; con TOTP → monta | spec de la guardia en verde | HECHO (evidencia/H2-ng-test-dirigido.txt) |
| H2.S1.M3 | Pantalla `/ingreso/autenticador` (reusa `EnrolamientoTotp` + `ap-campo-otp`) con cargando/listo/error | Confirmar el código lleva a `volverA` | spec de la pantalla en verde | HECHO (evidencia/H2-ng-test-dirigido.txt) |

### H2.S2 — «Mi perfil → Autenticador»

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S2.M1 | Pantalla `/perfil/autenticador`: estado, código actual, QR nuevo, confirmación; errores al campo | Rotación completa con mensajes por código de error | spec de la pantalla en verde | HECHO (evidencia/H2-ng-test-dirigido.txt) |
| H2.S2.M2 | Entrada «Mi perfil» en el menú de usuario | El menú lleva a `/perfil/autenticador` | spec del menú en verde | HECHO (evidencia/H2-ng-test-dirigido.txt (shell-financiero.spec)) |

### H2.S3 — E2E y prueba visual

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S3.M1 | Ejemplos Prism de las dos operaciones nuevas (`confirmado: true` por omisión) | La suite e2e existente no cae al enrolamiento | `yarn workspace @aportaya/simulado test:front` | HECHO (evidencia/H2S3M1-simulado.txt) |
| H2.S3.M2 | `e2e/autenticador-obligatorio.e2e.ts` (doble declarado: `confirmado:false`) con captura del QR en 3 viewports y 2 temas | El tablero no monta hasta confirmar; capturas mirada | `playwright test autenticador` en verde | HECHO (evidencia/H2S3-playwright.txt) |
| H2.S3.M3 | `e2e/perfil-autenticador.e2e.ts` (rotación) | Rotación hasta la confirmación | `playwright test perfil-autenticador` en verde | HECHO (evidencia/H2S3-playwright.txt) |

## H3 — Cierre

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Gates completos + REPORTE.md + PR listo | Gates pegados | salidas en `evidencia/` | HECHO (REPORTE.md + evidencia/H3-*) |
| H3.S1.M2 | (agregada) Specs/e2e existentes al requisito nuevo: el menú suma «Mi perfil» (`shell-financiero.spec`, `shell.e2e`); la matriz `menu-y-guardias.spec` recibe un doble declarado del estado del TOTP | Las suites existentes en verde | `yarn test:front` 1652/1652 · `playwright test shell.e2e` 3 passed | HECHO (evidencia/H3-suite-front-y-regresion-e2e.txt) |
| H3.S1.M3 | (agregada) Las 2 operaciones nuevas sin `security: bearerAuth` (esquema que `identidad.yaml` no define: Prism respondía 401 siempre) | Prism responde 200/201 | `playwright test perfil-autenticador` passed | HECHO (evidencia/H2S3-playwright.txt) |
| H3.S1.M4 | (agregada) Criterios de la rotación en la bóveda de CU-04; catálogos de operaciones y Postman regenerados; SQL de prueba en bloques de texto | Gates de CI en verde | `verificar_criterios.py` «Sin divergencias» · `verificar_seguridad.py` TODO OK | HECHO (REPORTE.md §Evidencia) |

## Riesgos y bloqueos previstos

| Riesgo | Impacto | Mitigación |
|---|---|---|
| La guardia nueva desvía la suite e2e existente | Toda la suite cae al enrolamiento | Ejemplo Prism `confirmado: true` |
| Otros carriles tocan `app.routes.ts`/`menu-de-usuario.ts` | Conflicto de merge | Cambio mínimo, declarado |
| Fuerza bruta del código actual en la rotación | Cambio de factor con sesión robada | Antirreuso por paso; Kong no limita la ruta `identidad--sesion` (verificado): riesgo residual declarado en el REPORTE |
| La guardia es UX, no autorización (regla 95.6.1) | En TEST (D39) el servidor sigue aceptando al operador sin TOTP | Fuera de alcance: en producción lo impide R-SEG-10 (D39 apagado). Declarado |
