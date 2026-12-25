# Plan — EJEC-4: el portal admin cubre su parte del ciclo central del MVP

- Fecha: 2026-12-01 · Repos: PasanakuBackend · Rama: `claude/mvp-ejec4-portal-ciclo` (base `dev`) · Orquestadora: session_01979NUjuGtxGjtpR6w8PLXu
- Predecesores: `2026-12-01-gu-f5` (e2e real contra identidad), `2026-11-26-gu-c-cierre` (A-01 quedó A MEDIAS)
- Resultado observable: un operador de Tesorería, desde `/operacion/entregas` del backoffice, fondea el pozo de un turno, ve el
  detalle línea por línea en decimal exacto con su moneda, otra persona con `ENTREGA_AUTORIZAR` lo autoriza, y quien tiene
  `ENTREGA_EJECUTAR` emite la orden de desembolso, con confirmación, Idempotency-Key, botón bloqueado y errores traducidos.
  Además se recorren y capturan las pantallas del ciclo (KYC, organizador, admisiones, grupos, custodia, cierres, tablero).
- Kill-test: autorizar con un operador SIN `ENTREGA_AUTORIZAR` debe devolver 403 del servidor y la UI decirlo en castellano
  (no el JSON crudo); emitir dos veces el mismo envío no debe crear dos órdenes (mismo `ordenId`, `esNueva=false`).

## Alcance
- IN: `apps/backoffice/**`, `clientes/angular/**` (generados, gitignorados), `docs/trabajo/2026-12-01-ejec4-portal-ciclo/`.
- OUT: `servicios/**` (EJEC-1/2), `apps/movil/**` (EJEC-3), `packages/ui` (reuso, no se toca), `sql/**`, despliegue.
  Bugs de backend se registran con reproducción y se sigue contra un doble declarado (regla 65).

## Hechos del descubrimiento (con ruta)
- `entregas.yaml` (servicios/entregas/src/main/resources/openapi): `POST /entregas` (liquidar) **410 AP-CU22-10**,
  `POST /entregas/{id}/ejecucion` **410 AP-CU22-11** («la entrega queda ENTREGADA al acreditarse el desembolso»),
  `POST /desembolsos/{id}/respuesta` **410 AP-CU28-08**. Vigentes: `POST /entregas/pozo-completo` (`fondearPozo`,
  `ENTREGA_EJECUTAR`, Idempotency-Key), `POST /entregas/{id}/autorizacion` (`ENTREGA_AUTORIZAR`, sin cuerpo, sin clave),
  `POST /desembolsos` (`emitirOrdenDesembolso`, `ENTREGA_EJECUTAR`, Idempotency-Key), `GET /desembolsos`.
- **No existe `GET /entregas` ni `GET /entregas/{id}`**: no hay bandeja de entregas ni detalle de deducciones legible.
  El único detalle con importes es la salida del fondeo (`pozo`, `confirmado`, `cubiertoMutual`, `cubiertoEmpresa`=0,
  `pendiente`, estado `FONDEADO|CON_PENDIENTE`). `DeduccionEntrega` solo aparece en la entrada retirada de `liquidarEntrega`.
- Step-up: `EntregasController`/`DesembolsosController` no lo exigen (solo `@Permiso`).
- Separación de funciones: permisos distintos (`ENTREGA_AUTORIZAR` vs `ENTREGA_EJECUTAR`). La base tiene
  `ck_entrega_segregacion` (autorizada_por ≠ ejecutada_por) pero, retirada la ejecución manual, `CU28EmitirDesembolso`
  no compara al emisor con el autorizador (ver riesgo R1).
- Patrón vecino a copiar: `rutas/operacion/retiros/pantalla-de-aprobacion-de-retiro.ts` (envío con estados
  inactivo/enviando/confirmado/sinConfirmar/rechazado, `contextoIdempotente()`, `ErrorTraducido`).
- Reuso de `@aportaya/ui`: `DesgloseDeCobro`, `DialogoDeConfirmacion`, `BarraDePasos`, `Casilla`, `Campo`, `GrupoRadio`, `Alerta`, `Boton`, `Monto`.
- Entorno: Docker arranca (dockerd), Docker Hub da 429 → imágenes por `mirror.gcr.io`. Yarn 4 por npm (`@yarnpkg/cli-dist`).

## Ambigüedades registradas
- A1. El pedido nombra «ejecutar» como acción: el contrato la retiró (410). Supuesto: **no hay botón de ejecutar**; la UI
  explica que la entrega se cierra al acreditarse el desembolso. Confirmar con Pablo / dueño de `entregas`.
- A2. «Bandeja de entregas»: sin endpoint de lectura no se puede listar. Supuesto: la pantalla trabaja por identificador
  (como la aprobación de retiros) y muestra el detalle que devuelve el fondeo. Se registra la brecha para EJEC-1/2
  (`GET /entregas?estado=` con deducciones). No se inventa contrato.
- A3. «Deducciones línea por línea»: el contrato vigente no las expone. Supuesto: se muestran las líneas que sí expone
  (pozo, confirmado, cubierto por fondo mutual, cubierto empresa, pendiente). Confirmar con dueño de `entregas`.

## H0 — Entorno real local
**CA:** Dado el repo en `dev`, cuando se levanta Postgres + servicios + portal, entonces un operador sintético entra con TOTP real.
**DoD:** salidas de arranque pegadas en `evidencia/`. **Estado:** HECHO

### H0.S1 — Infraestructura y operadores

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H0.S1.M1 | Postgres 16 + `aplicar.sql` + semillas base y dev | psql EXIT=0 | `docker exec … psql -f aplicar.sql` EXIT=0 | HECHO |
| H0.S1.M2 | Servicios del ciclo arrancan (bootRun/bootJar) | `/actuator/health` UP | curl health por servicio | HECHO (8 servicios readiness UP + Kafka) |
| H0.S1.M3 | Operadores sintéticos con TOTP (autoriza ≠ emite) y login real en el portal | `/tablero` tras TOTP | e2e-real login PASS | HECHO (USR000007/08/09/91 + cuenta de servicio USR000099, sintéticos en base descartable) |

## H1 — Mesa de entrega (M-02, S1)
**CA:** Dado un turno con aportes, cuando Tesorería fondea, otra persona autoriza y Tesorería emite la orden, entonces cada
paso persiste, los importes se muestran en decimal exacto con moneda, y ningún error crudo llega a la pantalla.
**DoD:** unit + a11y + e2e dirigido (doble del contrato, 3 niveles) + e2e real si el stack llega + capturas 3×2. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Dominio `dominio/cu22-cu28-mesa-de-entrega.ts` + `envio-de-mesa.ts`: fondear/autorizar/emitir tipados con el cliente generado | spec: rutas, cuerpo, Idempotency-Key por contenido | `ng test --include='src/app/rutas/operacion/entregas/**/*.spec.ts'` | HECHO (13/13, `evidencia/h1-unit-mesa.txt`) |
| H1.S1.M2 | Pantalla `mesa-de-entrega` + `paso-{fondeo,autorizacion,orden}` (confirmación, envío bloqueado, errores mapeados, sin «ejecutar») | spec por paso: correcto/límite/inválido | `ng test` (3 specs) | HECHO (13/13 contra doble, `evidencia/h1-unit-mesa.txt`) |
| H1.S1.M3 | Ruta `/operacion/entregas` + entrada de menú por permiso | ruta monta con cualquiera de los dos permisos; no con solo AUDITORIA_LEER | `operacion.routes.spec.ts` | HECHO (11/11, `evidencia/h1-rutas.txt`) |
| H1.S1.M4 | a11y de la pantalla | axe sin violaciones | `ng test --include=…a11y.spec.ts` | HECHO (4/4, `evidencia/h1-a11y-mesa.txt`) |
| H1.S1.M5 | E2E dirigido contra doble del contrato (3 niveles) | PASS | `playwright test mesa-de-entrega` | HECHO (3/3, `evidencia/h1-e2e-doble.txt`) |
| H1.S2.M1 | E2E real A: fondeo rechazado/idempotente, orden sin autorizar, autorización por otra persona, cuenta inválida | PASS | `playwright test -c playwright.real.config.ts mesa-de-entrega -g "A ·"` | HECHO (verde completo en base nueva, código final: `evidencia/h1-real-e2e-ABCD-limpio.txt`) |
| H1.S2.M2 | E2E real B: orden emitida y repetida | PASS | `… -g "B ·"` | HECHO (ídem: 201 emitida y 409 al repetir con otra clave) |
| H1.S2.M3 | E2E real C (orden ya viva, 409 traducido) + API: fondeo 201, idempotencia, kill-test 403, misma clave de orden → 200 | PASS | `… -g "C ·"` + scripts | HECHO (`h1-real-*.txt`) |
| H1.S3.M1 | Capturas 390/768/1440 × claro/oscuro, miradas | legibles | `evidencia/capturas/`, `capturas-doble/` | HECHO (3 defectos vistos y corregidos) |

## H2 — Recorrido del ciclo central contra backend real
**CA:** Dado el stack local, cuando un operador abre cada pantalla del ciclo, entonces carga con datos o vacío explicado, sin errores nuevos de consola.
**DoD:** capturas por pantalla + registro de red. **Estado:** HECHO (H2.S1.M8 contra doble)

| ID | Microtarea | DoD | Estado |
|---|---|---|---|
| H2.S1.M1 | `/cumplimiento/verificaciones` (aprobar KYC) | captura + red | HECHO (real, `h2-recorrido-real*.txt`) |
| H2.S1.M2 | `/postulaciones-organizador` | captura + red | HECHO (real, `h2-recorrido-real*.txt`) |
| H2.S1.M3 | `/admisiones` | captura + red | HECHO (real, `h2-recorrido-real*.txt`) |
| H2.S1.M4 | `/grupos` (lectura) | captura + red | HECHO (real, `h2-recorrido-real*.txt`) |
| H2.S1.M5 | `/operacion/custodia` | captura + red | HECHO (real, `h2-recorrido-real*.txt`) |
| H2.S1.M6 | `/operacion/cierres-diarios` | captura + red | HECHO (real, `h2-recorrido-real*.txt`) |
| H2.S1.M7 | `/tablero/financiero` | captura + red | HECHO (real, `h2-recorrido-real*.txt`) |
| H2.S1.M8 | Aprobar un KYC | aprobar resuelve y la cola se actualiza | `playwright test verificacion-de-identidad -g "correcto|límite"` | HECHO **contra doble** (2/2, tres niveles; el real tiene la bandeja vacía: DATA) |

## H3 — A-01 invitación de operador (gu-c H6.S1.M2)
| ID | Microtarea | DoD | Estado |
|---|---|---|---|
| H3.S1.M1 | Captura de errores por campo | captura 3×2 mirada | HECHO (18/18 `visual-cuenta`, 390/834/1440 × 2 temas, `capturas-a01/`) |
| H3.S1.M2 | Captura del paso QR TOTP | captura 3×2 mirada | HECHO (18/18 `visual-cuenta`, 390/834/1440 × 2 temas, `capturas-a01/`) |
| H3.S1.M3 | Captura del estado de carga | captura 3×2 mirada | HECHO (18/18 `visual-cuenta`, 390/834/1440 × 2 temas, `capturas-a01/`) |

## H4 — Gates y entrega
| ID | Microtarea | DoD | Estado |
|---|---|---|---|
| H4.S1.M1 | lint + typecheck del backoffice | salida EXIT=0 | HECHO |
| H4.S1.M2 | unit + a11y del backoffice | salida verde | HECHO (1451 + 102) |
| H4.S1.M3 | REPORTE.md + push + mensaje a la orquestadora | push OK | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| R1 · `emitirOrdenDesembolso` no impide que quien autorizó emita | separación de funciones solo por permisos | se registra para EJEC-1/2; la UI muestra quién autorizó y avisa |
| R2 · Kafka/eventos no levantan: no se llega a un turno con aportes por saga | sin entrega real | fondeo manual por API; si falla, doble del contrato (regla 65) |
| R3 · RAM/CPU con muchas JVM | arranques lentos | se levantan solo los servicios necesarios, de a uno |

## H5 — UX-P-01 (REV-UX-2, pedido de la orquestadora): aprobar un retiro viendo lo que se aprueba
**CA:** Dado un enlace directo a `/operacion/retiros/:ordenId`, cuando la persona decide, entonces ve los datos de la orden leídos del servidor (no del estado de navegación) y confirma con el monto neto antes de registrar; si la orden no está en revisión o la bandeja falla, no se decide.
**DoD:** unit dirigido + E2E contra doble + capturas 3×2 miradas + suite completa. **Estado:** HECHO (salvo H5.S1.M3, descartado en este carril)

### H5.S1 — Detalle del servidor y confirmación

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | `BusquedaDeRetiro`: la orden por id recorriendo `listarRetirosEnRevision` (no hay GET por id), 4 estados | correcto/límite (2ª página)/inválido (no está, 500) | `ng test --include='src/app/rutas/operacion/retiros/**/*.spec.ts'` | HECHO (27/27, `evidencia/ux-p-01-unit.txt`) |
| H5.S1.M2 | `ResumenDeRetiro` + diálogo de confirmación con el neto; la bandeja ya no pasa `state` | E2E por enlace directo | `yarn playwright test retiro-aprobacion --retries=0` | HECHO (2/2, `evidencia/ux-p-01-e2e.txt`, `capturas-ux-p-01/`) |
| H5.S1.M3 | Step-up en la aprobación del retiro | el servidor exige la evidencia | — | DESCARTADO en este carril: `EntradaAprobacionRetiro` no acepta `evidenciaMfa` (cuerpo cerrado `{desenlace, motivo}`); un step-up solo en el cliente sería una barrera falsa (regla 95.6.1). Requiere cambio de contrato en nucleo-financiero (EJEC-1/2); decidido por esta sesión, informado a la orquestadora |

## H6 — Correcciones de REV-4 (`claude/mvp-rev4-portal`, FAIL sobre 4fb3359c)
**CA:** Dado el informe REV-4, cuando se corrigen los hallazgos del alcance del front, entonces cada R4 queda corregido con evidencia o declarado con su motivo, y el REPORTE no afirma más que su evidencia.
**DoD:** gates + E2E contra doble + E2E real re-ejecutable sobre el código final, con red estricta. **Estado:** HECHO

### H6.S1 — Front y pruebas

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H6.S1.M1 | R4-05 · vigilante de red/consola con lista blanca en los dos sentidos (`e2e/apoyo/red.ts`) aplicado a todos los E2E del trabajo; 401/422 del ingreso real explicados | un 4xx no declarado o una esperada ausente hace fallar | `playwright test mesa-de-entrega retiro-aprobacion` + reales D/C/H2 | HECHO |
| H6.S1.M2 | R4-06/07/09 · total = pozo; con pendiente no se ofrece autorizar; diálogos con los ids completos; ids a ancho completo | specs y capturas | `ng test --include=…/entregas/**` | HECHO (18/18) |
| H6.S1.M3 | R4-08 · tipografía con tokens `--t-*` | sin `font-size`/`font-weight` literales en lo tocado | grep | HECHO |
| H6.S1.M4 | R4-01/03 (UI) · aviso en pantalla de lo que el servidor no garantiza + pozo del fondeo de la sesión | visible en autorizar y emitir | capturas D09 | HECHO |
| H6.S1.M5 | R4-04/10 · ensayo reproducible en `ensayo/` + E2E real D re-ejecutable (2 corridas verdes) + capturas reales sobre el código final | D verde dos veces | `-g "D ·"` ×2 | HECHO |
| H6.S1.M6 | R4-02 · E2E de retiro por enlace directo sin state: importes, diálogo, Escape sin POST | 0 POST sin confirmar | `playwright test retiro-aprobacion` | HECHO |
| H6.S1.M8 | R4-02 residuo (adenda) · más allá del tope de 10 páginas no se afirma inexistencia: estado «no se pudo ubicar» con reintento; LÍMITE en el E2E (orden en la última página, bandeja que no termina) | sin «no está» sin haber recorrido todo | `ng test …/retiros/**` · `playwright test retiro-aprobacion` | HECHO (29/29 · 4/4) |
| H6.S1.M7 | R4-11 · prerequisitos de los gates declarados con su salida | archivo de prerequisitos | `evidencia/h4-prerequisitos.txt` | HECHO |

## H7 — REV-4 segunda vuelta (`claude/mvp-rev4-portal` @ 76972d15)
**CA:** Dado el informe de la segunda vuelta, cuando se corrigen R4-04, R4-17, R4-18, R4-19 y R4-20, entonces el ensayo sale verde en una base nueva siguiendo solo el README, y ninguna escritura queda presentada como lectura.
**DoD:** unit + E2E doble + E2E real A→B→C→D y H2 en base nueva + gates. **Estado:** HECHO

### H7.S1 — Correcciones

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H7.S1.M1 | R4-18 · cada campo limpia su error local y del servidor al cambiar; todos al enviar | spec | `ng test …/entregas/**` | HECHO (20/20) |
| H7.S1.M2 | R4-17 · «Volver a fondear este turno…» pide confirmación y dice que es una escritura y qué cambia | spec | ídem | HECHO |
| H7.S1.M3 | R4-20 · lista blanca por método + ruta + estado + código | E2E doble verde con códigos | `playwright test mesa-de-entrega retiro-aprobacion` | HECHO (7/7) |
| H7.S1.M4 | R4-19 · `await` en D: D03 con el diálogo visible en los 3 anchos | captura mirada | `-g "D ·"` | HECHO (D03 390 claro y 768 oscuro miradas) |
| H7.S1.M5 | R4-04 · `levantar.sh` (Kafka publicado + tema de revocación) y `preparar_turno.py --para-reejecutar`; corrida en base nueva siguiendo solo el README: A→B→C→D + H2 | verde | ver REPORTE | HECHO (A→B→C→D 4/4 y H2 3/3 en base nueva) |

## H8 — REV-4 pasada final (APROBADO CON OBSERVACIONES @ 392376d6)
**CA:** Dadas las observaciones finales, cuando se cierran, entonces el ensayo compila el portal en un clon limpio, el texto no llama consulta a una escritura y las Bajas quedan aplicadas o registradas. **DoD:** gates + CI de EJEC-7 con «FALLOS: ninguno». **Estado:** HECHO

### H8.S1 — Observaciones

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H8.S1.M1 | R4-04 residual · tokens y clientes Angular en `levantar.sh` y README | los dos pasos corren | comandos del script aislados → 15 clientes | HECHO |
| H8.S1.M2 | R4-21 · «volvé a fondear este turno (es una escritura…)» | texto | grep | HECHO |
| H8.S1.M3 | R4-16 · orden propia: botón deshabilitado con motivo; comentario del dominio alineado | spec | `ng test …/retiros/**` | HECHO (30/30) |
| H8.S1.M4 | CI de EJEC-7 (`ci_pasos.sh`) | «FALLOS: ninguno» | `bash …/ci_pasos.sh` | HECHO (`evidencia/h8-ci-pasos.txt`, 15 pasos exit=0) |
