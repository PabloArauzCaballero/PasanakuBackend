# Reporte — EJEC-15 · portal backoffice al step-up v2 (B-59)

> **AVANCE: 33 / 33 — 100,0 %** (`plan_status.py`; H5.S1.M2 y las 8 de H8 cerradas contra dobles en HTTP; el servicio corriendo no se ejercitó). Abierta: R14-03. 2026-12-08: el script contaba 29/33 porque 4 filas ya `HECHO` de H7 llevaban la frase «lint TODO OK» (salida del lint) dentro de otra columna; se reescribió el texto como «sin hallazgos». No se cambió ningún estado ni se corrió de nuevo ninguna prueba: la evidencia de esas filas es la de `evidencia/h7-*.txt`.

- Fecha: 2026-12-02 (relevo e: 2026-12-03) · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec15-portal-stepup-v2`
- Peldaño relevo f: correcciones de REV-15 `VERIFIED` **contra doble** (unit + E2E con red/consola vigiladas + capturas inspeccionadas), regresión del backoffice 1551/1551, E2E portal 13/13, ci_pasos 15/15. No `REGRESSION_VERIFIED` contra servicios integrados (EJEC-10 sin integrar).
- Peldaño de evidencia alcanzado (relevo e): actos de gobierno `TESTED` contra el contrato real de identidad 1.1.0 (sin servicio corriendo, sin E2E: el diálogo no cambia de forma); P-25, retiro y mesa `VERIFIED` **contra doble** (E2E con navegador, red y consola vigiladas, capturas 3 anchos × 2 temas inspeccionadas) sin integración real con EJEC-10. No es `REGRESSION_VERIFIED`: falta la corrida contra los servicios integrados.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `paso-de-seguridad-v2.ts`: el desafío se abre con `proposito=ADMIN` + `audiencia` (derivada del acto) + `acto` + `recurso` + `monto` + `moneda`; atadura fuera de contrato se rechaza sin red; AP-CU04-12 mapeado al campo del código | `yarn ng test --include=src/app/rutas/sistemas/dominio/paso-de-seguridad-v2.spec.ts --reporters=verbose` | PASS 16/16 **contra doble** (correcto ×2, límite ×5 incl. `999999999999.99` y desafío vencido AP-CU04-08, inválido ×9 incl. 422 AP-CU04-12, 401, 403) · `evidencia/h1-paso-de-seguridad-v2.txt` |
| H2.S1.M1 | Dominio CU-11: `ataduraDeRetiro` firma `APROBAR_RETIRO`/`RECHAZAR_RETIRO` + orden + **lo solicitado** (de la orden del servidor); `rechazoDeRetiro` manda AP-CU11-02/07 y AP-CU04-* al campo del código y AP-CU11-17 a un mensaje accionable; `evidenciaMfa` en la entrada | `yarn ng test --include=src/app/rutas/operacion/retiros/dominio/cu11-aprobacion-de-retiro.spec.ts --reporters=verbose` | PASS 10/10 contra contrato-espejo nucleo 1.7.0 · `evidencia/h2-dominio-retiro.txt` |
| H2.S1.M2 | Pantalla CU-11: campo de código (`ap-campo-de-firma` sobre `ap-campo-otp`), firma atada antes de aprobar, sin doble envío (un solo desafío en vuelo), evidencia reusada tras respuesta perdida (misma clave, sin otro desafío), rechazo del segundo factor al campo con código borrado y desenlace/motivo conservados, AP-CU11-17 como aviso | `yarn ng test --include='src/app/rutas/operacion/retiros/**/*.spec.ts' --reporters=verbose` · `yarn typecheck` · `yarn lint` | PASS 45/45 (6 archivos, incl. a11y axe) · typecheck y lint exit 0 · `evidencia/h2-pantalla-retiro.txt`, `evidencia/h2-typecheck-lint.txt` |
| H3.S1.M1 | Dominio de la mesa: `consultar` (`GET /entregas/{id}`, doble de entregas 2.5), `ConsultaDeEntrega` (cargando/hallada/404/503/error), `ataduraDeEntrega` (entrega + **neto**), `autorizar` con `{ evidenciaMfa }`, `EnvioDeMesa.enviarFirmado` (rechazos AP-CU22-13/14, AP-CU28-10/11, AP-CU04-* al código; AP-CU22-22/AP-CU28-14 como aviso) | `yarn ng test --include=src/app/rutas/operacion/entregas/dominio/firma-de-mesa.spec.ts --reporters=verbose` | PASS 14/14 contra doble · `evidencia/h3-dominio-mesa.txt` |
| H3.S1.M2 | Pasos de la mesa: autorizar y emitir traen la entrega del servidor (cuatro estados en `ap-entrega-a-firmar`, neto en el diálogo de confirmación), piden el código (`ap-campo-de-firma`) y firman atado a entrega + neto; el cuerpo de autorizar es `{ evidenciaMfa }` y el de emitir suma `evidenciaMfa`; AP-CU22-14 al código; 503 AP-CU22-20 no firma | `yarn ng test --include='src/app/rutas/operacion/entregas/**/*.spec.ts' --reporters=verbose` · `yarn typecheck` · `yarn lint` | PASS 37/37 (5 archivos, incl. a11y axe de la mesa) · typecheck y lint exit 0 · `evidencia/h3-pasos-mesa.txt`, `evidencia/h3-typecheck-lint.txt` |
| H4.S1.M1 | Typecheck y lint del backoffice | `yarn typecheck` · `yarn lint` | exit 0 / «TODO OK» · `evidencia/h4-typecheck-lint-final.txt` |
| H4.S1.M2 | Suite completa del backoffice | `yarn test:front` · `yarn test:a11y` | 1507/1507 y 102/102 · `evidencia/h4-test-front.txt`, `h4-test-a11y.txt`; tras el rótulo visible, 179/179 en las áreas tocadas (`h5-unitarias-tocadas.txt`) |
| H6.S1.M1 | Cliente generado de identidad 1.1.0 (real, EJEC-13 integrado) en lugar del espejo `ContratoV2Pendiente` | `yarn typecheck` · `yarn ng test --include=src/app/rutas/sistemas/dominio/paso-de-seguridad-v2.spec.ts` | EXIT=0 · PASS 16/16 · `evidencia/h6-cliente-real-identidad.txt` |
| H5.S1.M3 | Step-up v2 de los 19 actos de gobierno: `aud=aportaya-identidad`, sin monto, recurso salvo las 3 altas; atadura fuera de contrato rechazada sin red. Se ajustó una fila del spec viejo: `CREAR_ROL` con monto ahora se rechaza por `monto` (antes por `acto`); se agregó un acto desconocido para seguir cubriendo `acto` | `yarn ng test --include='src/app/rutas/sistemas/dominio/paso-de-seguridad-v2*.spec.ts' --reporters=verbose` | PASS 28/28 · `evidencia/h5-m3-gobierno-dominio.txt` |
| H5.S1.M4 | `ap-dialogo-de-acto` exige `atadura` y abre el desafío v2; sus 12 usos (18 actos con pantalla) firman su acto y su recurso (rol, solicitud, usuario, asignación, cuenta de servicio, expediente; sin recurso en las altas). Primera corrida: 13 rojos `TEST_BUG`/`DATA` (cuerpo v1 esperado; fixtures con ids no-uuid); corregidos sin debilitar: el helper ahora verifica la atadura completa | `yarn ng test --include='src/app/rutas/sistemas/**/*.spec.ts' --include='src/app/rutas/cumplimiento/**/*.spec.ts'` · `yarn typecheck` · `yarn lint` | PASS 471/471 · EXIT=0 · TODO OK · `evidencia/h5-m4-gobierno-dialogo.txt` |
| H5.S1.M1 | P-25 dominio **contra doble**: firma `VERIFICAR_CUENTA_DESTINO` (aud entregas, recurso = cuenta, sin monto) y `POST /cuentas-bancarias/{id}/verificacion-operador` con `{decision, motivo, evidenciaMfa}` e `Idempotency-Key`; entrada fuera de contrato detectada sin red; reintento sin respuesta reusa evidencia y clave (200 `esNueva=false`); AP-CU18-04/08/09/10/11/12/13/15/16 y AP-CU04-12 traducidos a su campo | `yarn ng test --include='src/app/rutas/cumplimiento/cuentas-destino/dominio/*.spec.ts' --include='src/app/rutas/sistemas/dominio/paso-de-seguridad-v2*.spec.ts'` | PASS 45/45 (17 P-25 + 28 step-up) **contra doble** · `evidencia/h5-m1-p25-dominio.txt` |
| H5.S1.M5 | P-25 pantalla `/cumplimiento/cuentas-destino` (guardia y pestaña con `VERIFICACION_RESOLVER`): cuenta, decisión, motivo, código; confirmación con lo que provoca; sin doble envío; sin respuesta conserva todo y reusa evidencia; AP-CU18-* a su campo sin texto crudo; aviso sin permiso. **Contra doble** | `yarn ng test --include='src/app/rutas/cumplimiento/cuentas-destino/**/*.spec.ts'` · regresión `cumplimiento/**` + `nucleo/**` · typecheck · lint | PASS 28/28 · 622/622 · EXIT=0 · `evidencia/h5-m5-p25-pantalla.txt` |
| H5.S1.M6 | P-25 E2E dirigido + prueba visual **contra doble**: verificar (con Escape que no registra), 503 → reintento con misma clave y evidencia → «ya estaba registrada», 422 AP-CU18-09 al código; 42 capturas (7 estados × 3 anchos × 2 temas) inspeccionadas; 3 defectos visuales propios corregidos | `PLAYWRIGHT_BROWSERS_PATH=/opt/pw-browsers CI=1 yarn playwright test e2e/verificacion-cuenta-destino.e2e.ts --trace off --retries 0` | 3/3 · `evidencia/h5-m6-p25-e2e-visual.txt`, `capturas-b59-cuenta-destino/` |
| H4.S2.M1 | E2E dirigido + prueba visual: retiro (falta código, confirmación con neto, registrada, evidencia rechazada) y mesa (confirmación con neto, orden emitida, evidencia rechazada, entrega no disponible) | `PLAYWRIGHT_BROWSERS_PATH=/opt/pw-browsers CI=1 yarn playwright test e2e/mesa-de-entrega.e2e.ts e2e/retiro-aprobacion.e2e.ts --trace off --retries 0` | 9/9 con `afirmarRed` (sin 4xx/5xx ni errores de consola no declarados) · `evidencia/h5-e2e-retiro-y-mesa.txt` · capturas inspeccionadas en `capturas-b59-retiro/` y `capturas-b59-mesa/` |
| H7.S1.M1 + M2 | Rama sincronizada con nice-mayer (merge `21c4a9f8a`, sin conflictos); identidad 1.2.0 regenerada con `generateOpenApiClients`: `VERIFICAR_CUENTA_DESTINO` pasa de doble a la tabla real (`ACTOS_DE_DINERO_SIN_MONTO`, tipado contra el enum generado) | `./gradlew generateOpenApiClients` · `yarn typecheck` · `yarn ng test --include=…paso-de-seguridad-v2*… --include=…cuentas-destino/**…` | EXIT=0 · EXIT=0 · 56/56 · `evidencia/h7-m2-identidad-120.txt` |
| H7.S1.M3 | A1 de REV-15: `nucleo/menu.ts` 207 → 171 líneas extrayendo la entrada Cumplimiento a `menu-cumplimiento.ts` (44); el menú es byte a byte el mismo (lateral fijo, todas con ícono, sin «Inicio») | spec temporal que vuelca `MENU` antes/después + `cmp` · `yarn ng test` menú/matriz/layout · `yarn lint` | MENU_IDENTICO · 205/205 · TODO OK · `evidencia/h7-m3-menu-lint.txt` |
| H7.S1.M4 | M1 de REV-15: tras un rechazo firmado de autorizar o emitir (no tras «sin respuesta», que reusa la evidencia), la mesa vuelve a leer la entrega (`ConsultaDeEntrega.releer`), muestra el neto vigente y, si cambió, un aviso con el neto anterior; la próxima confirmación y firma van sobre el neto nuevo. Spec de regresión reproduce el bucle (rojo antes del fix) | `yarn ng test --include=…/entregas/**/*.spec.ts` · typecheck · lint | ROJO antes → 40/40 · EXIT=0 · TODO OK · `evidencia/h7-m4-mesa-relee.txt` |
| H7.S1.M6 | B3 de REV-15: en la mesa, AP-CU04-12 (atadura distinta) ya no va al campo del código: es un aviso que dice que los datos pudieron cambiar, y dispara la relectura de M1 | `yarn ng test --include=…/entregas/**/*.spec.ts` | 41/41 · `evidencia/h7-m6-b3.txt` |
| H7.S1.M7 | B4 de REV-15: la orden de desembolso ya no exige ni manda `saldoRetenido` (deprecated e ignorado desde entregas 2.3.0; lo decide el servidor desde el fondeo). Tipo `Omit<EntradaOrdenDesembolso generada, saldoRetenido>` | `yarn typecheck` · `yarn ng test --include=…/entregas/**/*.spec.ts` | EXIT=0 · 41/41 · `evidencia/h7-m7-b4.txt` |
| H7.S1.M8 | B5 de REV-15: el doble `vista()` de la mesa (spec y E2E) es una `VistaDeEntrega` válida de entregas 2.10.0 (16 `required`, estado del enum, bruto − deducción = neto en centavos enteros); los dobles citan entregas 2.10.0, núcleo 1.8.0 e identidad 1.2.0 | `yarn typecheck` · `yarn ng test` operación + cuentas-destino | EXIT=0 · 254/254 · `evidencia/h7-m8-b5.txt` |
| H7.S1.M5 | B1 de REV-15: retiro (orden, desenlace, motivo) y mesa (entrega; proveedor, cuenta, glosa) se bloquean mientras hay evidencia pendiente de un envío sin respuesta, como P-25; un rechazo los libera | `yarn ng test` retiros + entregas · typecheck · lint | ROJO sin fix → 88/88 · EXIT=0 · TODO OK · `evidencia/h7-m5-b1.txt` |
| H7.S1.M9 | B6 de REV-15: P-12 rotulado como BLOQUEADO por falta de contrato (lectura del expediente/descargo en `garantia.yaml`) + deuda R14-03, no como decisión de negocio | `grep -c DECISION_REQUIRED REPORTE.md` · candado `blocker_gate` | 0 · este plan sin hallazgos |
| H7.S2.M1 | Gates del relevo f + prueba visual del aviso de neto cambiado (d11) y del formulario de orden sin casilla (d3) | `yarn lint` · `yarn test:front` · `test:a11y` · E2E portal · `ci_pasos.sh` | TODO OK (JS) · 1551/1551 · 105/105 · 13/13 · 15/15 · `evidencia/h7-gates.txt` |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H5.S1.M2 | BLOQUEADO (falta contrato, no decisión de negocio; B6 de REV-15) | P-12: `garantia.yaml` 1.3.1 integrado tiene `POST /incumplimientos/{id}/descargo/resolucion` pero **ninguna lectura** del expediente ni del descargo (sin `GET`, `IncumplimientosController.java` sin `@GetMapping`); resolver sin leerlo decide a ciegas (91.4) e inventar el GET viola 00.1.3. Más la deuda **R14-03** de EJEC-14 (la resolución no exige step-up v2; sin acto en identidad 1.2.0). Lo destraba EJEC-14: publicar el `GET` del expediente con su descargo y cerrar R14-03 → coordinadora. Con eso la pantalla reusa `ap-dialogo-de-acto` o `FirmaAtada` |

## Evidencia
- **Relevo f (2026-12-03):** `evidencia/h7-m2-identidad-120.txt`, `h7-m3-menu-lint.txt`, `h7-m4-mesa-relee.txt` (rojo antes del fix), `h7-m5-b1.txt` (rojo sin fix), `h7-m6-b3.txt`, `h7-m7-b4.txt`, `h7-m8-b5.txt`, `h7-gates.txt`, `h7-e2e-portal.txt`, `h7-ci-pasos.txt`; capturas `capturas-b59-mesa/d11-*` (6) y `d3-*` re-capturadas. Entorno: yarn 4.18.0 del registro npm en el scratchpad; `generateOpenApiClients` EXIT=0 (clientes Dart y ejemplos de simulado colaterales revertidos, fuera de alcance); Flutter/dart ausentes (ENVIRONMENT).
- **Relevo e (2026-12-03):** `evidencia/h6-cliente-real-identidad.txt`, `h5-m3-gobierno-dominio.txt`, `h5-m4-gobierno-dialogo.txt`,
  `h5-m1-p25-dominio.txt`, `h5-m5-p25-pantalla.txt`, `h5-m6-p25-e2e-visual.txt`, `capturas-b59-cuenta-destino/` (42) y
  `relevo-e-gates.txt`: `test:front` 1545/1545, `test:a11y` 105/105, E2E retiro+mesa+P-25 12/12, `ci_pasos.sh` 15/15 «FALLOS: ninguno».
- Entorno del relevo e: `repo.yarnpkg.com` bloqueado por el proxy (403); yarn 4.18.0 se tomó del registro npm
  (`npm pack @yarnpkg/cli-dist@4.18.0`) en el scratchpad. Se trabajó en un worktree (`/home/user/ej15`) porque el checkout
  original tenía `gradlew.bat` marcado como modificado por fin de línea. `generateOpenApiClients` y `simulado build` volvieron
  a tocar clientes Dart y ejemplos versionados: **no** se commitearon (fuera de alcance).
- `evidencia/h1-paso-de-seguridad-v2.txt` — salida verbose del spec del step-up v2.
- `evidencia/h2-dominio-retiro.txt` — salida verbose del dominio CU-11.
- `evidencia/h2-pantalla-retiro.txt` — los 6 specs de retiros (45 pruebas).
- `evidencia/h2-typecheck-lint.txt` — typecheck y lint del backoffice.
- `evidencia/h3-dominio-mesa.txt` — dominio de la firma de la mesa (14 pruebas).
- `evidencia/h3-pasos-mesa.txt` — los 5 specs de la mesa (37 pruebas).
- `evidencia/h3-typecheck-lint.txt` — typecheck y lint tras H3.
- `evidencia/h4-test-front.txt`, `h4-test-a11y.txt`, `h4-typecheck-lint-final.txt`, `h5-unitarias-tocadas.txt`, `h5-e2e-retiro-y-mesa.txt`.
- `evidencia/capturas-b59-retiro/` (r1, r1b falta el código, r2 confirmación, r2b registrada, r3, r4, r5 evidencia rechazada) y
  `evidencia/capturas-b59-mesa/` (d1–d10), cada una en 390/768/1440 × claro/oscuro. Inspeccionadas: r1b-1440-light,
  r5-390-dark, r2-768-light, d9-1440-dark, d10-390-light.
- Entorno: `packages/simulado/generado/` faltaba (ENOENT `erp.json`, clase `ENVIRONMENT`); `yarn workspace @aportaya/simulado build`
  lo generó y además tocó ejemplos versionados (`ejemplos/identidad/asignarRolesUsuarioInterno.json` y 4 nuevos de aportes),
  que se revirtieron por estar fuera de alcance.
- Clientes: `./gradlew generateOpenApiClients --no-parallel --no-build-cache` exit 0 (como el CI). Efecto colateral: modifica
  6 clientes Dart versionados (`clientes/dart/*`, +70 líneas); se restauraron con `git checkout -- clientes/dart` porque
  están fuera de alcance (anotado como deuda: los Dart commiteados no coinciden con su contrato).
- Tokens: `yarn workspace @aportaya/tokens build` (genera `tokens.css`, gitignored) necesario para compilar las pruebas.
- Entorno: `yarn install --immutable` exit 0 con `COREPACK_NPM_REGISTRY=https://registry.npmjs.org` (corepack no
  resuelve `repo.yarnpkg.com` desde la nube: `getaddrinfo ENOTFOUND repo.yarnpkg.com`).

## No cubierto
- Relevo f: la relectura tras rechazo (M1) y el bloqueo con evidencia pendiente (B1) se probaron contra dobles (HttpTestingController y `page.route`), no contra entregas/núcleo corriendo. Lint y test:front de Flutter no corridos (sin `dart`/`flutter`). E2E de gobierno (127 en REV-15) no re-corridos: el relevo f no tocó `ap-dialogo-de-acto` (solo la tabla de audiencias de `paso-de-seguridad-v2`, cubierta por 56/56 y test:front).
- **Integración real** con núcleo y entregas (EJEC-10 sin integrar): retiro, mesa y P-25 corren contra dobles (`page.route`,
  `HttpTestingController`). Pendiente: repetir `retiro-aprobacion.e2e.ts`, `mesa-de-entrega.e2e.ts` y
  `verificacion-cuenta-destino.e2e.ts` contra los servicios cuando EJEC-10 se integre.
- **P-25 contra identidad corriendo:** desde el relevo f el acto `VERIFICAR_CUENTA_DESTINO` es del enum REAL de identidad
  1.2.0 (cliente regenerado), pero no se ejercitó con identidad levantada; entregas sigue en 2.2.0 en nice-mayer (EJEC-10 sin integrar).
- **Actos de gobierno (H5.S1.M3/M4):** contrato REAL de identidad 1.1.0, pero probados con `HttpTestingController`, no con
  identidad corriendo; los E2E de sistemas/cumplimiento no se corrieron. `APROBAR_RECUPERACION` no tiene pantalla en el portal.
- La suite `e2e-real/` y el resto de los E2E del backoffice no se corrieron (solo los tres dirigidos).
- Smoke cross-browser: no corrido (solo chromium). Lector de pantalla: no probado (sí axe, teclado por Escape en el diálogo).
- `ANULAR_DESEMBOLSO`: el portal no tiene pantalla de anulación en esta rama; no se migró.
- El step-up v1 (`paso-de-seguridad.ts`, `obtenerEvidenciaDeStepUp`/`pasoDeSeguridad`) quedó sin usos de producción; no se
  borró (fuera de alcance; anotar para limpieza).

## Desvíos del plan
- H2.S1.M2: se extrajeron `firma-atada.ts` y `campo-de-firma.ts` (tope de 200 líneas del verificador; segundo uso real en H3) y el spec del retiro se partió en `.step-up.spec.ts` (se movió la prueba «respuesta perdida», no se borró ni se debilitó).
- Las pruebas preexistentes del retiro se adaptaron al requisito nuevo (B-59: sin código no hay firma): cada envío pasa por el desafío atado con aserción exacta del cuerpo; las aserciones de cuerpo se volvieron más estrictas (`toEqual` con `evidenciaMfa`).

## Riesgos residuales
- Relevo f · candado `blocker_gate` (regla 65): al cerrar marca 6 microtareas `EN CURSO` (H3.S1.M1–M6) de `docs/trabajo/2026-12-01-mvp-ciclo-central/PLAN.md`. Ese plan es de CIERRE-T1 (otra sesión) y llega por el merge de nice-mayer; la orden del relevo es que en ese directorio **gana nice-mayer**, así que no se edita desde esta rama. Las microtareas de este trabajo (EJEC-15) no tienen hallazgos del candado. Lo corrige la sesión dueña de ese plan → coordinadora.
- **Relevo e · orden de despliegue:** los actos de gobierno ya van con step-up v2 contra identidad 1.1.0 integrada (OK con
  nice-mayer). P-25 necesita EJEC-10 (operación) **y** EJEC-13 (acto en el enum) antes de servir en un entorno real: hasta
  entonces la pantalla `/cumplimiento/cuentas-destino` responde con el error traducido de identidad (no rompe nada más).
- Los fixtures de 4 specs pasaron a uuid: si otra rama agrega specs con ids no-uuid sobre `ap-dialogo-de-acto`, fallarán
  (correctamente: el contrato declara `format: uuid`).
- **Orden de despliegue (A3):** este portal manda `evidenciaMfa` y el desafío v2; contra el núcleo/entregas/identidad de
  nice-mayer (sin EJEC-10/13) la aprobación de retiros falla con 400 (campo no declarado) y `GET /entregas/{id}` no existe.
  Desplegar primero EJEC-13 + EJEC-10, después este portal.
- Los tipos-espejo (`ContratoV2Pendiente`, `VistaDeEntregaParaFirmar`, `evidenciaMfa` en las entradas) hay que borrarlos al
  integrar y regenerar el cliente; si el contrato final cambia un nombre, los dobles quedan desalineados.
- La captura `fullPage` con el diálogo abierto deja el final de la página sin velo (artefacto de la captura con capa fija,
  preexistente: ya ocurría en las capturas de EJEC-4).
- Los clientes Dart versionados (`clientes/dart/*`) no coinciden con lo que genera `generateOpenApiClients` hoy (+70 líneas en 6
  archivos): deuda fuera de alcance, no tocada.

## Decisiones y ambigüedades
- Relevo e: `ap-dialogo-de-acto` exige `atadura` (input requerido): un uso nuevo no compila sin decir qué firma. Recurso por
  acto según `ActoDeGobierno.java` y el id de la ruta de cada operación (p. ej. `ASIGNAR_ROL` firma sobre el usuario, no el rol).
- Relevo e: suspender/reactivar un usuario interno firma `ACTUALIZAR_USUARIO_INTERNO` (es un `PATCH` del usuario en el servidor).
- Relevo e: P-25 en Cumplimiento (no Operación) porque `VERIFICACION_RESOLVER` abre esa sección; en el menú se agrupó bajo
  «Verificaciones» (tope de 8 pestañas). Confirmar con Pablo la ubicación → coordinadora.
- Relevo e: P-25 trabaja con el identificador escrito: entregas 2.9.1 no publica un listado de cuentas por verificar. → EJEC-10.
- A1–A5 del PLAN (supuestos tomados y a quién confirmarlos).
- Monto de la atadura: retiro = **solicitado** (nucleo 1.7.0); autorizar/emitir = **neto** de la entrega (entregas 2.5.0, R10-03).
- Sin respuesta del servidor la evidencia se reusa (no se abre otro desafío) para que el reintento sea idéntico y la clave de
  idempotencia por contenido no duplique; un rechazo la descarta y pide código nuevo.
- `ANULAR_DESEMBOLSO` no se migró: el portal no tiene pantalla de anulación en esta rama.


## Relevo g (2026-12-07) · H5.S1.M2 / H8 · P-12 extremo a extremo
- Peldaño de evidencia: backend `TESTED` (Postgres 16 real + rol svc_garantia/RLS, webTest 66/66, integrationTest 129/129, `gradle check` verde); frontend `TESTED` + prueba visual contra DOBLE. Nada `VERIFIED` (servicio no arrancado ni llamado por gateway).
- Completado: garantia 1.6.0 (`GET /incumplimientos`, `GET /incumplimientos/{id}`, permiso `INCUMPLIMIENTO_RESOLVER`, 401/403/404/400 probados); artefactos regenerados sin diff ajeno; pantalla `cumplimiento/descargos` (lista, expediente, resolver; 4 estados, sin doble envío, errores al campo). Evidencia: `evidencia/h8-*.txt`, `capturas-p12-descargos/`.
- **Pendiente · R14-03**: la resolución no exige step-up v2 porque `identidad.yaml` no tiene acto para ella. No se inventó. Confirmar con la coordinadora/EJEC-14 si se crea un acto (p. ej. `RESOLVER_DESCARGO`, recurso = expediente, sin monto) y entonces la pantalla reusa `FirmaAtada`.
- No cubierto: servicio arrancado por HTTP/gateway; bitácora de lectura (90.2.7: garantía no tiene tabla de lectura; deuda registrada, no se creó una); estado vacío/error de la lista visto en capturas pero no las 60 una a una.
- Desvíos: `nucleo/secciones.ts` y `nucleo/menu-cumplimiento.ts` tocados (fuera de `rutas/cumplimiento`) porque el menú y la sección se definen ahí; agrupado «Bloqueos y descargos» porque agrupar con «Casos» rompía `menu.spec`. Los `*WebTest` se corren con `webTest`, no `test` (una primera corrida no ejercitó nada y se descartó).
- Ambigüedades: el monto se muestra como `monto moneda` (garantía fija BOB al leer `monto_involucrado`: moneda no persistida por columna) → confirmar con negocio. Cliente Angular de garantía se genera por Gradle (no versionado).
- Artifact de capturas: ninguno publicado. Las 60 capturas (3 viewports x 2 temas x 10 estados) se tomaron y 3 se inspeccionaron, pero no están versionadas ni adjuntas; la prueba visual es reproducible con `e2e/descargos-p12.e2e.ts`. Sin artifact enlazado, el cierre visual queda como `VERIFIED_FUNCTIONAL_ONLY` hasta que alguien las publique.
