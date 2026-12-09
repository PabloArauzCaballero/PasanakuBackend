# Plan — EJEC-15 · el portal (backoffice) migra sus aprobaciones de dinero al step-up v2 (B-59)

- Fecha: 2026-12-02 · Repos afectados: PasanakuBackend (solo `apps/backoffice`; clientes generados por Gradle, sin commitear)
- Rama: `claude/mvp-ejec15-portal-stepup-v2` (desde `origin/claude/nice-mayer-29szbv` @58aba890; relevo e: merge `--no-ff` de nice-mayer `8a1a6ba4f` → `393c64bc7`, trae EJEC-13 identidad 1.1.0 y EJEC-14 garantia 1.3.1) · Predecesor: B-59 del
  INVENTARIO de `docs/trabajo/2026-12-01-mvp-ciclo-central/`
- Resultado observable: una operadora con `RETIRO_APROBAR` que aprueba o rechaza un retiro en el portal escribe su código
  TOTP en la misma pantalla; el portal pide a identidad un desafío **atado** (`audiencia` + `acto` + `recurso` + `monto` +
  `moneda`, contrato step-up v2 de EJEC-13, `identidad.yaml` 1.1.0) y manda la evidencia como `evidenciaMfa`
  (`nucleo-financiero.yaml` 1.6.0/1.7.0 de EJEC-10). Lo mismo para autorizar una entrega y emitir la orden de desembolso.
- Kill-test: en la prueba de la pantalla de retiro, la petición `POST /sesiones/desafios` no lleva `acto=APROBAR_RETIRO`,
  `recurso=<orden>` y `monto` = el monto que el servidor dijo para esa orden → no está hecho.

## Alcance
- IN: `apps/backoffice/src/app/rutas/sistemas/dominio/paso-de-seguridad*.ts` (step-up v2), los 12 usos de `ap-dialogo-de-acto` (sistemas y cumplimiento/participantes), `rutas/cumplimiento/cuentas-destino` (P-25, nuevo), retiros (`rutas/operacion/retiros`),
  mesa de entrega (`rutas/operacion/entregas`), pruebas del backoffice, este PLAN/REPORTE/evidencia.
- OUT: `servicios/*`, `apps/movil`, `sql/`, `contratos` y `openapi/*.yaml` (otras sesiones); los 19 actos de gobierno de
  identidad que ya usan `ap-dialogo-de-acto` (migración aparte, ver Pendiente); ramas dev/test/main/nice-mayer.
- Ambigüedades registradas (supuesto tomado → a quién confirmar):
  - A1. Los contratos v2 (EJEC-13 `identidad.yaml` 1.1.0; EJEC-10 `nucleo-financiero.yaml` 1.7.0 y `entregas.yaml` 2.5+)
    **no están integrados** en nice-mayer: el cliente generado de esta rama todavía es v1. Supuesto: se tipa con el tipo
    GENERADO (`EntradaDesafioDeStepUp`, `EntradaAprobacionRetiro`) **extendido** por un tipo-espejo declarado del contrato v2
    (`ContratoV2Pendiente`), que desaparece al integrar; las pruebas corren contra un doble HTTP en tres niveles (regla 65).
    → coordinadora (integración EJEC-10/13).
  - A2. `monto` de la atadura del retiro = `montoSolicitado` de la orden leída del servidor (nucleo 1.7.0: «`monto`/`moneda`
    (lo solicitado)»), nunca el neto ni el estado de navegación. → EJEC-10.
  - A3. Desplegar este portal antes de integrar EJEC-10 rompe la aprobación (el núcleo de nice-mayer rechaza
    `evidenciaMfa` con 400 por campo no declarado). Orden de despliegue: EJEC-13 + EJEC-10 primero, luego el portal. → Pablo.
  - A4. P-25 (verificación de cuenta por operador) no tiene contrato publicado: solo el plan de EJEC-10 H14.S3.M4
    (`POST /cuentas-bancarias/{cuentaId}/verificacion-operador`, acto `VERIFICAR_CUENTA_DESTINO` sin monto, permiso
    `VERIFICACION_RESOLVER`). El acto no está en el enum de `identidad.yaml` 1.1.0. → EJEC-10 / EJEC-13.
  - A5. P-12 (EJEC-14, `garantia.yaml` 1.3.1) **no exige step-up** (deuda R14-03 de EJEC-14) y no publica lectura del
    expediente: falta contrato, no decisión de negocio (B6 de REV-15). → coordinadora / EJEC-14.

## H1 — Step-up v2 en el portal
**CA:** Dado un acto de dinero con su atadura, cuando la operadora confirma con su código, entonces el desafío lleva
`proposito=ADMIN` + los cinco campos tal cual y la evidencia devuelta es la que viaja en la operación.
**DoD:** `yarn workspace @aportaya/backoffice test:front` con el spec del step-up v2 en verde (tres niveles).
**Estado:** HECHO; desde el relevo e tipado con el cliente REAL de identidad 1.1.0 (H6.S1.M1); el servicio corriendo no se ejercitó

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `paso-de-seguridad-v2.ts`: atadura validada localmente (monto `^\d{1,12}\.\d{2}$`, acto↔audiencia, recurso uuid) y `obtenerEvidenciaAtada` | spec verde en 3 niveles: correcto (cuerpo exacto), límite (monto `999999999999.99` y `0.01`; desafío vencido AP-CU04-08 → campo código), inválido (monto `1.5`, acto de otra audiencia → sin red; 422 AP-CU04-12, 401, 403 → error) | `ng test --include=src/app/rutas/sistemas/dominio/paso-de-seguridad-v2.spec.ts` | HECHO (`evidencia/h1-paso-de-seguridad-v2.txt`, 16/16, contra doble) |

## H2 — Retiro (CU-11) con step-up v2
**CA:** Dada una orden en revisión leída del servidor, cuando la operadora la autoriza o rechaza con su código, entonces el
desafío va atado a `APROBAR_RETIRO`/`RECHAZAR_RETIRO` + la orden + su monto solicitado, la aprobación lleva
`evidenciaMfa`, el botón queda bloqueado durante el envío, y un rechazo del código (AP-CU11-07/02, AP-CU04-*) se muestra
en el campo del código sin perder desenlace ni motivo.
**DoD:** specs de la pantalla de retiro (incluidos los existentes) y a11y en verde.
**Estado:** HECHO contra doble (falta integración real con EJEC-10/13)

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Dominio: `crearAprobarRetiro` lleva `evidenciaMfa`; `ataduraDeRetiro(orden, desenlace)`; errores AP-CU11-02/07 al campo código | spec de dominio verde | `ng test --include=src/app/rutas/operacion/retiros/**/*.spec.ts` | HECHO (`evidencia/h2-dominio-retiro.txt`, 10/10, contra contrato-espejo) |
| H2.S1.M2 | Pantalla: campo TOTP (`ap-campo-otp`), evidencia atada antes de aprobar, sin doble envío, evidencia conservada si no hubo respuesta | specs de pantalla y a11y verdes | ídem + `test:a11y` | HECHO (`evidencia/h2-pantalla-retiro.txt` 45/45 incl. a11y; `h2-typecheck-lint.txt` exit 0) |

## H3 — Mesa de entrega (CU-22 autorizar, CU-28 emitir) con step-up v2
**CA:** Dada una entrega cuyo neto se leyó del servidor (`consultarEntrega`, EJEC-10), cuando se autoriza o se emite la
orden con el código, entonces el desafío va atado a `AUTORIZAR_ENTREGA`/`EMITIR_DESEMBOLSO` + la entrega + el monto, y
la operación lleva `evidenciaMfa`.
**DoD:** specs de los pasos autorización y orden en verde contra el doble de `consultarEntrega`.
**Estado:** HECHO contra doble (falta integración real con EJEC-10/13)

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Dominio de la mesa: `consultarEntrega` (doble declarado) + `autorizar`/`emitir` con `evidenciaMfa` | spec verde 3 niveles | `ng test --include=src/app/rutas/operacion/entregas/dominio/firma-de-mesa.spec.ts` | HECHO (`evidencia/h3-dominio-mesa.txt`, 14/14, contra doble) |
| H3.S1.M2 | Pasos autorización y orden: campo TOTP + atadura + errores AP-CU22-13/14, AP-CU28-10/11 al campo | specs verdes | `ng test --include='src/app/rutas/operacion/entregas/**/*.spec.ts'` | HECHO (`evidencia/h3-pasos-mesa.txt` 37/37 incl. a11y; `h3-typecheck-lint.txt` exit 0) |

## H4 — Gates del backoffice
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Typecheck + lint | exit 0 | `yarn workspace @aportaya/backoffice typecheck && yarn workspace @aportaya/backoffice lint` | HECHO (`evidencia/h4-typecheck-lint-final.txt`) |
| H4.S1.M2 | Suite unitaria y a11y del backoffice | sin rojos nuevos respecto de la línea base | `yarn workspace @aportaya/backoffice test:front` · `test:a11y` | HECHO (`evidencia/h4-test-front.txt` 1507/1507, `h4-test-a11y.txt` 102/102; tras el rótulo, `h5-unitarias-tocadas.txt` 179/179) |
| H4.S2.M1 | (agregada) Prueba visual + E2E dirigido: retiro y mesa con firma v2, red y consola vigiladas, capturas 390/768/1440 × claro/oscuro | E2E verde y capturas inspeccionadas | `yarn playwright test e2e/mesa-de-entrega.e2e.ts e2e/retiro-aprobacion.e2e.ts --trace off` | HECHO (`evidencia/h5-e2e-retiro-y-mesa.txt` 9/9; `capturas-b59-retiro/` 42, `capturas-b59-mesa/` 66) |

## H5 — Lo que B-59 pide y esta sesión no pudo cerrar (agregado al plan, regla 20.6.6)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | P-25 dominio: `verificarCuentaPorOperador` (entregas 2.9.1 de EJEC-10, sin integrar) firmado con step-up v2 `VERIFICAR_CUENTA_DESTINO` (aud `aportaya-entregas`, recurso = cuenta, SIN monto) e `Idempotency-Key`; errores AP-CU18-* a su campo | spec 3 niveles verde: correcto (cuerpo exacto del desafío y de la decisión), límite (motivo de 10 y 300, reintento 200 `esNueva=false`), inválido (motivo 9, cuenta no uuid → sin red; 422 AP-CU18-09 → código; 403 AP-CU18-15; 409 AP-CU18-16) | `ng test --include=src/app/rutas/cumplimiento/cuentas-destino/dominio/*.spec.ts` | HECHO **contra DOBLE** (`evidencia/h5-m1-p25-dominio.txt`: 17/17 + step-up 28/28, typecheck EXIT=0) — contrato leído de `origin/claude/mvp-ejec10-entregas-stepup` @`fcdf80a84` (entregas 2.9.1) + acto `VERIFICAR_CUENTA_DESTINO` que identidad 1.1.0 integrada todavía no tiene en el enum (EJEC-13): pendiente verificar contra los reales |
| H5.S1.M5 | P-25 pantalla `cumplimiento/cuentas-destino` (permiso `VERIFICACION_RESOLVER`, que abre la sección Cumplimiento según `nucleo/secciones.ts`; desvío: el plan decía `operacion/`): cuenta, decisión, motivo, código; sin doble envío; errores al campo | specs de pantalla y a11y verdes | `ng test --include='src/app/rutas/cumplimiento/cuentas-destino/**/*.spec.ts'` | HECHO **contra doble** (`evidencia/h5-m5-p25-pantalla.txt`: 28/28 incl. a11y; cumplimiento+núcleo 622/622; typecheck/lint EXIT=0). Corregido en el camino un PRODUCT_BUG propio: la validación marcaba solo el primer campo |
| H5.S1.M6 | P-25 E2E dirigido + prueba visual (390/768/1440 × claro/oscuro, red y consola vigiladas) | E2E verde y capturas inspeccionadas | `yarn playwright test e2e/verificacion-cuenta-destino.e2e.ts --trace off` | HECHO **contra doble** (`evidencia/h5-m6-p25-e2e-visual.txt`: 3/3 con red y consola vigiladas; `capturas-b59-cuenta-destino/` 42, inspeccionadas; 3 defectos visuales propios corregidos y re-capturados) |
| H5.S1.M2 | P-12: resolución de descargos por CUMPLIMIENTO desde el backoffice | Cumplimiento resuelve un descargo presentado | spec de pantalla | HECHO por H8 (garantia 1.6.0 publica la lectura; pantalla en `cumplimiento/descargos`); queda R14-03 abierta. Antes: BLOQUEADO · falta CONTRATO (B6 de REV-15): `garantia.yaml` 1.3.1 integrado publica `POST /incumplimientos/{id}/descargo/resolucion` pero **ninguna lectura** (`GET`) del expediente ni del descargo (`IncumplimientosController.java` sin `@GetMapping`); resolver sin leer el argumento y la evidencia decide a ciegas (91.4) e inventar el GET viola 00.1.3. Además deuda R14-03 de EJEC-14 (la resolución no exige step-up v2; no hay acto en `identidad.yaml` 1.2.0). Regla 65: lo que falta es un contrato que todavía no existe ni en borrador (no hay qué simular sin inventarlo); lo destraba EJEC-14 publicando el GET del expediente con su descargo y cerrando R14-03 → coordinadora |
| H5.S1.M3 | Actos de gobierno, dominio: `AtaduraDeGobierno` (aud `aportaya-identidad`, acto del enum real 1.1.0, recurso uuid salvo las altas, sin monto) en `paso-de-seguridad-v2` | spec 3 niveles verde: correcto (cuerpo exacto con y sin recurso), límite (alta sin recurso; recurso en mayúsculas → minúsculas), inválido (alta con recurso, acto con recurso sin recurso, acto de dinero como gobierno → sin red; 422 AP-CU04-12) | `ng test --include='src/app/rutas/sistemas/dominio/paso-de-seguridad-v2*.spec.ts'` | HECHO (`evidencia/h5-m3-gobierno-dominio.txt`, 28/28; contrato REAL identidad 1.1.0, servidor representado por `HttpTestingController`) |
| H5.S1.M4 | Los 12 usos de `ap-dialogo-de-acto` (19 actos) pasan su `atadura` y el diálogo abre el desafío v2 | cada acto abre el desafío con su acto y su recurso | `ng test --include='src/app/rutas/sistemas/**/*.spec.ts' --include='src/app/rutas/cumplimiento/**/*.spec.ts'` | HECHO (`evidencia/h5-m4-gobierno-dialogo.txt`: 471/471 incl. a11y, typecheck y lint EXIT=0). 18 de los 19 actos tienen pantalla; `APROBAR_RECUPERACION` no tiene pantalla en el portal. Prueba visual SKIP: el diálogo no cambia de forma |

## H6 — Integración del cliente real (agregado al plan, regla 20.6.6)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H6.S1.M1 | Al integrar EJEC-13 (merge de nice-mayer `8a1a6ba4f`), el cliente generado de identidad trae los campos v2: se borra el espejo `ContratoV2Pendiente` y el cuerpo usa los enums generados | typecheck exit 0 y spec del step-up v2 verde | `yarn typecheck` · `ng test --include=src/app/rutas/sistemas/dominio/paso-de-seguridad-v2.spec.ts` | HECHO (`evidencia/h6-cliente-real-identidad.txt`: typecheck EXIT=0, 16/16) |

## H7 — Relevo f: correcciones de REV-15 (FAIL @51ae83386) e integración de nice-mayer (agregado al plan, regla 20.6.6)
**CA:** Dada la rama sincronizada con nice-mayer, cuando se corren `yarn lint`, `yarn test:front`, los E2E del portal y
`ci_pasos.sh`, entonces todo está en verde; la mesa de entrega, tras un rechazo de la firma, vuelve a leer la entrega y
muestra el neto vigente antes de pedir otra firma; P-25 firma un acto que está en el enum REAL de identidad 1.2.0.
**DoD:** salidas pegadas en `evidencia/h7-*.txt`; capturas de lo que cambie (390/768/1440 × claro/oscuro) inspeccionadas.
**Estado:** HECHO contra dobles de entregas/núcleo (EJEC-10 sin integrar); identidad 1.2.0 real en el cliente generado

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H7.S1.M1 | Merge `--no-ff` de `origin/claude/nice-mayer-29szbv`; en `docs/trabajo/2026-12-01-mvp-ciclo-central/*` gana nice-mayer | merge sin conflictos abiertos, typecheck exit 0 | `git merge --no-ff origin/claude/nice-mayer-29szbv` · `yarn typecheck` | HECHO (merge `21c4a9f8a` sin conflictos; `docs/trabajo/2026-12-01-mvp-ciclo-central/` idéntico a nice-mayer: `git diff --stat` vacío; typecheck EXIT=0 en `evidencia/h7-m2-identidad-120.txt`) |
| H7.S1.M2 | B2: cliente de identidad 1.2.0 regenerado con el generador oficial; `VERIFICAR_CUENTA_DESTINO` pasa de `ACTOS_PENDIENTES_DE_IDENTIDAD` a la tabla real | el enum generado trae el acto; spec step-up v2 + P-25 verdes | `./gradlew generateOpenApiClients` · `ng test --include` step-up v2 y cuentas-destino | HECHO (`evidencia/h7-m2-identidad-120.txt`: cliente regenerado trae `VerificarCuentaDestino`; `ACTOS_DE_DINERO_SIN_MONTO` tipado con `satisfies` contra el enum generado, typecheck EXIT=0; 56/56). Entregas sigue en 2.2.0 en nice-mayer: P-25 sigue contra doble de entregas |
| H7.S1.M3 | A1: `nucleo/menu.ts` ≤ 200 líneas sin cambiar el menú (lateral fijo, todas con ícono, sin «Inicio») | `menu.spec` verde sin tocar sus aserciones; `yarn lint` del backoffice «todo OK» | `ng test --include=src/app/nucleo/menu*.spec.ts` · `yarn workspace @aportaya/backoffice lint` — evidencia: `evidencia/h7-m3-menu-lint.txt`: `menu.ts` 171 + `menu-cumplimiento.ts` 44; `JSON.stringify(MENU)` idéntico antes/después; menú+matriz+layout 205/205; `yarn lint` todo OK; typecheck EXIT=0 | HECHO |
| H7.S1.M4 | M1: tras un rechazo firmado, la mesa invalida la consulta, vuelve a leer la entrega y muestra el neto vigente antes de pedir otra firma | test que reproduce el bucle (neto cambiado en el servidor → 2.º GET y el neto nuevo en la confirmación y en la atadura) en verde; antes del fix en rojo | `ng test --include='src/app/rutas/operacion/entregas/**/*.spec.ts'` — evidencia: `evidencia/h7-m4-mesa-relee.txt` (spec de regresión en ROJO antes del fix, 0 GET tras el rechazo; verde después; mesa 40/40; typecheck EXIT=0; lint OK). Prueba visual del aviso nuevo: en H7.S2.M1 | HECHO |
| H7.S1.M5 | B1: retiro y mesa bloquean desenlace/motivo/entrega mientras hay evidencia pendiente (como P-25) | spec: con evidencia pendiente los controles están deshabilitados | `ng test --include` retiros y entregas — evidencia: `evidencia/h7-m5-b1.txt`: specs nuevos en ROJO sin el fix, verdes con él; retiros+mesa 88/88; typecheck EXIT=0; lint todo OK | HECHO |
| H7.S1.M6 | B3: AP-CU04-12 (atadura distinta) no se manda al campo del código sino a un aviso que no culpa al código | spec de `envio-de-mesa` verde | `ng test --include=src/app/rutas/operacion/entregas/dominio/*.spec.ts` | HECHO (`evidencia/h7-m6-b3.txt`: aviso con texto que no culpa al código, sin error en el campo, relee la entrega; mesa 41/41) |
| H7.S1.M7 | B4: `paso-orden` deja de exigir `saldoRetenido` (deprecated e ignorado desde entregas 2.3.0) | spec: se emite sin la casilla | `ng test --include='src/app/rutas/operacion/entregas/**/*.spec.ts'` | HECHO (`evidencia/h7-m7-b4.txt`: sin casilla ni campo en el cuerpo, `Omit<…, saldoRetenido>`; typecheck EXIT=0; mesa 41/41). E2E en H7.S2.M1 |
| H7.S1.M8 | B5: dobles citan entregas 2.10.0 / núcleo 1.8.0 y el fixture `vista()` completa los `required` de `VistaDeEntrega` | specs de la mesa verdes | ídem | HECHO (`evidencia/h7-m8-b5.txt`: fixture con los 16 `required` y estado del enum (`LISTA_PARA_ENTREGA`, antes `LIQUIDADA` fuera de contrato); citas actualizadas en 14 archivos; operación+cuentas-destino 254/254) |
| H7.S1.M9 | B6: rótulo de P-12 corregido (falta contrato de lectura del expediente en garantía + R14-03), no `DECISION_REQUIRED` | PLAN y REPORTE con el rótulo nuevo | revisión del texto | HECHO (PLAN H5.S1.M2 y A5, REPORTE §Pendiente: «BLOQUEADO · falta contrato de lectura del expediente en garantía + R14-03», sin `DECISION_REQUIRED`) |
| H7.S2.M1 | Gates: `yarn lint`, `yarn test:front` (serie), E2E del portal, `ci_pasos.sh` 15/15, prueba visual de lo que cambió | todo verde; capturas mirada | comandos en `evidencia/h7-gates.txt` — evidencia: `evidencia/h7-gates.txt`: lint JS todo OK; test:front backoffice 1551/1551 + ui/web/tokens/simulado/dominio/tutoriales verdes; a11y 105/105; E2E portal 13/13; ci_pasos 15/15 «FALLOS: ninguno» (`h7-ci-pasos.txt`); capturas d11 y d3 inspeccionadas. Flutter/dart ausentes: ENVIRONMENT, fuera del diff | HECHO |

## H8 — P-12 extremo a extremo: lectura del expediente en garantía + pantalla de Cumplimiento (relevo g, 2026-12-07)
Destraba H5.S1.M2: el bloqueo era un contrato inexistente, y el contrato es de `garantia`, que esta rama puede escribir
(alcance del relevo: `servicios/garantia`, su contrato y artefactos, `apps/backoffice` rutas de cumplimiento, esta carpeta).
**Descubrimiento (regla 96.1):** en `origin/dev` (garantia 1.5.1) no hay ningún `GET` de expediente ni de descargo
(`grep "^    get:"` solo da `consultarRestriccion`); el modelo persiste lo necesario: `registro_incumplimiento`,
`historial_estado_incumplimiento` (estado corriente), `descargo_participante` (argumento, evidencias, estado, resolución) y
`evidencia_incumplimiento`. No se inventa ninguna columna. Garantía no tiene bitácora de lectura (a diferencia de
`nucleo-financiero`): se registra como deuda, no se inventa una tabla.
**CA:** Dado un expediente con descargo presentado, cuando un operador con `INCUMPLIMIENTO_RESOLVER` abre P-12, entonces ve la
lista de pendientes, el detalle con argumento y evidencia por referencia, y resuelve con motivo; sin el permiso, 403.
**DoD:** gates del encargo (gradle check de garantía, lint y ng test del backoffice, verificar_seguridad.py, verificar_boveda.py).
**Estado:** HECHO contra dobles en HTTP (servicio corriendo no ejercitado)

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H8.S1.M1 | Contrato `garantia.yaml` 1.6.0 (menor, aditivo): `GET /incumplimientos` (pendientes de resolución, paginado `pagina`/`limite`) y `GET /incumplimientos/{expedienteId}` (estado, plazos, descargo, evidencia por referencia); 401/403/404 documentados; sin datos del imputado | el spec compila y el servidor genera las interfaces | `./gradlew :servicios:garantia:generarServidorOpenApi` → EXIT 0 | HECHO (evidencia/h8-m1-m3-backend.txt) |
| H8.S1.M2 | Caso de uso de lectura + repositorio sobre las tablas existentes; el estado sale del historial; 404 igual para «no existe» y «no es tuyo» (RLS) | test de integración contra Postgres real: pendiente aparece, resuelto no, id inexistente 404 | `./gradlew :servicios:garantia:test --tests '*Lectura*'` | HECHO (evidencia/h8-m1-m3-backend.txt) |
| H8.S1.M3 | Controlador con `@Permiso("INCUMPLIMIENTO_RESOLVER")`; matriz negativa: sin token 401, rol insuficiente 403, id inexistente/ajeno 404, `limite` fuera de dominio 400 | test web con la matriz en verde | ídem | HECHO (evidencia/h8-m1-m3-backend.txt) |
| H8.S1.M4 | Artefactos regenerados sin diff ajeno: Postman, catálogo de operaciones/datos, ejemplos del simulado, cliente Dart si es versionado | `git diff --stat` solo con las dos operaciones nuevas | `python3 scripts/generar_postman.py` · `python3 scripts/generar_catalogo_operaciones.py` | HECHO (evidencia/h8-m4-artefactos.txt) |
| H8.S1.M5 | Backoffice, dominio: servicio HTTP de P-12 (lista, detalle, resolver) tipado con el contrato; errores AP-CU25-* al campo | spec 3 niveles: correcto, límite (motivo de 400), inválido (422 al campo, 403, 404) | `ng test --include='src/app/rutas/cumplimiento/descargos/dominio/*.spec.ts'` | HECHO (evidencia/h8-m5-dominio.txt) |
| H8.S1.M6 | Backoffice, pantalla `cumplimiento/descargos`: lista + detalle + resolver; cuatro estados, sin doble envío, menú lateral fijo con ícono (sin «Inicio»), ≤ 200 líneas por archivo | specs y a11y verdes; `menu.spec` verde | `ng test --include='src/app/rutas/cumplimiento/descargos/**/*.spec.ts'` · `yarn lint` | HECHO (evidencia/h8-m6-pantalla.txt y evidencia/h8-m7-e2e-visual.txt) |
| H8.S1.M7 | Gates: gradle check de garantía, lint, verificar_seguridad.py, verificar_boveda.py; REPORTE actualizado | todos en verde o BLOQUEADO con evidencia | comandos en `evidencia/h8-gates.txt` | HECHO (evidencia/h8-m7-gradle-check.txt, evidencia/h8-m7-gates.txt) |
| H8.S1.M8 | R14-03 (la resolución no exige step-up v2: no hay acto en `identidad.yaml`) NO se inventa: queda anotado como pendiente con a quién confirmar | PLAN y REPORTE lo listan en «Pendiente» y «Decisiones y ambigüedades» | revisión del texto | HECHO (anotado en REPORTE §Pendiente y §Decisiones; no se implementó) |

## Desvíos registrados
- Relevo f: el primer `git pull --rebase` tras el merge de nice-mayer intentó linealizar el merge (rebase prohibido); se abortó al instante (`git rebase --abort`), la rama remota quedó con el merge intacto (`186e5c579`). Desde ahí: `git fetch` y push solo si el remoto es ancestro; si no, `git pull --rebase=merges`.
- Relevo f · H7.S1.M7 (B4): la casilla `saldoRetenido` se retiró de la UI y del cuerpo; contra entregas 2.2.0 (integrado, donde es `required`) daría 400, igual que `evidenciaMfa` hoy: no agrega riesgo al orden de despliegue A3.
- Relevo e · H5.S1.M5: la pantalla de P-25 vive en `cumplimiento/cuentas-destino` (no en `operacion/`): `VERIFICACION_RESOLVER` abre Cumplimiento. En el menú lateral se agrupó con «Verificación de identidad» bajo «Verificaciones» para no pasar el tope de 8 pestañas (`menu.spec`).
- Relevo e · H5.S1.M3: se cambió la expectativa de una fila del spec viejo del step-up v2 (`CREAR_ROL` con monto: motivo `monto` en lugar de `acto`), porque los actos de gobierno pasaron a ser válidos; se agregó un acto desconocido para seguir cubriendo `acto`.
- Relevo e · H5.S1.M4: fixtures de 4 specs pasaron a uuid sintéticos (el contrato declara `format: uuid`) y el helper `verificarPasoDeSeguridad` exige ahora la atadura completa.
- H2.S1.M2: para cumplir el tope de 200 líneas del verificador se extrajo `sistemas/dominio/firma-atada.ts` (estado de la
  firma: código, error, evidencia pendiente, clasificación del fallo) y la molécula `sistemas/compartido/campo-de-firma.ts`;
  ambas se reusan en H3 (segundo uso real). El spec del retiro se partió en `.step-up.spec.ts` (se movió, no se borró,
  la prueba «respuesta perdida»).

## Fases que no aplican (regla 10)
- Fase 6 (prueba visual): aplica a la pantalla de retiro y a los pasos de la mesa; se intenta con Playwright contra el
  doble (`apps/backoffice/e2e`) si el tiempo alcanza; si no, se declara `VERIFIED_FUNCTIONAL_ONLY` / NO COMPROBADO.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Contratos v2 no integrados (A1) | No se puede probar contra servicios reales | Doble en tres niveles (regla 65): correcto, límite, inválido; se declara |
| Generación de clientes por Gradle lenta o sin red | Sin cliente no compila el portal | Anotar comando y error literal como NO COMPROBADO |
