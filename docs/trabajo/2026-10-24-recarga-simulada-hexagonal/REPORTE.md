# Reporte — Recarga de saldo simulada de punta a punta, con puertos y adaptadores

> **AVANCE: 31 / 55 — 56,4 %.** (`plan_status.py`, tras la sesión dec3 del 2026-12-09; antes 22 / 55)

- Fecha: 2026-10-24 · Plan: [PLAN.md](./PLAN.md) · Inventario: [PENDIENTES-HEREDADOS.md](./PENDIENTES-HEREDADOS.md) · Rama: `claude/plan-recarga-simulada-hexagonal` (desde `dev` 46d285dd)
- Peldaño de evidencia alcanzado: `DISCOVERED` para el código (triage contra `origin/dev` efe586a58); H0.S1.M1 es documental y tiene su salida en `evidencia/h0-m1.txt`. Hay hallazgos citados con ruta, que vienen de cuatro agentes de planificación de solo lectura. No se escribió código ni se corrió ninguna prueba.

## Sesión dec3 2026-12-09 (rama `claude/dec3-recarga-20261209`, sin decisión nueva: aplica el diseño vigente de CORR-A, D-docs 2026-12-08)

Peldaño: **`TESTED`** para la app (Flutter 3.44.8 instalado en esta sesión; servidor simulado por contrato, regla 65) y para la ficha del backoffice (backend contra PostgreSQL real). Prueba visual: 24 goldens **revisados a ojo**. Nada contra un banco real ni en TEST.

| ID | Qué se logró | Evidencia |
|---|---|---|
| H5.S1.M1 | Cliente Dart regenerado; el QR es `SalidaRecarga.cobroQr`; analyze sin hallazgos | `evidencia/h5s1m5-analyze.txt` |
| H5.S1.M5, H5.S2.M1 | Cotiza (`cotizarOperacion`) antes de solicitar con la MISMA clave de idempotencia y cita `cotizacionId`; solo QR; `DesgloseDeCobro` | `evidencia/h5s1m5-tests.txt` (924/0) |
| H5.S2.M2 | Molécula `CuentaRegresiva` (anuncio por minuto, movimiento reducido, aviso único al vencer) | `evidencia/h5s2m2-diseno.txt` (472/0) |
| H5.S1.M4 | Seguimiento 2/5/10 s, corte por estado final, vencimiento y salida; reanuda al volver | `evidencia/h5s1m4-seguimiento.txt` |
| H5.S2.M3, M4 | Pantalla `/billetera/recargas/:ordenId` con cuatro estados; acreditada relee el saldo; rechazada/vencida con «Generar otro QR»; `AP-CU10-01` con «Subir mi nivel» | `evidencia/h5s2m34-tests.txt` (967/0) |
| H5.S3.M1 | 24 goldens (4 estados × 360/412/600 × claro/oscuro), revisadas | `evidencia/h5s3m1-goldens.txt`, `evidencia/h5s3m1-revision.md` |
| H6.S2.M2 | Contrato 1.13.0: la ficha trae las líneas del asiento; marca «Balanceado» o aviso de descuadre | `evidencia/h6s2m2-integracion.txt`, `evidencia/h6s2m2-front.txt` |
| impl2 H1.S2.M3 | `flutter build apk --release` real: sin secretos falla con el mensaje; con keystore sintética firma y construye | `docs/trabajo/2026-12-08-impl2-sueltos/evidencia/gu-h-m1-*.txt` |

**Evidencia de dinero (regla 91.6).** Esta sesión no escribe en el mayor ni mueve fondos: agrega lectura y presentación.
1. *Asientos:* la ficha lee `movimiento_contable` de la transacción. `CU10BandejaDeRecargasTest.ficha` acredita 140.00 y comprueba debe = haber = 140.00 con ≥ 2 líneas, contra PostgreSQL real.
2. *Idempotencia:* la app usa la misma clave para cotizar y solicitar (`cu10_recargar_saldo_test.dart`, `pantalla_recargar_test.dart`: `clavesDeCotizar.single == claves.single`, una sola solicitud ante doble toque). La idempotencia del servidor está en reportes anteriores; no se re-ejercitó aquí.
3. *Cuadre:* el cálculo del cuadre de la ficha se hace en centavos enteros (`cuadreDelAsiento`), con casos balanceado, 494.99 ≠ 495.00 y sin líneas (`ficha-de-recarga.spec.ts`).
4. *Reversa:* no aplica, no se generan asientos. 5. *Redondeo:* no aplica, la app muestra importes del servidor sin recalcular.

### A medias tras esta sesión
- **H4.S3.M3** — sigue igual: EXCEDE_SALDO_MAXIMO es DECISION_REQUIRED (no existe el parámetro «saldo máximo»; regla 97.5.4). Ninguna decisión D1–D32 lo cubre. Confirmar con Pablo/Justin.
- **H4.S4.M1** — `newman` no corrió: el stack local no arranca aquí (identidad y nucleo-financiero piden Kafka, MinIO, JWKS y llaves MFA) y el recorrido cruza 4 servicios. Falta el stack completo.
- **H7.S2.M3** — contra el doble en los tres niveles, sí; contra stack real, no.
- **H7.S2.M4** — recorrido desde la app en TEST: requiere dispositivo/TestFlight (de Pablo).

### Otros planes pedidos (sin cambio, con el motivo)
- `2026-12-08-mayor-otras-operaciones` H1.S2.M4: queda la billetera por participante; exige que `grupos` exponga el usuario de cada `participanteId` (cambio de contrato entre servicios, regla 98.1). No se tocó.
- `2026-12-08-impl4-tanda2` H2.S1.M4 (cuatro ojos del token: dos operaciones, estado, CHECK, contrato nuevo y clientes) y H2.S1.M5 (la no objeción no tiene dónde guardarse: definición de negocio, DECISION_REQUIRED). No se tocaron.

### No cubierto
Lector de pantalla real y texto al 200 % en la pantalla nueva; tableta ≥ 768 dp en los goldens; `test/capturas` del paquete de diseño (piden PNG no versionados: fallaban antes); el contrato 1.13.0 no se probó contra un consumidor real (cambio aditivo).

## Sesión impl4 2026-12-08 (rama `claude/impl4-recarga-20261208`)

Peldaño: **`TESTED`** para el backend (PostgreSQL real, banco como doble; sin TEST desplegado) y **`VERIFIED_FUNCTIONAL_ONLY` + prueba visual con backend simulado** para el backoffice. Nada contra el banco real ni en TEST.

| ID | Resultado | Evidencia |
|---|---|---|
| H3.S1.M2, H3.S2.M1, H3.S2.M3 | HECHO: el Sistema acredita y rechaza; consulta automática con `FOR UPDATE SKIP LOCKED` (dos réplicas: 1 movimiento, 1 consulta al banco); tesorería fuerza la consulta | `evidencia/h3s1m2-*`, `h3s2m1-*`, `h3s2m3-*` |
| H4.S2.M1, H6.S1.M1, H6.S2.M1, H6.S2.M3, H7.S2.M2 | HECHO: ficha, acción «Ver», rutas con permiso, 1696 tests del backoffice, lint, a11y, 42 capturas miradas (un defecto corregido) | `evidencia/h6s*`, `h7s2m2-*` |
| H8.S1.M1, M2, M3 | HECHO (regresión del módulo, no del monorepo; dinero 91.6; logs sin QR) | `evidencia/h8s1m*` |
| H7.S2.M1 | DESCARTADO: reemplazado por `CU10SimulacionEscenariosTest` | PLAN |

## A medias

### H4.S3.M3 — escenarios del banco
- Qué anda: 8 de 9 (`CU10SimulacionEscenariosTest` 10/0).
- Qué no anda: EXCEDE_SALDO_MAXIMO: no se acredita pero la orden queda PENDIENTE sin discrepancia.
- Qué falta exactamente: **DECISION_REQUIRED** (Pablo/Justin): valor y desenlace del «saldo máximo»; luego tipo nuevo en `discrepancia_proveedor.tipo` por el modelo y su rama en `RecargasConProveedor.pendiente`.
- Dónde quedó: rama citada, compila, sin fallos.

### H4.S4.M1 — Postman
- Qué anda: colecciones regeneradas sin deriva; el recorrido usa `pagarRecargaDePrueba`.
- Qué no anda: `newman` contra el stack no corrió.
- Qué falta exactamente: levantar identidad + nucleo-financiero con `aportaya.recarga.qr.modo=prueba` y correr `yarn newman run postman/recorrido.postman_collection.json -e postman/entornos/ensayo-local.postman_environment.json`.
- Dónde quedó: rama citada, colecciones regeneradas.

### H6.S2.M2 — ficha
- Qué anda: ficha con 4 estados + sin acceso, discrepancias y asiento enlazado.
- Qué no anda: marca «balanceado» y aviso debe ≠ haber (el contrato no trae las líneas); sin sección de consultas (se decidió no persistirlas).
- Qué falta exactamente: `asiento {lineas}` en `VistaDeRecargaOperada` (contrato 1.13.0, aditivo) y su lectura en la ficha.
- Dónde quedó: rama citada, compila, sin fallos.

### H7.S2.M4 y H8.S1.M2 (heredadas)
- H8.S1.M2 quedó HECHO (ver arriba). H7.S2.M4: sin cambios: falta el recorrido desde la app con capturas (sin Flutter ni red a TEST).

## Pendiente

H5.S1.M1/M4/M5, H5.S2.M1–M4, H5.S3.M1 y H7.S2.M3: TODO; los destraba una sesión con Flutter/Dart (Mac de Pablo). Plan y desvíos en `PLAN.md` («Implementación 2026-12-08 impl4»).

## No cubierto

Banco real y TEST; `./gradlew verificar` del monorepo; consulta automática de órdenes ya expiradas con pago tardío (solo la detecta tesorería); lector de pantalla real; ficha contra backend real en el navegador.

## Riesgos residuales

La llamada al banco ocurre con la fila bloqueada (acotada por el timeout del cliente); la espera ante fallos vive en memoria de cada réplica; las cuentas del espejo (A2) y la cadencia de 10 s (A1) siguen sin confirmar. El PR #787 ya está fusionado en `dev`.

## Cierre 2026-12-08 (sesión autónoma, rama `claude/cierre-recarga-simulada-20261208`)

| ID | Resultado | Evidencia |
|---|---|---|
| H0.S1.M1 | HECHO | `evidencia/h0-m1.txt` |
| H2.S2.M3, H4.S3.M1, H4.S3.M2, H6.S3.M1, H6.S3.M2, H6.S3.M3 | DESCARTADO: superada por `2026-12-04-corr-a-recarga-cuenta`; confirmar con Pablo | Fila de cada una en PLAN.md |
| Las otras 48 | TODO | «Triage 2026-12-08» en PLAN.md |

- **Bloqueo de entorno (clase `ENVIRONMENT`, no se maquilla como PASS):** `generateJooq` exige PostgreSQL en 5433, no hay Docker ni Flutter. `evidencia/gradle-sin-bd.txt`. Qué lo destraba: una sesión con base y Docker.
- **DECISION_REQUIRED:** ¿U2 sigue vigente (consulta automática al banco, QA paga desde el backoffice) o vale la simulación desde la app de CORR-A? Contradice «Pagar desde la app: no». A Pablo/Justin.
- **No cubierto:** nada de H1–H8 salvo la enmienda. No se ejecutó ninguna prueba de código en esta sesión.
- **Desvío:** se renumeraron `H0.M1`→`H0.S1.M1` y `H8.M1–M4`→`H8.S1.M1–M4` para que `plan_status.py` los cuente (el total real es 55, no 50). `generar_boveda.py` regenera archivos ajenos; se revirtieron y solo queda la enmienda al ADR.

## Implementación 2026-12-08 (rama `claude/impl2-recarga-mayor-20261208`)

Peldaño: `TESTED` para H3.S1.M3 (tests de integración contra PostgreSQL real, sin despliegue en TEST ni UI: no `VERIFIED`).
Entorno: PostgreSQL 16 local en 5433 (`sql/aplicar.sql`, rc=0) y `dockerd` local con `postgres:16` (de `mirror.gcr.io`) para Testcontainers.

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H3.S1.M3 | Toda recarga acreditada escribe, en la misma transacción, un asiento CU-24 (debe: cuenta del plan de la billetera puente de custodia; haber: `SALDO_USUARIOS`), enlazado en `transaccion_billetera.asiento_contable_id`; el evento `recarga_acreditada` ahora lleva `transaccionId`, `asientoId` y `moneda` | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CU10AsientoEspejoTest'` y `--tests '*CU10*' '*CU14*' '*CU24*' '*CUConsumo*'` | PASS: 6/6 y 246/246 (44 clases); `evidencia/h3s1m3-asiento-espejo.txt`, `evidencia/h3s1m3-regresion-integracion.txt` |

**Evidencia de dinero (regla 91.6):** (1) asiento: `RC-1 debe 500.00 / RC-2 haber 500.00 BOB`, suma debe = haber (test `correcto`, `limite` con 0.01). (2) idempotencia: segunda acreditación de la misma orden → `AP-CU10-05` y un solo asiento, una sola transacción, saldo una vez; el indice `uq_tx_idem` rechaza la misma clave `recarga:<orden>` y el asiento del intento se revierte con ella. (3) cuadre: el delta del mayor (pasivo +450, custodia −450) iguala el saldo de la billetera (450). (4) reversa: CU-14 genera el contra-asiento `REVERSADO` con líneas invertidas, enlazado a la transacción espejo, y las dos cuentas vuelven al valor previo. (5) redondeo: no hay división; el importe es el de la orden con 2 decimales, el residuo no existe.
**Amenaza/control (90.6):** una recarga acreditada sin asiento dejaría libro y mayor distintos → el asiento es parte de la transacción y sin mapeo de cuentas no se acredita (`AP-CU24-02`, test `invalido`). Riesgo residual: en un entorno cuya semilla no tenga la puente enlazada a una cuenta del plan ni `SALDO_USUARIOS` en la moneda, acreditar falla (a propósito, regla 91); en USD no hay mapeo hoy.

| H3.S2.M2 | `ExpiracionDeRecargas` (cron `aportaya.recarga.expiracion.cron`, por defecto cada minuto) llama a `CU10RecargarSaldo.expirarVencidas`: pasa a `EXPIRADA` las órdenes vencidas y publica `recarga_expirada` (outbox, misma transacción). Idempotente por la precondición del `UPDATE` | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CU10ExpiracionTest' --tests '*CU10*'` | PASS: 5/5 y 81/81; `evidencia/h3s2m2-expiracion.txt`. Esquemas de eventos: `extraer --verificar` 0 deriva |
| H4.S1.M2 | `GET /billetera/recargas/{ordenId}` (`verRecarga`, `BILLETERA_VER`): estado, vencimiento, `acreditara` y el QR solo mientras está PENDIENTE; solo el titular, cualquier otra persona recibe 404 `AP-CU10-09` igual que una orden inexistente | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CU10ConsultaDeRecargaTest'` · `:webTest` | PASS: 4/4 y webTest 158/158; `evidencia/h4s1m2-*.txt`. Contrato 1.11.0 (aditivo), `generar_catalogo_operaciones.py` regenerado (solo suma 119 líneas) |

**Ambigüedad A2 (a contabilidad):** las cuentas del espejo (1.1.01 y 2.1.01 en BOB, por la semilla `minimos`) reusan las del circuito de aportes; que contabilidad las valide.
**Clasificación de un fallo intermedio:** la primera corrida conjunta falló con `uq_usuario_telefono_e164` duplicado — clase `ENVIRONMENT`/`DATA`: reusé una base persistente (`APORTAYA_TEST_DB_URL`) y las fixturas asumen base limpia. Se repitió con Testcontainers (base nueva) y pasó; no se tocó ningún test.
**No cubierto:** corrida en TEST (Coolify) y verificación de que su semilla tiene la puente enlazada al plan; `webTest`; USD; ejecución real del consumidor de `recarga_acreditada` (nadie lo consume, y esta microtarea no lo requiere).

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| (plan) | Plan consolidado con 9 hitos y 50 microtareas, cada una con CA y DoD | `ls docs/trabajo/2026-10-24-recarga-simulada-hexagonal/PLAN.md` | El archivo existe (commit 2a581f22) |
| (inventario) | Inventario de unos 87 pendientes heredados, clasificados en las clases a–e, con lo ya resuelto y su evidencia | `ls docs/trabajo/2026-10-24-recarga-simulada-hexagonal/PENDIENTES-HEREDADOS.md` | El archivo existe (commit acd8dea3) |

Estos dos ítems son artefactos de planificación: no cuentan como microtareas del plan.

## A medias

Ninguna.

## A medias (sesión 2026-12-08)

### H4.S2.M1 — Bandeja de recargas para operación
- Qué anda: `GET /billetera/recargas` (cursor `(solicitadaEn, id)` descendente, filtro `estado`, sin datos de la persona) y `GET /billetera/recargas/{id}/operacion` (ficha con asiento del mayor y discrepancias; deja rastro en `registro_acceso_datos`, regla 90.2.7), ambos con `@Permiso("RECARGA_VER")`. Permiso `RECARGA_VER` agregado a `infra/seeders/minimos/10-roles-y-permisos.json` (SQL regenerado) y asignado a `TESORERIA`, `AUDITOR_INTERNO` y `ADMIN_PLATAFORMA`. Tests: `CU10BandejaDeRecargasTest` (4, PostgreSQL real con el rol `svc_nucleo_financiero`), `BandejaDeRecargasWebTest` (4); módulo completo 661 integración / 162 web en verde; `verificar_pruebas_web.py` en verde. Contrato 1.12.0 y catálogo de operaciones regenerado.
- Qué no anda: la ficha no trae «consultas al banco»: esas consultas no existen todavía (la consulta automática, U2/H3.S2.M1, no está implementada). El plan pedía la ruta `/operacion/recargas`; se usó `/billetera/...` porque el contrato reserva los prefijos de este servicio.
- Qué falta exactamente: sumar la lista de consultas a `VistaDeRecargaOperada` cuando exista H3.S2.M1; confirmar con Pablo qué roles reciben `RECARGA_VER` (se asignó a los tres roles que ya leen auditoría/tesorería).
- Dónde quedó: rama `claude/impl2-recarga-mayor-20261208`, compila y sus tests pasan.

### H6.S2.M1 — Bandeja de recargas en el backoffice
- Qué anda: `BandejaDeRecargas` (`apps/backoffice/src/app/rutas/operacion/recargas/`) sobre `GET /billetera/recargas`: cursor, estado como texto y chip (no solo color), monto con moneda, vacío que orienta, 403 «sin acceso» y error accionable con código de seguimiento; ruta `operacion/recargas` con `requierePermiso('RECARGA_VER')`; menú agrupado «Retiros y recargas» (la sección ya tenía el tope de ocho pestañas); `RECARGA_VER` en `secciones.ts`. Vitest: 4 specs nuevos en verde; menú, rutas y `nucleo/` 297 en verde; `ng lint` y `verificar_frontend.py backoffice` en verde. Los clientes Angular se generaron localmente con `generarClienteAngular` (no se commitean).
- Qué no anda: no hay prueba visual (capturas por viewport y tema, regla 95.7) ni E2E; la ficha de la orden (`verRecargaParaOperacion`) no tiene pantalla; no se regeneró `packages/simulado/ejemplos` para las operaciones nuevas (el spec usa datos sintéticos propios). 10 tests de `entrada-estricta.spec.ts` (ERP) fallan también sin estos cambios: preexistentes, no tocan recargas.
- Qué falta exactamente: capturas con Playwright contra el backoffice en móvil/tablet/escritorio y claro/oscuro; la pantalla de ficha; ejemplos del simulado si el CI los exige.
- Dónde quedó: rama `claude/impl2-recarga-mayor-20261208`; typecheck sin errores en los archivos tocados.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| 48 microtareas (ver PLAN.md) | TODO | Ejecución por la sesión de Pasanaku, que ya recibió el plan el 2026-10-24 |
| H7.S2.M4 | TODO, con riesgo de quedar BLOQUEADO | Red hacia `*.161.97.85.216.sslip.io` desde el entorno de la sesión. Si no se habilita, se cierra contra el doble según la regla 65 |

## Evidencia

- Los hallazgos de partida, con `ruta:línea`, están en la sección «Hallazgos de partida» de [PLAN.md](./PLAN.md).
- La evidencia de cada pendiente heredado y de cada ítem ya resuelto está en [PENDIENTES-HEREDADOS.md](./PENDIENTES-HEREDADOS.md).

## No cubierto

- No se ejecutó ninguno de los comandos de DoD del plan. Algunos nombres de tarea (por ejemplo `yarn verificar:compose` y `test:e2e visual-recargas`) siguen el patrón del repo, pero no se verificó que existan. La sesión que ejecute los ajusta y los anota como desvío.
- No se reprodujo el defecto «solo el titular puede confirmar una recarga» (`CU10RecargarSaldo.java:187-188`). Se tomó de la lectura del código.

## Desvíos del plan

- La regla 70.1.2 limita a un subagente. Se lanzaron cuatro en paralelo porque el usuario lo pidió explícitamente. Los cuatro fueron de solo lectura y no tocaron archivos.

## Riesgos residuales

- Los del plan, sección «Riesgos y bloqueos previstos».
- `plan_status.py` subcuenta el avance real del repo, porque no reconoce los IDs `H1.M1`. Ver [PENDIENTES-HEREDADOS.md](./PENDIENTES-HEREDADOS.md).

## Decisiones y ambigüedades

- Decisiones U1–U3 del usuario (Justin), registradas en el plan: el QR lo genera el banco con el monto exacto; la confirmación es por consulta automática al banco; lo que no cuadra se trata como problema y no se acredita.
- Supuestos derivados de esas decisiones (quién acredita, pagos vencidos o que exceden el saldo máximo, nada de pagar desde la app, simulación habilitada en TEST, enmienda a ADR-033, cuentas del espejo) y las ambigüedades A1–A3: ver la sección «Decisiones del usuario» del plan. Se confirman con Justin y, en el caso de las cuentas contables, con contabilidad.


## Verificación 2026-12-08 (fila por fila, en la Mac con Docker y en vivo en TEST)

Pablo avisó que la recarga ya estaba lista. Es cierto para el camino de la persona: CORR-A (`2026-12-04-corr-a-recarga-cuenta`) la implementó, con otro diseño, más chico que este. Se verificó así:

- **En vivo en TEST** con la cuenta sintética A: pedir 25,00 BOB → 201 con QR → pago de prueba 200 → saldo 0,00 → 25,00. El mismo pago con la misma clave, y un segundo pago con otra clave, devuelven la misma transacción y no acreditan dos veces (`evidencia/cierre-1208-recarga-en-vivo-test.txt`). Para poder probarlo hubo que sembrar la billetera de las cuentas sintéticas (nadie emitía `usuario_registrado` para ellas): `2026-12-08-cierre-planes-obsoletos` H1.S1.M4.
- **116 tests de la recarga, 0 fallos** contra PostgreSQL real (`evidencia/cierre-1208-tests-recarga.txt`).

Resultado por fila:
- **7 HECHO:** existen y se probaron (cuadre de partidas, guardia anti-producción, QR guardado, discrepancias, pago simulado idempotente y modo simulado en TEST, más H0).
- **18 DESCARTADO:** 14 son piezas del diseño hexagonal que no se adoptó (clases de dominio, puertos, adaptadores en Flutter y Angular), decididas por Pablo, cuya conducta igual quedó probada; las otras 4 son las «superadas» de antes.
- **2 A MEDIAS:**
  - H7.S2.M4: falta el recorrido desde la app, con capturas.
  - H8.S1.M2: falta el mayor contable.
- **28 TODO, faltas reales:**
  - **H3.S1.M3, asiento espejo en el mayor.** En TEST `asiento_contable` tiene **0 filas** para cualquier operación y nadie consume `recarga_acreditada`. Es lo más importante (regla 91.1.5).
  - Consulta periódica al banco y vencimiento de órdenes por trabajo programado. Hoy el vencimiento solo se controla al confirmar.
  - `GET` de una recarga y la bandeja y ficha de recargas del backoffice.
  - Permisos `RECARGA_VER` y `PASARELA_SIMULAR`.
  - Pantalla del QR con cuenta regresiva en la app, y sus goldens.
  - Los nueve escenarios, la colección Postman y la regresión final.
