# Reporte — EJEC10 · brechas S1 de entregas (B-12) y contratos de dinero con step-up (B-20)

> **AVANCE: 133 / 133 — 100,0 %.** (Conciliación 2026-12-07: H4.S1.M2, H15.S4.M2 y H17.S3.M2 pasaron de A MEDIAS a HECHO con salida literal en [`../2026-12-07-conciliacion-planes/evidencia/`](../2026-12-07-conciliacion-planes/evidencia/); la fila H17.S1.M1 contaba como TODO por la palabra «TODO OK» de su evidencia, reescrita. Detalle: [REPORTE de la conciliación](../2026-12-07-conciliacion-planes/REPORTE.md).) (EJEC-10f, NUBE, 2026-12-03, **H20 = integración 25 destrabada: HECHO** — merge `--no-ff` de nice-mayer `53d7c5f6b` (6 conflictos resueltos como la integradora: humo 62 selladas, metadata regenerada, cifras 205/366/116/57) y `uuidDe` del simulado corregido (`>>> 0` + relleno a 8; prueba roja 5/9 → verde 9/9). `yarn test:front` **14/14** (simulado 442, movil 959), `yarn lint` 10/10, `yarn typecheck` 14/14, `ci_pasos.sh` **15/15**, regresión entregas+núcleo+auditoría `--rerun-tasks` **1405/0/0**, esquema ×2 sin deriva (humo 165/0), `git merge-tree` contra nice-mayer **limpio** (y contra EJEC-18). `plan_status.py` da 129/133 por el falso TODO de H17.S1.M1.) — anterior: **AVANCE: 126 / 129 — 97,7 %.** (EJEC-10 relevo h, NUBE, 2026-12-03, **H19 = REV-10 9.ª pasada: R10-40 CORREGIDO, peldaño TESTED** — el pago confirmado durante `ANULACION_PENDIENTE` sobre cuenta apta se acredita UNA vez por `AcreditacionDePago` (mismo camino que R10-37, asiento POZO_GRUPO 6000.00 / DESEMBOLSO_CONFIRMADO 6000.00 BOB) y la anulación queda sin efecto; barrido de la máquina de estados: RECHAZADA + pago ya no se pierde; R10-42 y R10-43 (AP-CU28-22) corregidos; R10-41: merge `--no-ff` de nice-mayer `f1c206a5` (2 conflictos), `merge-tree` LIMPIO. Contrato entregas 2.11.0. Regresión `--rerun-tasks`: entregas 62/102/212/4/2 y núcleo 112/120/544/12/4, **0 fallas** (el `testBarrido` de CU-14 ya pasa); `ci_pasos.sh` **15/15**; esquema ×2 sin deriva, humo 165/0. `plan_status.py` da 125/129 por el falso TODO de H17.S1.M1. Hito H19 A MEDIAS solo por el proveedor DOBLE (P-14) y la 10.ª pasada de REV-10.) — anterior: **AVANCE: 117 / 120 — 97,5 %.** (EJEC-10 relevo g, NUBE, 2026-12-03, **H18 = REV-10 8.ª pasada: R10-37 CORREGIDO, peldaño TESTED** — una orden RETENIDA por desenlace desconocido cuyo proveedor confirma el pago sobre una cuenta apta pasa a ACREDITADA por el MISMO camino del éxito (`AcreditacionDePago`, extraído), entrega ENTREGADA, un solo `desembolso_acreditado` con asiento que cuadra, incidencia de desenlace RESUELTA, sin incidencia de recupero; monto distinto → RETENIDA + `MONTO_NO_COINCIDE`; otra referencia sobre una acreditada → `ENTREGA_DUPLICADA`, nada se mueve. Contrato entregas 2.10.0. `ci_pasos.sh` **15/15**; regresión entregas 62/102/199/4/2 **verde**; núcleo verde salvo el `testBarrido` preexistente de CU-14 (H17, EXTERNAL); esquema ×2 sin deriva. Nota: `plan_status.py` da 116/120 porque lee el literal «TODO OK» de la evidencia de H17.S1.M1 (HECHO) como estado TODO; de ahí salió también el 111/115 anterior (la tabla daba 112/115). Sin ese falso TODO, 117/120.) — anterior: **AVANCE: 111 / 115 — 96,5 %.** (EJEC-10 relevo f, NUBE, 2026-12-03, **H17 = merge de `nice-mayer` DENTRO de la rama: el merge inverso queda LIMPIO** (`git merge-tree` rc=0 contra `d89dcaed` y contra el tip nuevo `98f0edc1`). 10 conflictos resueltos; generados regenerados con su generador; `ci_pasos.sh` **15/15**; esquema ×2 sin deriva, humo 165/0. Regresión: entregas 62/102/191/4/2 **verde**; núcleo 112/120/544/12 verde **pero `testBarrido` ROJO (1)** por dos archivos de CU-14 que llegan idénticos desde nice-mayer (313 y 595 líneas): preexistente allí, EXTERNAL, no lo introdujo el merge. Colisiones registradas: `R-DES-07` deducción → `R-DES-09` (A21), doble `1.6.0` núcleo → `1.8.0` (A22).) — anterior: **AVANCE: 104 / 106 — 98,1 %.** (EJEC-10 relevo e, NUBE, 2026-12-02, H16 = REV-10 7.ª pasada: **R10-33 CORREGIDO, peldaño TESTED** — una orden sin siguiente intento con algún intento TIMEOUT/PENDIENTE queda RETENIDA (no RECHAZADA, sin `desembolso_rechazado`, sin segunda orden) y se libera solo por la anulación de R10-23 con cancelación confirmada; también en la base (R-DES-07). Regresión `--rerun-tasks` entregas 62/102/190/4/2 y núcleo 112/119/528/4, 0 fallas. `ci_pasos.sh` **14/15**: el único rojo sigue siendo R10-34 (espejo `apps/backoffice`, fuera del lote) → H16 y H15.S4.M2 A MEDIAS por ese gate. Sigue A MEDIAS H4.S1.M2 (`dart analyze`).)

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec10-entregas-stepup` (desde `dev` `da44e755`)
- **Parada ordenada (2026-12-02):** último lote cerrado = H13 (REV-10 4.ª pasada: R10-21 y R10-23). Pruebas al detener:
  `ci_pasos.sh` «FALLOS: ninguno»; regresión `--rerun-tasks` en verde — entregas 153/62/96/2 y núcleo 528/112/119/4
  (integración/unitarias/web/barrido), 0 fallas, 0 omitidas (`evidencia/h13-ci-regresion.txt`). Falta: H4.S1.M2 (`dart
  analyze`, sin SDK) y lo listado en «Pendiente» (decisiones P-14/P-18/P-25, R10-22 en EJEC-13, carriles de grupos e
  identidad, pantallas del backoffice, variables de Coolify antes de desplegar). Sin PR ni merge (los abre la orquestadora).
- Peldaño de evidencia (regla 30), por área:
  - `entregas` (R1, R2, B1–B4, step-up, lecturas): **TESTED** — pruebas dirigidas con PostgreSQL real (Testcontainers) y el
    **rol real** `svc_entregas` (`SET LOCAL ROLE`), rojas antes y verdes después, + `check` (formato, barrido, cobertura).
  - `nucleo-financiero` (step-up de la aprobación, `GET /billetera/retiros/{id}`): **TESTED** — ídem con `svc_nucleo_financiero`.
  - Lote 2 (B-33, R4-17, B-34, Gherkin): **TESTED** — mismas condiciones; `grupos` es un doble declarado (regla 65).
  - Lote 3 (H7, correcciones de REV-10): **TESTED** — rojo→verde por hallazgo con rol real; dobles declarados: la
    réplica de turnos con `titularUsuarioId` (grupos), el emisor de la evidencia v2 (identidad) y el verificador de
    titularidad (fixtura). `ci_pasos.sh` «FALLOS: ninguno»; regresión `--rerun-tasks` en verde.
  - Lote 4 (H8, REV-10 2.ª pasada): **TESTED** — corrección probada sobre una base con historia (esquema anterior +
    fila heredada) y con rol real; regresión y `ci_pasos.sh` en verde.
  - Lote 5 (H11 R10-18 / H12 R10-20): **TESTED** — rojo→verde con rol real y base real; corrección sobre base con
    historia (esquema `a507d7f5` + semillas + orden en vuelo hacia cuenta PENDIENTE) ×2; arranques reales sin la variable.
  - Lote 6 (H13 R10-21 / R10-23): **TESTED** — rojo→verde con rol real (R10-21 sobre el SQL viejo; R10-23 reproducido en
    un worktree de `93fccb49`); el proveedor de pagos es un DOBLE declarado en tres niveles (no existe su contrato, P-14).
  - Esquema: **TESTED** — `generar_ddl.py` ×2 idéntico, `aplicar.sql` sobre base existente y nueva, semillas ×2, humo 166/0.
  - **No** `VERIFIED`: no se levantó el stack con gateway ni el backoffice; la evidencia step-up la firma un **doble
    declarado** de `identidad` (JWKS real por HTTP, regla 65), no `identidad` real.

## H20 — 2026-12-03 (NUBE, EJEC-10f): integración 25 en ROJO → `uuidDe` del simulado + re-merge de nice-mayer `53d7c5f6b`

- **Por qué:** la integración 25 (`docs/trabajo/2026-12-01-mvp-ciclo-central/evidencia/integracion-25-NO-integrada.txt` en nice-mayer)
  quedó en rojo por una sola falla: `yarn test:front` simulado 1/433, `entregas/consultarEntrega.fondeadaPor` =
  `93473614-6c08-4774-8-b0-6ea0ff4fdd88` (no es uuid).
- **Merge (H20.S1.M1, `b19d7d8d0`):** `git merge --no-ff origin/claude/nice-mayer-29szbv`; 6 conflictos resueltos como la integradora:
  `prueba_humo.sql` 62 selladas (58 de nice-mayer + 4 de entregas); `metadata_enriquecida.json` = nice-mayer + `inyectar_metadata.py`
  (366 tablas, 3996 columnas); `docs/Seguridad.md` y `planes/00/05/06` con 205 restricciones · 366 tablas · 116 CU · 57 ADR
  (`verificar_boveda.py` rc=0).
- **Causa raíz (confirmada):** en `packages/simulado/src/muestra.ts`, `hex(h1 ^ h2)`: el XOR de JS da un int32 con signo y
  `toString(16)` de un negativo mete un «-» en el crudo. Si el hex negativo es corto, el guion cae dentro del UUID (formato
  inválido); si es largo, cae en una posición que se descarta y los tramos se corren (formato válido, valor equivocado).
- **Prueba roja → verde (H20.S1.M2–M3):** `pruebas/uuid-de.spec.ts`, 9 casos en tres niveles. **Correcto:** semilla común, estable y
  distinta. **Límite:** palabras del hash 0/0, 2^32-1/2^32-1 y 2^32-1/0 (por `uuidDePalabras`, extraído sin cambiar el comportamiento).
  **Inválido para el código viejo:** XOR negativo corto («semilla-74»), XOR negativo largo («c»), XOR = 0x80000000 y un barrido de
  2000 semillas sintéticas. Con el código viejo: 5 fallan / 4 pasan (`evidencia/h20-uuid-rojo.txt`); con
  `hex = (n >>> 0).toString(16).padStart(8, '0')`: 9/9 (`evidencia/h20-uuid-verde.txt`).
- **Ejemplo versionado:** en `consultarEntrega.json` solo se reemplazó `fondeadaPor` (×3) por la salida del generador corregido
  (`93473614-6c08-4774-8f4f-9160ff4fdd88`). La regeneración completa además cambiaba el escenario de error curado
  (AP-CU22-16 → AP-CU22-20), así que no se adoptó.
- **Gates sobre el árbol unido:** `yarn test:front` 14/14 tareas (ui 233, tokens 52, simulado 442, dominio-cliente 44, diseno-flutter 152,
  tutoriales 9, movil 959, backoffice 1551, web 74); `yarn lint` 10/10; `yarn typecheck` 14/14; `ci_pasos.sh` 15/15 «FALLOS: ninguno»;
  `generar_semillas` + `inyectar_metadata` sin diff; esquema ×2 (base nueva y existente) rc=0, 0 ERROR, humo 165 OK / 0 FALLA «62 tablas
  append-only selladas»; regresión `--rerun-tasks` entregas 62/102/212/4/2, núcleo 112/120/544/12/4, auditoría 66/82/81/2 → 1405, 0 fallas,
  0 omitidos; `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` rc=0 (nice-mayer ya es ancestro).
- **EJEC-18:** `claude/mvp-ejec18-pasarela-simulada` (`a8853ec4b`) solo agrega 4 ejemplos `packages/simulado/ejemplos/aportes/*Simulado*.json`
  y **no toca `muestra.ts`**. Sus UUID se generaron con el código viejo, pero ninguno está mal formado (revisado). `merge-tree` contra
  HEAD rc=0. Al rehacer esos ejemplos con el generador nuevo, los UUID cambiarían de valor; los versionados siguen siendo válidos.
- **Entorno (ENVIRONMENT, no producto):** sin SDK de Dart, así que se instaló Flutter 3.44.8 (la versión del CI) en `/opt/sdk`. La 1.ª corrida
  de `test:front` dio movil +509 −89 por clientes Dart / `.g.dart` sin generar; se corrió `generateOpenApiClients` y el build de movil,
  como la integradora. La 1.ª regresión falló en `generateJooq` por falta de base en 5433; se levantó Postgres 16 en docker.
  Los byproducts de build (barriles `clientes/dart`, 5 ejemplos nuevos y 1 reescrito del simulado) no se commitearon.

## H19 — 2026-12-03 (NUBE, EJEC-10 relevo h): REV-10 9.ª pasada (FAIL @3231ac99) — R10-40, barrido de estados, R10-41/42/43

- Entorno: el checkout principal tenía `gradlew.bat` con renormalización EOL que impedía cambiar de rama (no se forzó ni se
  descartó: quedó en `git stash` «eol-gradlew-normalizacion» del checkout principal); se trabajó en un worktree
  (`/home/user/wt-ejec10`). `dockerd` + imágenes desde `mirror.gcr.io`; Postgres `ejec10-pg` 127.0.0.1:5433 con `aplicar.sql` rc=0.
- **Defecto (reproducido, `evidencia/h19-r40-rojo.txt`):** con `3231ac99`, `CU28PagoDuranteAnulacionTest` 11 tests, 10 failed:
  caso J queda `ANULACION_PENDIENTE` y luego `RETENIDA` sin acreditar; RECHAZADA + pago → referencia `null` (se perdía en
  silencio); CANCELADA + pago deja emitir la orden siguiente; incidencia «recupero» ABIERTA tras acreditar.
- **Corrección (WRITTEN → TESTED, `evidencia/h19-r40-verde.txt`):** `RetencionEnVuelo.conciliable` admite `RETENIDA` y
  `ANULACION_PENDIENTE` (`CONCILIABLES`); acredita `AcreditacionDePago` (único camino a ACREDITADA; ahora falla si el `UPDATE`
  no aplica — Info de REV-10) y `DesembolsoRepositorio.acreditar` limpia `anulada_*` (CHECK `ck_orden_desembolso_anulada`,
  sin cambio de esquema). Si no se puede conciliar (cuenta no apta, monto distinto) vuelve a `RETENIDA` en el mismo paso.
  `CU28AnularOrden.resolver`: pago confirmado mientras se pedía la cancelación → 409 AP-CU28-16 y, si el proveedor además
  confirma la cancelación, incidencia `BENEFICIARIO_NO_RECIBIO` CRITICA (una por referencia). RECHAZADA + pago →
  referencia anotada + `ENTREGA_DUPLICADA` CRITICA una vez. R10-42: al acreditar se resuelve la incidencia de cuenta de ESA
  orden; sin «recupero» cuando la cuenta está apta. R10-43: `CondicionesDeEmision` frena con 409 AP-CU28-22 (antes del
  step-up) si una orden CANCELADA/RECHAZADA de la entrega tiene pago informado con su incidencia abierta.
- Pruebas: `*CU28*` 98/0 y `CU28PagoDuranteAnulacionTest` 13/13 (correcto: caso J; límite: repetición con y sin monto,
  4 confirmaciones concurrentes → 1 acreditación, cancelación confirmada después, re-anular; inválido: monto distinto, cuenta
  no apta, otra referencia tras acreditar, RECHAZADA + pago, CANCELADA + pago). Asiento (91.6.1): `POZO_GRUPO debe 6000.00 /
  DESEMBOLSO_CONFIRMADO haber 6000.00 BOB`, `MayorDeDoble` 1 asiento, suma 0. Reversa (91.6.4): no aplica — no hay
  contra-asiento posible sin que núcleo lo emita; si el proveedor se contradice, la incidencia CRITICA lo lleva a una persona.
  Redondeo (91.6.5): no hay división; el monto es el de la orden (`montoAcreditado` distinto no acredita).
- TEST_BUG clasificado (desvío D-H19-1): `CU28AnulacionProveedorTest` l.159 afirmaba el `ANULACION_PENDIENTE` colgado.
- Contrato entregas **2.11.0** (compatible: solo agrega AP-CU28-22 al 409 de emitir; changelog 15). `ci_pasos.sh` 15/15
  «FALLOS: ninguno» (`evidencia/h19-ci-pasos.txt`).
- **DECISION_REQUIRED (a Pablo / negocio):** una orden RETENIDA por cuenta no apta (R10-18) o por monto distinto, con pago
  informado, no tiene camino de operador a ACREDITADA ni a cierre: qué hace una persona con plata pagada a una cuenta que
  dejó de estar apta, o por otro monto. No se inventa el flujo (regla 00 §1.6); queda la incidencia CRITICA abierta.
- **R10-41:** `git merge --no-ff origin/claude/nice-mayer-29szbv` (`f1c206a5`) → merge `4f952718`: 2 conflictos (humo 61 = 57
  de nice-mayer + 4 de entregas, verificada 165/0 «61 tablas selladas»; `metadata_enriquecida.json` regenerada 3997);
  `docs/trabajo/2026-12-01-mvp-ciclo-central/*` = nice-mayer; generadores sin diff (`evidencia/h19-merge.txt`).
- **Regresión (`evidencia/h19-regresion.txt`):** entregas 62/102/212/4/2 y núcleo 112/120/544/12/4, 0 fallas, 0 omitidas
  (1.ª corrida de entregas: `testBarrido` rojo por tamaño — partido en `f6e3bb2f`); `ci_pasos.sh` 15/15; `git merge-tree`
  contra `f1c206a5` rc=0. Esquema ×2 (`evidencia/h19-esquema.txt`): `generar_ddl` ×2 sin diff, `aplicar.sql` ×2 base nueva +
  existente rc=0, 0 ERROR.
- Proveedor de pagos = DOBLE declarado (regla 65, P-14); el mayor, `MayorDeDoble`.

## H18 — 2026-12-03 (NUBE, EJEC-10 relevo g): REV-10 8.ª pasada (FAIL @fcdf80a8) — R10-37

- Arranque: esperado el cierre de H17 del relevo f (`1e3fa68c`, REPORTE con H17 verificado) antes de tocar la rama.
- **Defecto (reproducido, `evidencia/h18-r37-rojo.txt`):** con el código de `1e3fa68c`, caso E del informe — cuatro respuestas
  sin desenlace → RETENIDA → el proveedor confirma `exitoso=true` → la orden seguía RETENIDA (5 tests, 3 failed; los 2 controles
  de «sigue retenida» pasaban).
- **Corrección (sin camino paralelo, sin cambio de esquema):** el bloque de éxito de `CU28EmitirDesembolso.anotarRespuesta`
  se EXTRAJO tal cual a `aplicacion/AcreditacionDePago.java` (cerrar intento → `acreditar` → entrega ENTREGADA → outbox
  `entregas.desembolso_acreditado` con `AsientoDeEntrega`) y lo llaman los dos lugares: la orden viva (como antes) y la RETENIDA
  conciliable (`RetencionEnVuelo.conciliable`: RETENIDA + su incidencia de desenlace de R10-33 + cuenta apta según
  `fn_des_cuenta_no_apta` + sin otra referencia ni monto en discusión). `DesembolsoRepositorio.acreditar` recibe los estados de
  origen. El trigger ya admitía `RETENIDA → ACREDITADA` (rama ACREDITADA de `fn_des_validar_cuenta_destino`, vuelve a mirar la
  cuenta). La incidencia de desenlace queda RESUELTA con la referencia. Una retenida por cuenta no apta (R10-18) o cuya cuenta
  dejó de estar apta sigue RETENIDA (comportamiento previo).
- **Idempotencia:** la segunda confirmación encuentra ACREDITADA y no hace nada (`esNuevo=false`, 1 evento, 1 asiento en el doble
  del mayor); `referencia_proveedor` es UNIQUE en la base. **Monto:** `EntradaRespuesta.montoAcreditado` (opcional, contrato
  2.10.0): si difiere, RETENIDA + incidencia `MONTO_NO_COINCIDE` CRITICA, una por referencia (repetir, con o sin monto, no
  acredita). **Otra referencia** sobre ACREDITADA: incidencia `ENTREGA_DUPLICADA` CRITICA, una por referencia. Tipos del
  catálogo existente (`ck_incidencia_entrega_tipo`); la referencia va en `evidencias` armada por la base (`jsonb_build_object`).
- **Verificación:** `*CU28*` 87/0 (`evidencia/h18-r37-verde.txt`, `CU28PagoTardioRetenidaTest` 8/8; R10-23
  `CU28AnulacionProveedorTest`/`CU28AnulacionTimeoutTest`/`CU28DesconocidoAgotadoTest` siguen verdes); `ci_pasos.sh` 15/15
  (`evidencia/h18-ci-pasos.txt`; la 1.ª corrida dio 6d rojo hasta escribir los 5 criterios nuevos en CU-28); regresión
  `--rerun-tasks` (`evidencia/h18-regresion.txt`) entregas 62/102/199/4/2 0 fallas, núcleo 112/120/544/12 0 fallas y
  `testBarrido` 1 falla preexistente (CU-14, H17); esquema (`evidencia/h18-esquema.txt`) `generar_ddl` ×2 sin diff, `aplicar.sql`
  ×2 en base nueva y ×2 en la existente rc=0, humo sin FALLA.
- Dobles declarados (regla 65): el proveedor de pagos (P-14, sin contrato real ni webhook) y el mayor de núcleo (`MayorDeDoble`).

### Asientos (regla 91.6), contra el doble del mayor
- Caso E: 1 evento `desembolso_acreditado` → 1 asiento `AsientoDeEntrega(entrega, neto)` cuyas partidas cuadran (debe = haber,
  `sumaDeSaldos = 0`, aserción de `pagoTardioSobreCuentaAptaAcredita`). Segunda confirmación → 0 asientos nuevos. Reversa: no
  aplica a este cambio (no se revierte un pago; la anulación R10-23 sigue igual y no emite asiento). Redondeo: no hay división;
  el monto viaja tal cual (`Dinero`, escala 2).

## H17 — 2026-12-03 (NUBE, EJEC-10 relevo f): merge de `origin/claude/nice-mayer-29szbv` DENTRO de la rama

- Merge `--no-ff` en `b9548c46` (padres `fcdf80a8` y nice-mayer `d89dcaed`). Los 10 conflictos informados por SYNC se
  reprodujeron exactos. **Lógica de entregas: sin cambios** (el único archivo de entregas tocado a mano es el
  `@DisplayName`/nombre de método de `CU22PozoYMercadoRechazosTest.rechazaRDES09`, por el renumerado de abajo).
- **Prueba de que el merge inverso queda limpio:** `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` → rc=0.
- Archivo por archivo:

| Archivo | Conflicto | Resolución |
|---|---|---|
| `docs/Restricciones.md` | Las dos ramas definían **`R-DES-07`** con reglas distintas (aquí: orden en vuelo RETENIDA, citada por código, `RAISE`, OpenAPI, catálogos y tests; en nice-mayer: «una deducción por entrega y clave», EJEC1) | Ambas filas. La de EJEC1 pasa a **R-DES-09** (fila + comentario del bloque SQL). Sin cambio de predicado ni de índice (`uq_deduccion_entrega_clave`, `ck_deduccion_entrega_clave` intactos). Se eligió renumerar la de nice-mayer por tener menos referencias vivas. |
| `docs/CasosDeUso/CU-22 …` (sin conflicto textual, colisión semántica) | citaba `R-DES-07` = deducción | `R-DES-09` |
| `docs/Seguridad.md`, `planes/00`, `planes/05`, `planes/06` | cifras 196 vs 202 restricciones, 366 vs 363 tablas | **204** restricciones (194 base + 2 EJEC10 + 8 nice-mayer) y **366** tablas; confirmadas por `verificar_boveda.py` («204 restricciones · 366 tablas», TODO OK) |
| `scripts/generar_ddl.py` | dos listas de columnas agregadas | unión de ambas (EJEC10: fondeada_por, titular_usuario_id, verificacion_ref, anulada_*, cancelacion_proveedor_ref, revisa_a_id; nice-mayer: sustituido_en y 4 `clave_idempotencia`); comentario R-DES-07→R-DES-09 |
| `scripts/metadata_enriquecida.json` | `columnas_explicadas` 3989 vs 3966 | **regenerado** (lo escribe `inyectar_metadata.py`, que corre `generar_ddl.py`): 3995 = 3960 base + 29 + 6 |
| `servicios/auditoria/.../catalogo-datos.json` | generado | **regenerado** con `python3 -I scripts/catalogo_de_datos.py --escribir` |
| `sql/15_infra/columnas_agregadas.sql` | generado | **regenerado** con `generar_ddl.py`; contiene todas las líneas de ambos padres (0 faltantes de cada uno) |
| `servicios/nucleo-financiero/.../nucleo-financiero.yaml` | `version` 1.7.0 vs 1.6.0 y changelog: **las dos ramas publicaron un 1.6.0 distinto** (EJEC-7 moneda; EJEC10 B-20) | Se conservan las tres entradas tal como se publicaron (código y `application.yml` las citan por número) y se agrega **1.8.0** (integración, sin cambio de forma ni semántica) por encima de ambas |
| `sql/40_reglas/restricciones.sql`, `apps/backoffice/.../operaciones.json` (generados, sin conflicto) | — | regenerados por `generar_ddl.py` y `generar_catalogo_operaciones.py`; el espejo de backoffice queda al día (eso cierra el rojo R10-34 de `ci_pasos`) |
| `sql/50_verificacion/prueba_humo.sql` (escrito a mano, sin conflicto) | en nice-mayer sola la prueba ya daba **«FALLA · R-AUD-01 57 de 55»**: R9-01/R9-08 sellaron `snapshot_reputacion` y `componente_score` sin subir la cifra; en el merge daba «61 de 59» | cifra 59→**61** con su traza en el comentario (no debilita: la cuenta exacta sigue siendo la aserción) |

- **Verificación:** `ci_pasos.sh` **15/15, «FALLOS: ninguno»** (`evidencia/h17-ci-pasos.txt`). Esquema
  (`evidencia/h17-esquema.txt`): `aplicar.sql` de `fcdf80a8` sobre base → merge ×2 sobre esa base rc=0/rc=0; base nueva ×2
  rc=0/rc=0; `pg_dump --schema-only` base actualizada vs nueva: única diferencia, la **posición** de
  `cierre_diario.moneda` (ALTER sobre base existente vs CREATE en base nueva; mismo tipo, nulabilidad y comentario);
  humo en base nueva **OK=165 FALLA=0**. Regresión Gradle `--rerun-tasks` (`evidencia/h17-regresion.txt`): entregas
  62/102/191/4/2, 0 fallas (191 = 190 + `rechazaRDES09` de nice-mayer); núcleo 112/120/544/12 (contrato 12/0), **`testBarrido`
  1 falla** — `CU14ReversarTransaccion.java` 313 y `CU14ContraAsientoTest.java` 595 líneas: idénticos a nice-mayer (EJEC-7), en
  `fcdf80a8` eran 270 / inexistente → EXTERNAL preexistente, no se toca (fuera del lote; partir un caso de uso de reverso de
  dinero es trabajo de su dueño). `ci_pasos.sh` final sobre HEAD 15/15 (`evidencia/h17-ci-pasos-final.txt`).
- H15.S4.M2 / R10-34: el merge dejó el espejo `apps/backoffice/.../operaciones.json` regenerado por
  `generar_catalogo_operaciones.py` (archivo GENERADO, no editado a mano) y el paso de `ci_pasos` pasa; la microtarea se deja
  A MEDIAS porque su alcance (`apps/*`) lo decide la orquestadora.
- `git pull --rebase` del pedido: se usó `git pull --ff-only` (rebasar un commit de merge lo aplanaría, y el rebase está prohibido).

## H16 — 2026-12-02 (NUBE, EJEC-10 relevo e): REV-10 7.ª pasada (FAIL @d555a895) — R10-33

- **Defecto (reproducido, `evidencia/h16-r33-rojo.txt`):** con el código de `d555a895`, cuatro respuestas de desenlace
  desconocido (null / `SIN_RESPUESTA`) dejaban la orden `RECHAZADA`; la mezcla TIMEOUT + `CUENTA_CERRADA` también; y la base
  no lo frenaba (UPDATE a RECHAZADA como `svc_entregas` con un intento TIMEOUT pasaba). 5 tests, 3 failed; los 2 controles
  (todos «no ejecutada» → RECHAZADA) ya pasaban.
- **Corrección (reusa R10-18/R10-23, sin estado nuevo):** `CU28EmitirDesembolso.anotarRespuesta`: sin siguiente intento y con
  `RetencionDeOrdenRepositorio.llegoAlProveedor` (intento PENDIENTE/TIMEOUT) → `RetencionEnVuelo.agotadaSinDesenlace`: orden
  `RETENIDA` (sigue viva por `uq_orden_desembolso_viva_por_entrega`), incidencia `DESEMBOLSO_RECHAZADO` ALTA del sistema, SIN
  `entregas.desembolso_rechazado`. Liberar = `CU28AnularOrden` (cuatro ojos + step-up) → como llegó al proveedor,
  `ANULACION_PENDIENTE` → solo con la cancelación confirmada → `CANCELADA` (resuelve la incidencia de esa orden con
  `resolverIncidenciaDeDesenlace`). `RECHAZADA` solo si todos los intentos son `FALLIDO` («no ejecutada» documentada).
  Base: `fn_des_validar_cuenta_destino` (R-DES-07, fuente `docs/Restricciones.md`) rechaza pasar a RECHAZADA con un intento
  PENDIENTE/TIMEOUT. OpenAPI 2.9.1 (solo changelog: sin cambio de forma; `/desembolsos/{id}/respuesta` sigue retirada, 410).
  Criterios de CU-28: 4 escenarios Gherkin nuevos.
- **Verde:** `CU28DesconocidoAgotadoTest` 5/5 (correcto: 4 desconocidos → RETENIDA, sin evento, segunda orden frenada,
  anular → ANULACION_PENDIENTE → con confirmación CANCELADA e incidencia resuelta; límite: mezcla → RETENIDA; inválido/negativo:
  todos «no ejecutada» → RECHAZADA con evento y segunda orden permitida; la base rechaza el UPDATE con R-DES-07).
  `*CU28*` 79/79 (`evidencia/h16-r33-verde.txt`). Esquema ×2 idéntico, aplicar ×2 rc=0 sobre base existente, humo 165 OK
  (`evidencia/h16-r33-esquema.txt`). Regresión entregas y núcleo verdes (`evidencia/h16-regresion.txt`). `ci_pasos` 14/15
  (`evidencia/h16-ci-pasos.txt`): solo R10-34.
- **R10-34 / R10-35 (bajas):** fuera del lote (`apps/*`). R10-34: el diff del espejo es idéntico al parche ya entregado
  (`evidencia/h15-apps-backoffice-operaciones.patch`). R10-35: pantallas del portal/backoffice, otra sesión.
- **Proveedor de pagos = DOBLE declarado** (regla 65, P-14): las respuestas se anotan con el caso de uso; no existe webhook ni
  trabajo que reintente.

## H15 — 2026-12-02 (NUBE, EJEC-10 relevo d): REV-10 6.ª pasada (FAIL @f72f4580) — R10-27 (P-25b), R10-28, R10-29, R10-30 y contrato consumidor de R10-26

Plan: `PLAN.md` §H15. Informe: `origin/claude/mvp-rev10-entregas:docs/trabajo/2026-12-02-rev10-entregas/INFORME.md`.
Entorno: `dockerd` en el contenedor, imágenes desde `mirror.gcr.io` re-etiquetadas, Postgres `ejec10-pg` (127.0.0.1:5433)
para jOOQ con `sql/aplicar.sql` rc=0; Testcontainers para las pruebas.

| Hallazgo | Estado | Prueba que lo demuestra | Evidencia |
|---|---|---|---|
| **R10-28** (Media) desenlace desconocido fallaba abierto | CORREGIDO, TESTED — `FALLIDO` solo para `NO_EJECUTADA` (= `DEFINITIVOS` ∪ `CUENTA_INACTIVA`); todo lo demás, `null` incluido, `TIMEOUT` | `CU28DesenlaceDesconocidoTest` (5: sin código y código no listado → TIMEOUT + ANULACION_PENDIENTE; código escrito distinto → TIMEOUT; CUENTA_CERRADA → FALLIDO/RECHAZADA; CUENTA_INACTIVA → FALLIDO/CANCELADA) | `h15-r28-rojo.txt` (3/5 rojos antes) · `h15-r28-verde.txt` (`*CU28*`+`*CU133*` 96/0) |
| **R10-27** (Media) RECHAZADA trabada para siempre | CORREGIDO con P-25b, TESTED — re-registrar la misma cuenta RECHAZADA → `EN_REVISION`; un segundo operador (≠ quien rechazó, ≠ titular) decide con el mismo acto step-up; nueva fila append-only con `revisa_a_id`; la anterior intacta | `CU18RevisionPorSegundoOperadorTest` (7: correcto rechazo→revisión→VERIFICADA; límite mismo operador 403 AP-CU18-15, dos revisiones concurrentes → una; inválido sin step-up, VERIFICADA / RECHAZADA sin pedido → 409, la base rechaza al mismo revisor) | `h15-p25b-r29-r30-rojo.txt` (código viejo: 9/11 rojos) · `h15-p25b-r29-r30-verde.txt` (`*CU18*` 40/40) · `h15-p25b-esquema.txt` |
| **R10-29** (Baja) misma clave concurrente → 409 | CORREGIDO, TESTED — la clave se relee después del `FOR UPDATE` | `CU18VerificacionIdempotenciaTest.mismaClaveConcurrente` (carrera forzada con el lock retenido: `OK:true` + `OK:false`, 1 decisión/bitácora/evento) | ídem |
| **R10-30** (Baja) replay no atado a actor ni cuerpo | CORREGIDO, TESTED — otra persona u otra decisión con la misma clave → 409 AP-CU18-16 sin efecto | `CU18VerificacionIdempotenciaTest.claveDeOtroOperador` / `claveConOtraDecision` | ídem |
| **R10-26** (Media) identidad no emite el acto | NO ES DE ESTE CARRIL (EJEC-13). Lado consumidor fijado: pacto `contratos/pactos/identidad-entregas-step-up-verificar-cuenta-destino.json` + prueba de contrato | `StepUpVerificarCuentaDestinoContratoTest` (contractTest 4/4; rojo con el pacto mutado) | `h15-r26-contrato-consumidor.txt` |

- Contrato `entregas` **2.9.0** (changelog (12)): `EN_REVISION` en `SalidaRegistroCuenta.estado` y `MiCobroCuentaDestino.estado`
  (sin él, el controlador respondía 500 al mapear el enum), 200 documentado en `registrarCuentaDestino`, AP-CU18-15/16.
  Sin acto step-up nuevo: la revisión usa `VERIFICAR_CUENTA_DESTINO` (documentado en el pacto y en la operación).
- Esquema por la fuente única: `docs/entidades/04_entregas_fondo.puml` (`revisa_a_id` FK self UQ NULL, `cuenta_destino_id` IDX,
  `EN_REVISION`), `docs/Restricciones.md` (R-DES-08 ampliado + `uq_verificacion_cuenta_destino_inicial` parcial que
  reemplaza al único por cuenta), `scripts/modelo.py` (override de FK, `CK_AMPLIADOS`), `scripts/generar_ddl.py`
  (`COLUMNAS_AGREGADAS`), `scripts/generar_boveda.py` (override). `generar_ddl.py` ×2 idéntico; `aplicar.sql` ×2 rc=0 sobre
  la base existente; humo 165 OK / 0 FALLA; `verificar_boveda.py` TODO OK.
- `ci_pasos.sh`: **14/15** en verde; FALLA solo «Catálogo de operaciones sin divergencia» por el espejo generado en
  `apps/backoffice/.../operaciones.json`, que este lote no puede tocar (prohibido `apps/*`; el commit fue denegado). El
  parche exacto queda en `evidencia/h15-apps-backoffice-operaciones.patch` (2 líneas: el enum y la descripción).

## H14 — 2026-12-02 (local detenida → retomada y cerrada en la NUBE): R10-23 TIMEOUT, R10-25, REV-13 B6, P-25

Plan: `PLAN.md` §H14. Rojo: `evidencia/h14-rojo.txt` (12 casos, 6 fallas esperadas, código de f7ebd531 con los tests nuevos).

### Retoma en la NUBE (2026-12-02, EJEC-10)
- Entorno: `dockerd` levantado en el contenedor; imágenes desde `mirror.gcr.io` (Docker Hub dio `429 Too Many Requests`),
  re-etiquetadas `postgres:16`, `redis:7.4.2-alpine`, `testcontainers/ryuk:0.11.0`. Postgres para jOOQ en 127.0.0.1:5433
  con `sql/aplicar.sql` rc=0. Worktree `../ejec10` (el checkout principal tenía `gradlew.bat` con CRLF que impedía cambiar de rama).
- `./gradlew :servicios:entregas:integrationTest --tests '*CU28Anulacion*'`: 1.ª corrida 19 tests / 2 fallas — **TEST_BUG**:
  `CU28AnulacionTest.retenida()` fabricaba la RETENIDA con `TIMEOUT` como «fallo conocido» (dependía del defecto R10-23,
  igual que `CU28AnulacionStepUpTest` antes). Se cambió la fixtura a `CUENTA_INACTIVA` sin tocar aserciones. 2.ª corrida
  **19/19 PASS** (Proveedor 6, StepUp 3, Anulacion 7, Timeout 3) → `evidencia/h14-verde-nube.txt`.
- Resultado: H14.S1.M2 (R10-23 TIMEOUT) y H14.S1.M3 (R10-25) → **HECHO** (peldaño TESTED). H14.S2.M2 (B6): código verde,
  falta `step-up-jwt.md` y el contrato 2.8.0.
- **H14.S3.M1 P-25 esquema → HECHO**: `entregas.verificacion_cuenta_destino` (append-only; UQ por cuenta, `jti` y
  `clave_idempotencia`) por la fuente única (`.puml` + `APPEND_ONLY` + narrativa `04_entregas_fondo.md`), R-DES-08 en
  `docs/Restricciones.md` (el titular no decide su cuenta; solo PENDIENTE). `generar_ddl.py` ×2 idéntico; `aplicar.sql`
  ×2 rc=0; humo 165 OK / 0 FALLA, 59 tablas selladas (`evidencia/h14-p25-esquema.txt`).
- **H14.S3.M2–M3 P-25 caso de uso → HECHO** (TESTED): `CU18VerificarPorOperador` + `VerificacionDeCuentaRepositorio`.
  Operador (`BACKOFFICE`, si no 403 AP-CU18-11 antes de la base), titular ≠ operador (AP-CU18-10 y R-DES-08 en la
  base), `Idempotency-Key` (reintento = misma decisión sin escribir; otra cuenta AP-CU18-14), step-up v2
  `VERIFICAR_CUENTA_DESTINO` atado a la cuenta y SIN monto (AP-CU18-08/09), cuenta ya decidida 409 AP-CU18-12,
  VERIFICADA con `verificacion_ref` = decisión y `bloqueada_hasta` = +enfriamiento (91.3.3), fila en
  `comun.bitacora_evento` (CAMBIO_ESTADO, PANEL_ADMIN, sin datos de la cuenta) y evento outbox
  `entregas.cuenta_destino_verificada|rechazada` (solo ids). `CU18VerificacionPorOperadorTest` **11/11 PASS** con rol
  real (`evidencia/h14-p25-caso-de-uso.txt`). Doble declarado: el emisor de la evidencia (identidad aún no la emite).
- **H14.S3.M4 → HECHO**: contrato `entregas` **2.8.0** (`POST /cuentas-bancarias/{cuentaId}/verificacion-operador`,
  `@Permiso("VERIFICACION_RESOLVER")`, `Idempotency-Key`, 201/200/404/409/422/403/401, códigos AP-CU18-08…14) +
  controlador + manejadores 404/409. `VerificacionPorOperadorWebTest` 4/4 y `CuentasBancariasControllerWebTest` 13/13
  (`evidencia/h14-p25-web.txt`).
- **H14.S2.M2 (B6) → HECHO**: 2.8.0 declara INCOMPATIBLE el cambio de `recurso` (= `ordenId`) en `ANULAR_DESEMBOLSO`;
  `docs/auditoria-produccion/contratos/step-up-jwt.md` actualizado (B6 y `VERIFICAR_CUENTA_DESTINO` sin monto) con el
  pendiente explícito de identidad (EJEC-13).
- **H14.S3.M5 → HECHO**: artefactos regenerados (Postman, catálogo de operaciones y de datos, inventario de endpoints,
  barril Dart), bóveda (CU-18 cita R-DES-08 y dos criterios P-25; CU-28 dos criterios R10-23 TIMEOUT), cifras 366 tablas
  / 196 restricciones. `ci_pasos.sh`: 1.ª corrida 3 fallos (corregidos), 2.ª **«FALLOS: ninguno»** (`evidencia/h14-ci-pasos.txt`).

### A medias — estado de la parada local (ANTERIOR a la retoma en la nube; ver arriba)

### H19 (hito) — R10-40 + barrido + R10-41/42/43
- Qué anda: las 9 microtareas HECHO, peldaño TESTED (base real, rol real `svc_entregas`); regresión y gates en verde (ver Completado).
- Qué no anda: la confirmación de pago y de cancelación del proveedor se ejercitó contra un DOBLE (P-14, no existe el aviso firmado);
  el asiento se verificó con `MayorDeDoble`, no con núcleo consumiendo el evento con dos servicios levantados.
- Qué falta exactamente: 10.ª pasada de REV-10 sobre este SHA; repetir el caso J contra el aviso firmado real cuando exista; la
  DECISION_REQUIRED de abajo.
- Dónde quedó: rama `claude/mvp-ejec10-entregas-stepup` (ver SHA en el cierre), compila y todo verde.
- **H14.S1.M2 — R10-23 TIMEOUT.** Qué anda: la prueba `CU28AnulacionTimeoutTest` (3 niveles) está escrita y fue ROJA
  contra el código anterior (`expected TIMEOUT but was FALLIDO` ×2). Qué se cambió: `ReintentoDeDesembolso.DESENLACE_DESCONOCIDO`
  = {TIMEOUT, GATEWAY_TIMEOUT} y `resultadoDelFallo`; `CU28EmitirDesembolso.anotarRespuesta` (dos INSERT/UPDATE) y
  `RetencionEnVuelo.cerrarIntento` graban `TIMEOUT`. Qué no anda / falta: correr `integrationTest --tests '*CU28Anulacion*'`
  en verde; regresión. Efecto colateral ya resuelto en el test: `CU28AnulacionStepUpTest.retenida()` usaba TIMEOUT como
  «fallo conocido» (dependía del defecto); ahora usa `CUENTA_INACTIVA` (código de las semillas) para no llamar al proveedor.
- **H14.S1.M3 — R10-25.** `CU28AnularOrden.pedir`: una ANULACION_PENDIENTE ajena la retoma otro operador (no el emisor,
  AP-CU28-17) con su propia evidencia atada a la orden. Prueba `otroOperadorRetomaLaPendiente` ROJA antes (AP-CU28-15).
  Falta corrida verde.
- **H14.S2.M2 — B6.** `ExigenciaDeStepUp.exigirAtada(dsl, ctx, entregaId, recurso, ...)`: para ANULAR_DESEMBOLSO el
  `recurso` de la atadura es el id de la ORDEN (el consumo del jti sigue registrado contra la entrega). Pruebas:
  `evidenciaDeLaOrdenANoAnulaLaB` y «atada a la entrega (contrato viejo) → AP-CU28-20», rojas antes. Falta: corrida verde,
  `docs/auditoria-produccion/contratos/step-up-jwt.md` (fila de `acto`: recurso = la orden), contrato entregas 2.8.0
  (cambio INCOMPATIBLE de semántica del recurso), avisar a EJEC-13 (solo comentario de `AtaduraDeEvidencia`) y al portal.
- Base para P-25 ya escrita (sin uso todavía): `Acto.VERIFICAR_CUENTA_DESTINO` (AP-CU18-08 requerida / AP-CU18-09
  inválida, códigos aún NO declarados en el OpenAPI), `exigirSinMonto` (sin convivencia), y `EvidenciaDeStepUpJwt` acepta
  una atadura sin monto exigiendo que la evidencia no traiga `monto` ni `moneda`.

### Pendiente H14 — tabla de la parada local (todo lo de entregas quedó HECHO en la nube, ver arriba; sigue abierto solo lo de identidad)
| ID | Qué falta |
|---|---|
| H19 · DECISION_REQUIRED: orden RETENIDA por cuenta no apta (R10-18) o por monto distinto, con pago informado, no tiene camino de operador a ACREDITADA ni a cierre (la incidencia CRITICA queda abierta para siempre) | DECISION_REQUIRED | Pablo / negocio: qué hace una persona con plata pagada a una cuenta que dejó de ser apta o por otro monto; no se inventa el flujo |
| R10-38 (Baja): `intento_desembolso` sin trigger de transiciones (`svc_entregas` conserva UPDATE) | TODO | fuera del lote de H19; esquema |
| H14.S3.M1 | Tabla `entregas.verificacion_cuenta_destino` (append-only; `cuenta_destino_id`, `verificada_por`, decisión, motivo, `jti` UQ, `clave_idempotencia` UQ) en `docs/entidades/04_entregas_fondo.puml` + `APPEND_ONLY` de `modelo.py` + narrativa en `04_entregas_fondo.md`; R-DES-08 en `docs/Restricciones.md` (trigger: el verificador no es el titular) → `generar_ddl.py` ×2 |
| H14.S3.M2 | Prueba unitaria de la atadura sin monto (`EvidenciaDeStepUpJwt`) |
| H14.S3.M3 | `CU18VerificarPorOperador`: operador `BACKOFFICE`, titular ≠ operador, `Idempotency-Key`, step-up `VERIFICAR_CUENTA_DESTINO` (recurso = cuenta, sin monto), PENDIENTE→VERIFICADA con `verificacion_ref` = id del registro y `bloqueada_hasta = ahora + aportaya.cuentas.enfriamiento` (91.3.3), fila en `comun.bitacora_evento` (patrón `aportes/.../AuditoriaRepositorio.java`), evento outbox; pruebas 3 niveles + authz negativa |
| H14.S3.M4 | `POST /cuentas-bancarias/{cuentaId}/verificacion-operador` en `entregas.yaml` 2.8.0 + controlador `@Permiso("VERIFICACION_RESOLVER")` + webTest |
| H14.S3.M5 | Artefactos (Postman, catálogo de operaciones, catálogo de datos, clientes), bóveda CU-18/CU-28, cifras de restricciones |
| H14.S4.M1 | `ci_pasos.sh` (copia en `origin/claude/mvp-ejec7-importe-con-moneda:docs/trabajo/2026-12-01-ejec7-importe-con-moneda/evidencia/ci_pasos.sh`) + regresión `--rerun-tasks` entregas y núcleo |
| Identidad (EJEC-13) | Firmar `VERIFICAR_CUENTA_DESTINO` → `aportaya-entregas` SIN monto ni moneda (hoy `AtaduraDeEvidencia` exige monto para esa audiencia). Sin esto nadie verifica cuentas (falla cerrado) |

### Decisiones y ambigüedades H14 (a confirmar con Pablo)
- A25 · R10-40: el pago confirmado durante `ANULACION_PENDIENTE` gana sobre la anulación (la plata salió: nunca dos pagos);
  si después el proveedor confirma la cancelación, no se mueve nada y se abre `BENEFICIARIO_NO_RECIBIO` CRITICA (tipo existente
  del catálogo; no hay uno de «contradicción») · REV-10 / Pablo.
- A26 · H19: pago informado sobre RECHAZADA → `ENTREGA_DUPLICADA` CRITICA, sin acreditar (la entrega ya se liberó) · REV-10 / Pablo.
- A27 · R10-43: AP-CU28-22 es un 409 nuevo (contrato 2.11.0, compatible); se evalúa antes del step-up para no gastar la evidencia.
- Permiso del verificador: se reusa `VERIFICACION_RESOLVER` (no existe uno de cuentas destino; no se inventa catálogo ni reparto por rol).
- Desenlace desconocido = `TIMEOUT` y `GATEWAY_TIMEOUT` (sin contrato del proveedor, P-14).
- VERIFICAR_CUENTA_DESTINO sin convivencia: es una operación nueva, sin clientes viejos.

### Decisiones y ambigüedades de la retoma en la nube (a confirmar con Pablo)
- P-25 decide **VERIFICADA o RECHAZADA** (no solo verificar): un operador que revisa necesita poder rechazar. Una
  RECHAZADA no se reabre (el titular registra otra cuenta); una decisión por cuenta (UQ en la base).
- `metodo_verificacion` de la cuenta no se toca (queda lo que pidió el titular); la decisión del operador vive en
  `verificacion_cuenta_destino` y `verificacion_ref` apunta a ella.
- Evento `entregas.cuenta_destino_rechazada` NUEVO (el de verificada ya estaba nombrado); ningún consumidor los lee hoy.
- Bitácora con `accion=CAMBIO_ESTADO`, `origen=PANEL_ADMIN` (catálogo existente; no se inventó acción).
- Falta (no pedida, se registra): una **bandeja** de cuentas PENDIENTES para el operador (hoy necesita el `cuentaId`); y
  la pantalla del backoffice.

### No cubierto
- H20: no se rehicieron con el generador corregido los ejemplos versionados con UUID de formato válido pero valor corrido (el bug también
  corría tramos sin romper el formato); las pantallas no los distinguen por valor, y regenerarlos pisaría escenarios curados.
- H20: los conteos de la integradora no coinciden del todo con los míos: humo «166 OK» vs 165 aquí (el mismo archivo da 165 en H19 y en
  ambos padres) y regresión «1409» vs 1405 (`auditoria:contractTest` es NO-SOURCE). No pude reconciliar la diferencia; las dos corridas
  tienen 0 FALLA / 0 fallas.
- H20: E2E y goldens de Flutter no se corrieron (fuera de `test:front`; las goldens no corren en CI).
- H19: proveedor DOBLE (P-14) para pago y cancelación; núcleo no consumió `desembolso_acreditado` (mayor = `MayorDeDoble`).
- H19: migración en caliente de órdenes que ya estén `RETENIDA` con pago informado por el camino viejo de R10-40 (quedaron sin
  salida antes de este cambio): no hay script de reparación; esas órdenes siguen el camino de la DECISION_REQUIRED.
- H19: la humo de `sql/50_verificacion` no es re-ejecutable sobre la misma base (27 FALLA por `duplicate key` en la 2.ª corrida,
  idéntico en nice-mayer sola: `evidencia/h19-esquema.txt`); preexistente, fuera del lote.
- H19: UI (portal/backoffice) que muestre AP-CU28-22 y la incidencia `BENEFICIARIO_NO_RECIBIO`: no corrida.
- H18: confirmación del proveedor solo contra el doble (P-14: no hay webhook ni contrato real); núcleo no se levantó para consumir
  el `desembolso_acreditado` del pago tardío (asiento verificado contra `MayorDeDoble`). Pago confirmado sobre `ANULACION_PENDIENTE`:
  sin cambios (anota el pago y abre CRITICA, como en R10-23); si el proveedor después rechaza la cancelación la orden vuelve a
  RETENIDA con la referencia anotada y la re-confirmación con esa misma referencia SÍ se acredita, pero ese recorrido completo no
  tiene prueba propia. Webhook real, UI y `dart analyze`: no corridos.
- H16 (R10-33): el desenlace desconocido se ejercitó anotando respuestas con el caso de uso y un proveedor DOBLE (no hay webhook ni trabajo de reintento real); la incidencia del sistema no se miró en una pantalla (R10-35). No se probó una base con órdenes RECHAZADA históricas con intentos TIMEOUT (la regla nueva es solo en UPDATE: no las toca). en la retoma en la nube
- P-25 contra `identidad` REAL: no emite `VERIFICAR_CUENTA_DESTINO` sin monto (EJEC-13). Se probó contra el doble del
  emisor con el validador y JWKS de producción. Tampoco gateway ni backoffice.
- Las pruebas de P-25 no tienen «rojo antes» (operación nueva: no había código que fallara); el rojo de B6/R10-23/R10-25
  está en `evidencia/h14-rojo.txt`.
- No hay prueba de concurrencia real (dos operadores a la vez) de P-25; la barrera es `SELECT … FOR UPDATE` + UQ por
  cuenta/jti/clave (cubierta la de clave, cuenta y jti en serie).
- `dart analyze` del cliente (sin SDK en la nube).

### Entorno de esta parada (local, anterior)
Corrió en la Mac de Pablo (no en la nube). Se usó un Postgres propio (`ejec10-pg`, 127.0.0.1:55441) para jOOQ: ya
eliminado. Se corrió `./gradlew --stop` al cerrar. Nada de este trabajo queda corriendo.

## Completado

| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| H20.S1.M1–M4 | Integración 25 destrabada: merge `--no-ff` de nice-mayer `53d7c5f6b`; `uuidDe` sin signo (rojo 5/9 → verde 9/9); `consultarEntrega.fondeadaPor` válido; todos los gates verdes | `yarn test:front` · `yarn lint` · `yarn typecheck` · `ci_pasos.sh` · gradle `--rerun-tasks` · `git merge-tree` | PASS · `evidencia/h20-*.txt` (test:front 14/14, ci 15/15, regresión 1405/0, merge-tree rc=0) |
| H19.S1.M1–M4 | **R10-40**: pago confirmado durante `ANULACION_PENDIENTE` → ACREDITADA una vez (asiento que cuadra, anulación sin efecto); repetida, concurrente, otra referencia, cancelación confirmada después (409 AP-CU28-16 + CRITICA), monto distinto y cuenta no apta → RETENIDA; RECHAZADA + pago anotado | `integrationTest --tests '*CU28*'` | PASS · `evidencia/h19-r40-rojo.txt` (10/11 rojos antes) · `evidencia/h19-r40-verde.txt` (98/0; 13/13) |
| H19.S2.M1–M2 | **R10-42** recupero resuelto al acreditar y sin «recupero» con cuenta apta; **R10-43** emitir frenado con 409 AP-CU28-22 mientras haya pago sin conciliar | ídem | PASS · `evidencia/h19-r40-verde.txt` |
| H19.S2.M3 | Contrato entregas 2.11.0, 13 criterios CU-28, Postman regenerado | `bash evidencia/ci_pasos.sh` | PASS 15/15 · `evidencia/h19-ci-pasos.txt` |
| H19.S3.M1 | **R10-41**: merge `--no-ff` de nice-mayer `f1c206a5`; humo 61 = 57 + 4; metadata regenerada; ciclo-central = nice-mayer | `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` | PASS rc=0 · `evidencia/h19-merge.txt` |
| H19.S3.M2 | Regresión entregas + núcleo, `ci_pasos`, esquema ×2 | gradle `--rerun-tasks` + ci_pasos + aplicar ×2 | PASS · `evidencia/h19-regresion.txt` · `evidencia/h19-esquema.txt` |
| H18.S1.M1–M3 | **R10-37**: la RETENIDA por desenlace con pago confirmado sobre cuenta apta queda ACREDITADA con 1 evento y asiento que cuadra; repetida no duplica; monto/referencia distinta → incidencia CRITICA sin mover plata | `./gradlew :servicios:entregas:integrationTest --tests '*CU28*'` | PASS 87/0 · `evidencia/h18-r37-rojo.txt`, `evidencia/h18-r37-verde.txt` |
| H18.S2.M1 | Contrato entregas 2.10.0 (`montoAcreditado`), Postman y catálogos regenerados, criterios CU-28 | `bash evidencia/ci_pasos.sh` | PASS 15/15 · `evidencia/h18-ci-pasos.txt` |
| H18.S3.M1 | Regresión entregas + núcleo y esquema ×2 | gradle `--rerun-tasks` + `generar_ddl`/`aplicar.sql` ×2 | PASS entregas 62/102/199/4/2; núcleo 0 fallas salvo `testBarrido` preexistente (CU-14) · `evidencia/h18-regresion.txt`, `evidencia/h18-esquema.txt` |
| H16.S1.M1–M2 | **R10-33**: agotar intentos con desenlace desconocido deja la orden RETENIDA (sin evento de rechazo ni segunda orden); se libera solo con cancelación confirmada | `integrationTest --tests '*CU28*'` | rojo 3/5 antes, PASS 79/79 · `evidencia/h16-r33-{rojo,verde}.txt` |
| H16.S2.M1 | R-DES-07 en la base: no RECHAZADA con intento PENDIENTE/TIMEOUT | `generar_ddl.py` ×2 + `aplicar.sql` ×2 + humo + test con `svc_entregas` | PASS · `evidencia/h16-r33-esquema.txt` |
| H16.S2.M2 | OpenAPI 2.9.1 + criterios CU-28 | `ci_pasos.sh`, `verificar_criterios.py` | 14/15 (solo R10-34) · `evidencia/h16-ci-pasos.txt` |
| H16.S3.M1 | Regresión entregas + núcleo `--rerun-tasks` | `./gradlew ... --rerun-tasks` | PASS 62/102/190/4/2 y 112/119/528/4 · `evidencia/h16-regresion.txt` |
| H15.S1.M1–M2 | **R10-28**: un fallo del proveedor fuera de «no ejecutada» (o sin código) se graba TIMEOUT y la anulación queda ANULACION_PENDIENTE | `integrationTest --tests '*CU28*' --tests '*CU133*'` | rojo 3/5 antes, PASS 96/0 · `evidencia/h15-r28-{rojo,verde}.txt` |
| H15.S2.M1 | Esquema P-25b (`revisa_a_id`, `EN_REVISION`, uq parcial, R-DES-08) sin deriva | `generar_ddl.py` ×2 + `aplicar.sql` ×2 + humo | PASS · `evidencia/h15-p25b-esquema.txt` |
| H15.S2.M2–M3 | **R10-27 / P-25b**: RECHAZADA → re-registro → EN_REVISION → segundo operador decide; quien rechazó 403; una revisión concurrente gana | `integrationTest --tests '*CU18*'` | rojo 9/11 en código viejo, PASS 40/40 · `evidencia/h15-p25b-r29-r30-{rojo,verde}.txt` |
| H15.S3.M1–M2 | **R10-29** misma clave concurrente → la decisión; **R10-30** clave de otro operador u otra decisión → 409 AP-CU18-16 | ídem | ídem |
| H15.S4.M1 | **R10-26 (consumidor)**: pacto identidad→entregas del acto sin monto + prueba de contrato | `contractTest --rerun` | PASS 4/4, rojo con el pacto mutado · `evidencia/h15-r26-contrato-consumidor.txt` |
| H15.S5.M1 | Regresión entregas | `./gradlew :servicios:entregas:check webTest integrationTest contractTest testBarrido --rerun-tasks` | PASS 62/102/185/4/2 · `evidencia/h15-regresion.txt` |
| H0.S1.M1 | Línea de base de `entregas` en `dev`: 49/65/76 verdes | `./gradlew :servicios:entregas:test webTest integrationTest` | PASS · `evidencia/h0-base-entregas.txt` |
| H1.S1.M1–M2 | **R1**: quien autorizó la entrega y quiere emitir su orden recibe **422 AP-CU22-04** y no se crea orden; otra persona emite y queda en `entrega_fondo.ejecutada_por`; la base lo respalda (`ck_entrega_segregacion`) | `integrationTest --tests '*CU28SeparacionYRetencionTest*'` | rojo antes (`evidencia/h1-rojo-antes.txt`), PASS después (`evidencia/h1-h3-verde-despues.txt`) |
| H1.S2.M1–M2 | **R2**: el servidor decide la retención desde el fondeo del pozo de **esa** entrega (`FONDEADO`, sin pendiente, misma moneda, cubre el neto). Entrega sin fondeo + `saldoRetenido:true` del cliente → **422 AP-CU28-04**; pozo fondeado + `saldoRetenido:false` → la orden sale | ídem + `webTest` | rojo antes, PASS después |
| H1.S3.M1–M2 | **B1**: `aportes` 422 `AP-CU21-05` → **AP-CU22-12 PERIODO_SIN_OBLIGACIONES** (no reintentable); caída sigue siendo AP-CU22-06; otro 422 o cuerpo ilegible sigue siendo «no respondió» | `test --tests '*FondeoSinObligacionesTest*' '*AdaptadoresDelPozoTest*'` | rojo antes con el código de `dev` (`evidencia/h1-b1.txt`), PASS después |
| H1.S4.M1–M2 | **B2/B4**: segunda orden viva con otra clave → **409 AP-CU28-09** con el esquema `Error`, `detalle.ordenId`, texto UTF-8 («única»), sin `R-DES-01`; reintento con la misma clave → misma orden, `esNueva:false`, una fila | `integrationTest` + `webTest` | rojo antes (excepción cruda de la base), PASS después |
| H1.S5.M1–M2 | **B3**: cada transición (fondeo con faltante, completado, autorización, acreditación) escribe su fila en `historial_estado_entrega` con autor, en la misma transacción | `integrationTest` | rojo antes (0 filas), PASS después (3 filas) |
| H1.S5.M3 | `historial_estado_entrega` **append-only** por la fuente única (trigger + `REVOKE UPDATE, DELETE` a `svc_entregas`) | `generar_ddl.py` ×2 + `psql` | PASS · `evidencia/h1-h2-esquema.txt` |
| H2.S1.M1 | Tabla `entregas.evidencia_step_up_entrega` (append-only, `uq_..._jti`) y `fondeo_entrega.fondeada_por` (expandir) por la fuente única | ídem | PASS |
| H2.S2.M1–M3 | **Step-up en el servidor** para `autorizarEntrega` y `emitirOrdenDesembolso`: JWT validado (firma JWKS, `exp` sin margen, `iss`, `aud`, `sub`, `proposito=ADMIN`, `acr=mfa`) y `jti` consumido **una vez, dentro de la transacción del acto y con el contexto ya fijado**; si el acto revierte, la evidencia no se gasta | `integrationTest --tests '*CU22StepUpTest*' '*CU28StepUpTest*'` | PASS (3 niveles) |
| H2.S3.M1 | **Step-up en `aprobarRetiro`** (aprobar y rechazar), códigos AP-CU11-02/07, consumo en `evidencia_mfa_consumida`, después del chequeo de reintento | `:servicios:nucleo-financiero:integrationTest --tests '*CU11AprobacionStepUpTest*'` | rojo con el control vaciado (4/7), PASS después · `evidencia/h2-h3-nucleo.txt` |
| H3.S1.M1–M2 | `GET /entregas/{id}` (bruto, deducciones línea por línea, neto, moneda, fondeo con quién/cuándo, autorizó, ejecutó, orden viva, `puedoAutorizar/puedoEmitir`) y `GET /entregas` (bandejas `POR_AUTORIZAR`/`POR_EMITIR` o `estados`, cursor `(fechaProgramada, id)` sin solapes, AP-CU22-15, 404 AP-CU22-16) | `integrationTest` + `webTest` | PASS |
| H3.S2.M1 | `GET /billetera/retiros/{id}`: destino **enmascarado**, titular y si coincide, último cambio de cuenta, enfriamiento `VIGENTE/CUMPLIDO`, `puedeDecidir`; lectura en `comun.registro_acceso_datos`; otro participante no la ve (RLS) | `integrationTest --tests '*CU11ConsultarRetiroTest*'` + `webTest --tests '*RetiroPorIdWebTest*'` | PASS |
| H4.S1.M1 | Contratos: `entregas` **2.3.0** y `nucleo-financiero` **1.6.0**, ambos **compatibles** (solo se agrega), con convivencia y códigos documentados | generación del servidor + suites | PASS |
| H4.S1.M3 | Postman (colección + humo) y catálogo de operaciones regenerados; segunda corrida idéntica | `python3 scripts/generar_postman.py`, `generar_catalogo_operaciones.py` ×2 | PASS · `evidencia/h4-artefactos.txt` |
| H5.S1.M1 | Regresión final de los dos servicios tras el último cambio | `./gradlew :servicios:entregas:check webTest integrationTest :servicios:nucleo-financiero:check integrationTest` | PASS · entregas 54/78/100 + barrido 2; núcleo 109/118/524 + barrido 4; cobertura OK |
| H5.S1.M2 | Este reporte | `python3 .claude/hooks/report_gate.py --self-test` | PASS (salida abajo) |
| H5.S1.M3 | Rama publicada y aviso a la orquestadora (lote 1) | `git ls-remote origin claude/mvp-ejec10-entregas-stepup` | PASS (salida abajo) |
| H6.S1.M1–M2 | **B-33**: registrar una cuenta (CU-18) ya no pone la entidad financiera en `usr=` del MDC; autorizar y emitir ya no loguean `neto=`/`monto=`; una prueba falla si vuelve a aparecer un importe, número, entidad, titular o documento en la bitácora de `bo.aportaya.entregas` | `webTest --tests '*CuentasBancariasControllerWebTest*'` + `integrationTest --tests '*CU28BitacoraSinDatosTest*'` | rojo antes, PASS después · `evidencia/h6-b33.txt` |
| H6.S2.M1–M2 | **R4-17**: repetir `POST /entregas/pozo-completo` devuelve el fondeo guardado **sin escribir**; el refondeo es `POST /entregas/{id}/refondeo` (ENTREGA_EJECUTAR, Idempotency-Key, idempotente por estado, historial + evento `entregas.pozo_refondeado` con quién lo pidió) y se rechaza con **AP-CU22-17** si la entrega ya está autorizada (el monto firmado no cambia); la saga usa el refondeo explícito | `integrationTest --tests '*CU22RefondeoTest*' '*CU133*'` + `webTest --tests '*RefondeoWebTest*'` | rojo antes, PASS después · `evidencia/h6-r417.txt` |
| H6.S3.M1–M3 | **B-34** `GET /entregas/mi-cobro?grupoId=`: el beneficiario ve SOLO su entrega (estado, bruto, deducciones por línea, neto, moneda, fecha prevista) y su cuenta **enmascarada**; otro del mismo grupo no ve nada ajeno; quien no integra → **403 AP-CU22-19**; `grupos` caído → **503 AP-CU22-18** sin leer ni dejar rastro; la lectura deja fila en `comun.registro_acceso_datos` (para eso, política nueva `pol_registro_acceso_datos_propio`: solo INSERT con consultor = afectado = sesión; fabricar el rastro de otro y leer el registro siguen rechazados) | `integrationTest --tests '*CU22MiCobroTest*'` (6, rol real) + `test --tests '*ParticipacionPorHttpTest*'` (4, pacto) + `webTest --tests '*MiCobroWebTest*'` (3) | rojo antes (ruta ausente; violación RLS del rastro), PASS después · `evidencia/h6-b34.txt` |
| H6.S4.M1 | Contrato `entregas` **2.4.0** (compatible), clientes Angular/Dart, Postman, catálogo de operaciones y ejemplos simulados regenerados; segunda corrida idéntica; backoffice compila | generadores ×2 + `yarn turbo run typecheck --filter=@aportaya/backoffice` | PASS · `evidencia/h6-b34-artefactos.txt` |
| H6.S4.M2 | Gherkin de negocio en `CU-22` (mi cobro ×3, refondeo ×3, segundo factor ×2), `CU-28` (segundo factor ×3, bitácora sin datos) y `CU-11` (segundo factor ×2), cada uno con su prueba del mismo nombre | `python3 scripts/verificar_criterios.py` · `verificar_boveda.py` | PASS · «Sin divergencias entre la boveda y el codigo» · `evidencia/h6-ci-pasos.txt` |
| H6.S5.M1–M2 | `ci_pasos.sh` con el árbol commiteado; lo que encontró (catálogo de datos desactualizado por las tablas del lote 1; `*_STEP_UP_EXIGIDO_DESDE` sin valor en Compose) corregido | `bash ci_pasos.sh` | PASS · «FALLOS: ninguno» · `evidencia/h6-ci-pasos.txt` |
| H6.S5.M3 | Regresión con `--rerun-tasks` tras el último cambio: entregas 112/58/85 + barrido 2; núcleo 524/109/118 + barrido 4; 0 fallos, 0 errores, 0 omitidas; `check` (formato, cobertura) OK | `./gradlew :servicios:<svc>:check webTest integrationTest testBarrido --rerun-tasks` | PASS · `evidencia/h6-regresion.txt` |
| H7.S1.M1–M3 | **R10-01 (BLOQUEANTE)**: la orden de desembolso solo va a una cuenta DEL BENEFICIARIO de la entrega (título cedido → comprador; si no, titular del turno publicado por grupos y que siga siendo el beneficiario). Cuenta ajena → **422 AP-CU28-12**; titular sin confirmar → **AP-CU28-13** (falla cerrado). La base lo repite (`fn_ent_usuario_beneficiario` + R-DES-02): el INSERT directo a una cuenta ajena se rechaza | `integrationTest --tests '*CU28TitularDelDestinoTest*'` (6, rol real, incluye cesión) | rojo antes (`h7-r1001-rojo.txt`), PASS después (`h7-r1001-verde.txt`) |
| H7.S2.M1 | **R10-02**: la autodeclaración del titular ya no verifica: el pedido queda registrado (método cerrado a los tres de CU-18, AP-CU18-07) y la cuenta sigue PENDIENTE, sin evento de verificada | `integrationTest --tests '*CU18VerificacionDeclaradaTest*'` + `webTest` | rojo antes (`h7-r1002-rojo.txt`), PASS después |
| H7.S3.M1–M2 | **R10-03**: la evidencia step-up se ata al servicio (`aud` propio), al acto, al recurso (entrega u orden) y al monto+moneda; otra entrega/orden, otro monto, otro acto, v1 sin atadura o la audiencia del otro servicio → AP-CU22-14 / AP-CU28-11 / AP-CU11-07 | `*CU22StepUpAtaduraTest*`, `*CU11AprobacionStepUpTest*` | rojo con la atadura vaciada (4/4 y 1/8), PASS después (`h7-r1003-*.txt`, `h7-nucleo-verde.txt`) |
| H7.S4.M1 | **R10-06**: `GET /entregas/{id}` y `GET /entregas` dejan una fila en `comun.registro_acceso_datos` por persona afectada (consultor, afectado, cantidad, IP); sin titular confirmado: detalle **503 AP-CU22-20**, bandeja la omite y la cuenta en `omitidasSinTitular`. Cierra H6.S4.M3 | `integrationTest --tests '*CU22LecturaDeEntregasTest*'` + `webTest` | rojo con la escritura apagada (`expected: 2 but was: 0`), PASS (`h7-r1006.txt`) |
| H7.S5.M1 | **R10-04**: tope duro de la convivencia en el código (2026-12-15T00:00:00Z) en entregas y núcleo: una fecha posterior no arranca | `test --tests '*TopeDeConvivenciaTest*'` (×2) | PASS |
| H7.S5.M2 | **R10-05**: el refondeo respeta su `Idempotency-Key` (tabla append-only `pedido_refondeo`, índice único): 2 disparos = 1 evento; la misma clave en otra entrega → AP-CU22-21 | `integrationTest --tests '*CU22RefondeoIdempotenteTest*'` | rojo con el control apagado (`expected: 1 but was: 2`), PASS (`h7-r1005.txt`) |
| H7.S5.M3 | **R10-07**: núcleo valida la evidencia de operador con el JWKS real en TODO perfil (bean `EvidenciaDeOperadorJwt`, fuera del `SegundoFactor` por perfil) | `integrationTest --tests '*ArranqueTest*'` (perfil test) | PASS |
| H7.S5.M4 | **R10-09**: entregas **2.5.0** y núcleo **1.7.0** declaran los cambios de semántica como INCOMPATIBLES con corte y aviso; contrato step-up v2 propuesto a identidad (`docs/auditoria-produccion/contratos/step-up-jwt.md`) | generadores ×2 + `ci_pasos.sh` | PASS (`h7-artefactos.txt`) |
| H7.S5.M5 | Bajas: **R10-08** el camino de aprobación sin clave pasa por el step-up; **R10-11** `puedeDecidir=false` sin RETIRO_APROBAR; R10-10/12/13 registradas abajo | `*CU11ConsultarRetiroTest*` + `*RetiroPorIdWebTest*` | PASS (`h7-r1011.txt`) |
| H8.S1.M1–M2 | **R10-14**: las cuentas VERIFICADA autodeclaradas de antes vuelven a PENDIENTE por una corrección GENERADA (`sql/15_infra/correccion_r1014_cuentas_autodeclaradas.sql`, patrón GU-17), con su fila en `comun.bitacora_evento` (motivo, fecha, antes/después); la base ya no acepta VERIFICADA sin `verificacion_ref` (`ck_cuenta_benef_verificada_ref`) y el trigger R-DES-02 la exige para pagar | guion sobre base vieja (ced6d9ea) + `integrationTest --tests '*CU28CuentaHeredadaTest*'` | ANTES 1 VERIFICADA autodeclarada → DESPUÉS PENDIENTE + 1 rastro; 2.ª corrida 0 filas; emitir a esa cuenta → AP-CU28-02 (`h8-r1014-base-con-historia.txt`) |
| H8.S2.M1 | **R10-16**: el corte del step-up es configuración validada al arrancar (vacía, sin zona o ilegible → no arranca; INFO con la fecha efectiva), sin tope en el código; runbook `docs/operacion/step-up-corte.md` | `test --tests '*TopeDeConvivenciaTest*'` (×2) | PASS 2/2 y 2/2 |
| H8.S2.M2 | **R10-16**: `GET /desembolsos/estado-de-las-firmas` da al portal el corte, si sigue la convivencia, la evidencia exigida, cuántas entregas vivas esperan a su titular y si hay verificador de cuentas (hoy no) | `webTest --tests '*EstadoDeLasFirmasWebTest*'` + `integrationTest` | PASS |
| H8.S3.M1 | **R10-17**: `fn_ent_usuario_beneficiario` vive en `entregas` (se retira de `aportes`); entregas no lee ni ejecuta nada del esquema de otro servicio | grep + suites | PASS (`h8-r1017.txt`) |
| H9.S1.M1–M3 | **REV-13 M1**: autorizar y emitir exigen una sesión de OPERADOR (rol `BACKOFFICE`) y lo comprueban en el servicio ANTES de la base: un participante con permiso o con evidencia ADMIN v2 válida recibe **403 AP-CU22-22 / AP-CU28-14** (antes, 500 por la política de fila) y nada se gasta | `integrationTest --tests '*CU22ActorOperadorTest*'` + `webTest` | rojo antes (DataAccessException), PASS después; regresión entregas 135/61/91/2 (`h9-actor-operador.txt`, `h9-ci-regresion.txt`) |
| H10.S1.M1–M3 | El mismo control en **núcleo**: aprobar y rechazar un retiro exigen sesión de OPERADOR (`BACKOFFICE`) comprobada antes de la base; un participante con permiso o evidencia ADMIN v2 válida → **403 AP-CU11-17** (antes, «AP-CU11-01 esa orden no existe» de la política de fila) | `:servicios:nucleo-financiero:integrationTest --tests '*CU11AprobacionStepUpTest*'` + `webTest` | rojo antes, PASS después; regresión núcleo 528/111/119/4 (`h10-*.txt`) |
| H11.S1.M1–M5 | **R10-18**: una orden en vuelo cuya cuenta destino dejó de estar apta ya NO se acredita ni se reintenta: queda **RETENIDA** con incidencia del sistema (CRITICA si el proveedor informó pago), la entrega no se da por entregada y no sale `desembolso_acreditado`; la base lo impide con cualquier rol (trigger R-DES-02 también en `UPDATE OF estado`); la corrección R10-14 deja RETENIDA, con rastro y conteo, las órdenes vivas hacia las cuentas que degrada; **anulación** `POST /desembolsos/{ordenId}/anulacion` (operador, ENTREGA_EJECUTAR, step-up `ANULAR_DESEMBOLSO`, cuatro ojos también en la base, idempotente) → CANCELADA y la entrega admite otra orden; una RETENIDA con pago informado no se anula (AP-CU28-16) | `integrationTest --tests '*CU28OrdenEnVuelo*' --tests '*CU28Anulacion*'` + `webTest --tests '*AnulacionDeOrden*'` + guion de base con historia | 4/4 rojas antes; 4/4 + 7/7 + 4/4 PASS; base con historia: ENVIADA→RETENIDA, NOTICE 1→0, la base rechaza acreditar (`h11-*.txt`, 91.6 en `h11-dinero-91-6.txt`) |
| H11.S1.M6–M7 | (descubiertas) las semillas de dev no corrían desde R10-01 (faltaba la réplica `turno_del_grupo`): sembrada desde el participante del grupo; `prueba_humo.sql` con el nombre nuevo del índice | `psql -f 61_dev/sembrar_dev.sql` ×2 + humo | rc=0 ×2, conteos iguales; humo 165 OK (`h11-base-nueva-semillas-humo.txt`) |
| H12.S1.M1–M2 | **R10-20**: sin la variable `*_STEP_UP_EXIGIDO_DESDE` entregas y núcleo NO arrancan (ni `application.yml` ni el compose desplegado traen fecha por omisión); el comentario de `ExigenciaDeStepUp` nombra la ruta real | `test --tests '*TopeDeConvivenciaTest*'` (×2 servicios) + arranques `SpringBootTest` | rojo antes en los dos, PASS después (`h12-sin-omision.txt`) |
| H12.S1.M3 | `ci_pasos.sh` + regresión `--rerun-tasks`: núcleo 528/112/119/4 y entregas 146/62/95/2, 0 fallas (la 1.ª corrida encontró un mensaje del trigger menos claro —PRODUCT_BUG— y se corrigió sin tocar la prueba) | comandos | PASS (`h11-ci-regresion.txt`) |
| H13.S1.M1–M2 | **R10-21**: anular con evidencia v2 REAL (JWKS, `EvidenciaDeStepUpJwt` de producción) ya no da 500: el CHECK del acto se amplió por la fuente (`.puml` + `CK_AMPLIADOS`); el `jti` queda consumido con `ANULAR_DESEMBOLSO`; reusado o de otro acto AP-CU28-20, sin evidencia AP-CU28-19. Núcleo no tiene el hueco (su almacén no tiene CHECK de acto) | `integrationTest --tests '*CU28AnulacionStepUpTest*'` | rojo antes (violates check constraint), 2/2 PASS (`h13-rojo.txt`) |
| H13.S2.M1–M2 | **R10-23** (nunca dos pagos): una RETENIDA que llegó al proveedor se anula solo con su cancelación CONFIRMADA (puerto `CancelacionDeDesembolso`, llamada fuera de la transacción, clave por orden); sin respuesta → `ANULACION_PENDIENTE` (viva, la entrega no admite otra orden); rechaza → RETENIDA + incidencia CRITICA (AP-CU28-21); pago tardío → nunca una segunda orden (AP-CU28-16); la base exige `cancelacion_proveedor_ref` (R-DES-07). Producción: sin proveedor (P-14) siempre «no se sabe» | `integrationTest --tests '*CU28AnulacionProveedorTest*'` + `webTest` | rojo reproducido sobre 93fccb49; 5/5 PASS, web 202/409 PASS (`h13-*.txt`, 91.6 en `h13-dinero-91-6.txt`) |
| H13.S2.M3 / H13.S3.M1 | Contrato 2.7.0 y artefactos; `ci_pasos.sh` «FALLOS: ninguno»; regresión `--rerun-tasks`: entregas 153/62/96/2 y núcleo 528/112/119/4, 0 fallos | comandos | PASS (`h13-ci-regresion.txt`) |
| H14.S1.M1–M3 | **R10-23 TIMEOUT / R10-25**: un `TIMEOUT`/`GATEWAY_TIMEOUT` del proveedor se graba `TIMEOUT` (no FALLIDO) y la anulación pasa por ANULACION_PENDIENTE; otro operador que no emitió puede retomar una ANULACION_PENDIENTE con su propia evidencia | `integrationTest --tests '*CU28Anulacion*'` (nube) | rojo antes (`h14-rojo.txt`), 19/19 PASS (`h14-verde-nube.txt`) |
| H14.S2.M1–M2 | **REV-13 B6**: la evidencia de `ANULAR_DESEMBOLSO` se ata a la ORDEN (la de A no anula B); contrato 2.8.0 lo declara INCOMPATIBLE; `step-up-jwt.md` al día | ídem | rojo antes, PASS |
| H14.S3.M1 | **P-25 esquema**: `verificacion_cuenta_destino` append-only (UQ cuenta/jti/clave) + R-DES-08 | `generar_ddl.py` ×2, `aplicar.sql` ×2, humo | idéntico, rc=0 ×2, 165 OK/0 FALLA (`h14-p25-esquema.txt`) |
| H14.S3.M2–M3 | **P-25 caso de uso**: operador BACKOFFICE ≠ titular verifica/rechaza con step-up sin monto, idempotencia, enfriamiento, bitácora y evento; matriz negativa | `integrationTest --tests '*CU18VerificacionPorOperador*'` | 11/11 PASS rol real (`h14-p25-caso-de-uso.txt`) |
| H14.S3.M4 | **P-25 HTTP**: `POST /cuentas-bancarias/{id}/verificacion-operador` con `VERIFICACION_RESOLVER` | `webTest --tests '*VerificacionPorOperadorWebTest*'` | 4/4 PASS (`h14-p25-web.txt`) |
| H14.S3.M5 | Artefactos, bóveda, cifras | `bash ci_pasos.sh` | «FALLOS: ninguno» (`h14-ci-pasos.txt`) |
| H14.S4.M1 | Regresión de la rama | `./gradlew :servicios:{entregas,nucleo-financiero}:{check,webTest,integrationTest,testBarrido} --rerun-tasks` | entregas 62/100/169/2, núcleo 112/119/528/4, 0 fallas/omitidas; `ci_pasos.sh` final «FALLOS: ninguno» (`h14-regresion.txt`) |

## A medias

### H18 (hito) — R10-37
- Qué anda: las 5 microtareas HECHO; R10-37 TESTED en entregas con base real y rol real (ver Completado).
- Qué no anda: el gate de regresión de núcleo sigue con `testBarrido` rojo (CU-14, preexistente, ver H17.S3.M2); la confirmación
  del proveedor se ejercitó contra un DOBLE.
- Qué falta exactamente: 9.ª pasada de REV-10 sobre este SHA; cuando exista el aviso firmado del proveedor (P-14), repetir el
  caso E contra él; núcleo consumiendo `desembolso_acreditado` en runtime.
- Dónde quedó: `claude/mvp-ejec10-entregas-stepup`, compila, regresión de entregas verde.

### H17.S3.M2 — regresión tras el merge de nice-mayer

> **SUPERADO 2026-12-07 (HECHO):** regresión entregas y núcleo 0 fallos, `testBarrido` núcleo 4/0, esquema ×2 exit 0 — ver `PLAN.md` H17.S3.M2 y `../2026-12-07-conciliacion-planes/evidencia/h17s3m2-*.txt`. Lo de abajo es el estado histórico.
- Qué anda: entregas `check webTest integrationTest contractTest testBarrido --rerun-tasks` verde (62/102/191/4/2); núcleo
  test 112, webTest 120, integrationTest 544, contractTest 12, todas 0 fallas; esquema ×2 sin deriva; humo 165/0; `ci_pasos` 15/15.
- Qué no anda: `:servicios:nucleo-financiero:testBarrido` 1 falla (tamaño de archivo) en `CU14ReversarTransaccion.java` (313) y
  `CU14ContraAsientoTest.java` (595).
- Qué falta exactamente: que el dueño de CU-14 (EJEC-7 / nice-mayer) parta esas dos clases por debajo de 300 líneas en
  nice-mayer; llega solo a esta rama con el próximo merge. No se corrige acá (fuera del lote; nice-mayer ya está rojo igual).
- Dónde quedó: `claude/mvp-ejec10-entregas-stepup`, compila; los dos archivos son byte a byte los de nice-mayer.

### H16 (hito) — gate `ci_pasos` por R10-34
- Qué anda: las 5 microtareas de H16 HECHO (R10-33 corregido y TESTED, regresión verde).
- Qué no anda: `ci_pasos.sh` 14/15 por el espejo `apps/backoffice/.../operaciones.json` (R10-34), igual que en H15.
- Qué falta exactamente: lo mismo que H15.S4.M2 (aplicar el parche desde una sesión con permiso sobre `apps/*`).
- Dónde quedó: rama `claude/mvp-ejec10-entregas-stepup`, compila, regresión verde.

### H15.S4.M2 — Contrato 2.9.0 y artefactos generados

> **SUPERADO 2026-12-07 (HECHO):** `ci_pasos.sh` 15/15 «FALLOS: ninguno» — `../2026-12-07-conciliacion-planes/evidencia/h15s4m2-ci-pasos.txt`. Lo de abajo es el estado histórico.
- Qué anda: OpenAPI 2.9.0, Postman, catálogo de operaciones (auditoría) y de datos, criterios de la bóveda; `ci_pasos.sh` 14/15 `exit=0`; webTest de AP-CU18-15/16 y del 200 EN_REVISION.
- Qué no anda: el paso «Catálogo de operaciones sin divergencia» queda rojo: el espejo `apps/backoffice/src/app/rutas/sistemas/operaciones/dominio/operaciones.json` no se actualizó (lote sin `apps/*`; commit denegado).
- Qué falta exactamente: aplicar `evidencia/h15-apps-backoffice-operaciones.patch` (2 líneas) o correr `python3 scripts/generar_catalogo_operaciones.py`, desde una sesión con permiso sobre `apps/*`.
- Dónde quedó: rama `claude/mvp-ejec10-entregas-stepup`, compila y la regresión de entregas está verde.

### H4.S1.M2 — Clientes generados (Angular / Dart)

> **SUPERADO 2026-12-07 (HECHO):** `dart analyze` del cliente de entregas con Flutter 3.44.8: 0 errores, 1 warning generado — `../2026-12-07-conciliacion-planes/evidencia/h4s1m2-dart-analyze-entregas.txt`. Lo de abajo es el estado histórico.
- Qué anda: los cuatro clientes se generan (`generarClienteAngular`/`generarClienteDart` de `entregas` y `nucleo-financiero`); los
  barrels Dart versionados suman las exportaciones nuevas; **el backoffice compila contra los clientes Angular nuevos**
  (`corepack yarn turbo run typecheck --filter=@aportaya/backoffice` → 4/4 tareas, EXIT 0).
- Qué no anda: no se corrió `dart analyze` sobre el cliente Dart ni sobre `apps/movil`.
- Qué falta exactamente: en una máquina con Flutter, `cd clientes/dart/entregas && dart analyze` (ídem `nucleo-financiero`) y el
  `flutter analyze` de `apps/movil` (la app no usa estas operaciones; `saldoRetenido` pasa a `deprecated` en el modelo Dart).
- Dónde quedó: rama `claude/mvp-ejec10-entregas-stepup`; clientes en `clientes/` (generados, ignorados salvo los barrels).

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H15 · espejo generado `apps/backoffice/src/app/rutas/sistemas/operaciones/dominio/operaciones.json` del contrato 2.9.0 (`ci_pasos` «Catálogo de operaciones sin divergencia» en rojo hasta aplicarlo) | BLOQUEADO (alcance: `apps/*` prohibido en este lote) | quien sea dueño de `apps/*` u orquestadora: `git apply evidencia/h15-apps-backoffice-operaciones.patch` o `python3 scripts/generar_catalogo_operaciones.py` |
| R10-26: identidad emite `VERIFICAR_CUENTA_DESTINO` → `aportaya-entregas` sin monto (también para la revisión P-25b) + prueba de contrato del lado PRODUCTOR contra `contratos/pactos/identidad-entregas-step-up-verificar-cuenta-destino.json` | TODO (EJEC-13) | sin eso nadie verifica ni revisa una cuenta en producción (falla cerrado) |
| R10-31: identidad documenta `recurso = la orden` para ANULAR_DESEMBOLSO | TODO (EJEC-13) | — |
| Portal/backoffice: bandeja de cuentas `EN_REVISION` y cliente con el enum nuevo | TODO (`apps/**`) | la sesión del portal |
| Contrato REAL de cancelación con el proveedor de pagos (hoy el adaptador de producción contesta siempre «no se sabe») | DECISION_REQUIRED (P-14) | Pablo / Tesorería al integrar el proveedor; sin él, una orden que llegó al proveedor queda ANULACION_PENDIENTE |
| R10-22: identidad emite la evidencia v2 con el acto `ANULAR_DESEMBOLSO` | fuera de este trabajo | EJEC-13 |
| **Antes de desplegar**: cargar `ENTREGAS_STEP_UP_EXIGIDO_DESDE` y `NUCLEO_STEP_UP_EXIGIDO_DESDE` en Coolify (R10-20: sin ellas los servicios no arrancan) | TODO | quien despliega |
| Pantalla de anulación (`anularOrdenDesembolso`) y estado RETENIDA en la bandeja del backoffice | TODO (otra sesión, `apps/**`) | la sesión del backoffice |
| P-25 decidido por Pablo (operador de backoffice con step-up v2): implementado en entregas 2.8.0. Falta que **identidad** firme `VERIFICAR_CUENTA_DESTINO` → `aportaya-entregas` SIN monto ni moneda | TODO (EJEC-13) | Sin eso ninguna cuenta queda VERIFICADA (falla cerrado). Confirmar con Pablo el permiso reusado (`VERIFICACION_RESOLVER`) |
| B6: el portal pide la evidencia de anulación con `recurso` = `ordenId` (2.8.0) | TODO (portal + EJEC-13) | Sin el cambio, anular con evidencia atada a la entrega → AP-CU28-20 |
| Bandeja de cuentas PENDIENTES para el operador y su pantalla | TODO (no pedido) | otra microtarea en entregas + backoffice |
| Fecha del corte del step-up (**P-18**) | DECISION_REQUIRED | Pablo; se cambia por variable sin release (`docs/operacion/step-up-corte.md`) |
| Pantalla del portal con `GET /desembolsos/estado-de-las-firmas` y `evidenciaMfa` en sus firmas | TODO (otra sesión, `apps/**`) | la sesión del portal/backoffice |
| R10-15 (identidad acepta aud de núcleo + ADMIN sin acto) | fuera de este trabajo | EJEC-13 |
| `identidad` emite la evidencia step-up v2 (aud por servicio, `acto`, `recurso`, `monto`, `moneda`) | TODO (carril de identidad) | Sin ella, desde el 2026-12-15 no se puede autorizar, emitir ni aprobar con evidencia. Contrato propuesto en `step-up-jwt.md` §v2 |
| `grupos` publica `turnos[].titularUsuarioId` (pacto `grupos-entregas-turnos-asignados` v2) | TODO (carril de grupos) | Sin él, toda emisión manual se rechaza (AP-CU28-13) y las lecturas del operador omiten la entrega (AP-CU22-20) |
| Verificar `grupos` real para `GET /grupos/participaciones` (pacto `grupos-entregas-participaciones`) | TODO | stack con `grupos`; hoy se probó contra un servidor HTTP local que sirve los ejemplos del pacto y contra el OpenAPI real de `grupos` |
| Retención en el **mayor** de `nucleo-financiero` como fuente de R2 | DECISION_REQUIRED (A1) | Tesorería + dueño de núcleo: publicar una consulta del saldo por pagar del periodo; hoy la fuente es el fondeo afirmado por `aportes` |
| Portal: mandar `evidenciaMfa`, usar `GET /entregas*` y `GET /billetera/retiros/{id}` | TODO (otra sesión, `apps/**`) | la sesión del portal |
| Verificación contra `identidad` real (no el doble) y con gateway | TODO | stack completo (guion de ejec5) + un operador con TOTP |

## Evidencia

Índice de `evidencia/` (H19: `h19-r40-rojo.txt` · `h19-r40-verde.txt` · `h19-ci-pasos.txt` · `h19-merge.txt` · `h19-regresion.txt` · `h19-esquema.txt`; lote 3: `h7-r1001-rojo.txt` · `h7-r1001-verde.txt` · `h7-r1002-rojo.txt` · `h7-r1002-verde.txt` ·
`h7-r1003-rojo.txt` · `h7-r1003-r1004-entregas-verde.txt` · `h7-r1003-nucleo-rojo.txt` · `h7-nucleo-verde.txt` ·
`h7-r1005.txt` · `h7-r1006.txt` · `h7-r1011.txt` · `h7-artefactos.txt` · `h7-esquema.txt` · `h7-dinero-91-6.txt` ·
`h7-ci-pasos.txt` · `h7-regresion.txt`; lote 4: `h8-r1014-base-con-historia.txt` · `h8-r1017.txt` · `h8-artefactos.txt` ·
`h8-ci-pasos.txt` · `h8-regresion.txt`). Lotes 1 y 2: `h0-base-entregas.txt` · `h1-h2-esquema.txt` · `h1-rojo-antes.txt` · `h1-b1.txt` ·
`h1-h3-verde-despues.txt` · `h2-h3-nucleo.txt` · `h4-artefactos.txt` · `h6-b33.txt` · `h6-r417.txt` · `h6-b34.txt` ·
`h6-b34-artefactos.txt` · `h6-ci-pasos.txt` · `h6-regresion.txt`.

```text
$ ./gradlew :servicios:entregas:integrationTest --tests "*CU28SeparacionYRetencionTest*"   # ANTES, rol real svc_entregas
R2 · ... saldoRetenido=true, AP-CU28-04 FAILED      Expecting code to raise a throwable.
R2 · ... saldoRetenido=false FAILED                 ErrorDeNegocio: El saldo de la entrega no esta retenido
R1 · ... AP-CU22-04 y ninguna orden FAILED          Expecting code to raise a throwable.
B2/B4 · ... AP-CU28-09 FAILED   was: IntegrityConstraintViolationException ... "uq_orden_desembolso_entrega_viva"
B3 · ... tres filas de historial FAILED             Expected size: 3 but was: 0
R1 · CORRECTO · ... ejecuto FAILED                  expected: <uuid> but was: null
9 tests completed, 6 failed · EXIT 1

$ ./gradlew :servicios:entregas:check :servicios:entregas:webTest :servicios:entregas:integrationTest \
            :servicios:nucleo-financiero:check :servicios:nucleo-financiero:integrationTest     # FINAL
entregas          test=54 webTest=78 integrationTest=100 testBarrido=2  failures+errors=0
nucleo-financiero test=109 webTest=118 integrationTest=524 testBarrido=4 failures+errors=0
jacocoTestCoverageVerification OK · spotlessCheck OK · BUILD SUCCESSFUL · EXIT 0

$ ./gradlew :servicios:nucleo-financiero:integrationTest --tests "*CU11AprobacionStepUpTest*"   # control vaciado = dev
7 tests completed, 4 failed · EXIT 1      (después: 7/7 PASS)

$ python3 scripts/generar_ddl.py (x2) → SEGUNDA CORRIDA IDENTICA
$ psql -f sql/aplicar.sql   # base existente rc=0 · base nueva rc=0 · sembrar.sql x2 rc=0 · sembrar_dev rc=0
$ psql -f sql/50_verificacion/prueba_humo.sql → 166 OK, 0 FALLA (57 tablas selladas)
svc_entregas UPDATE historial: false · DELETE: false · INSERT: true · UPDATE evidencia: false
$ python3 scripts/verificar_boveda.py → TODO OK · verificar_seguridad.py → TODO OK · verificar_criterios.py → rc 0
$ python3 scripts/verificar_pruebas_web.py → rc 0 · verificar_contratos_limites.py → rc 0
$ python3 .claude/hooks/report_gate.py --self-test → report_gate self-test: 14 PASS, 0 FAIL
$ python3 .claude/hooks/plan_status.py --path docs/trabajo/2026-12-01-ejec10-entregas-stepup/PLAN.md → TOTAL: 25/26 microtareas HECHO (96.2%)
$ git ls-remote origin claude/mvp-ejec10-entregas-stepup → f53aa7344516e115df87ab2f4a961fbc83d1a5c5 refs/heads/claude/mvp-ejec10-entregas-stepup

# --- Lote 2 (H6) ---
$ ./gradlew :servicios:entregas:integrationTest --tests '*CU22MiCobroTest*'   # ANTES de la politica, rol real
... registro_acceso_datos ... ERROR: new row violates row-level security policy for table "registro_acceso_datos"
$ (despues) CU22MiCobroTest 6/6 PASS · ParticipacionPorHttpTest 4/4 PASS · MiCobroWebTest 3/3 PASS
$ bash ci_pasos.sh   (arbol commiteado d3e9edbe) → todos los pasos exit=0 · FALLOS: ninguno
$ regresion --rerun-tasks → entregas 112/58/85/2 · nucleo 524/109/118/4 · failures+errors=0 · BUILD SUCCESSFUL
$ python3 .claude/hooks/plan_status.py --path .../PLAN.md → 37/39 microtareas HECHO (94.9%)

# --- Lote 3 (H7, REV-10) ---
$ integrationTest --tests '*CU28TitularDelDestinoTest*'   # ANTES (esquema nuevo, servidor viejo)
5 tests completed, 4 failed   (el emisor manda a SU cuenta: DataAccessException en vez de AP-CU28-12, ...)
$ (despues) CU28TitularDelDestinoTest 6/6 · CU18VerificacionDeclaradaTest 3/3 (antes 3/3 rojo: «VERIFICADA») ·
  CU22StepUpAtaduraTest 4/4 (antes 4/4 rojo) · CU11AprobacionStepUpTest 8/8 (antes 1 rojo) ·
  CU22RefondeoIdempotenteTest 3/3 (antes «expected: 1 but was: 2») · CU22LecturaDeEntregasTest 6/6 (antes «expected: 2 but was: 0»)
$ bash ci_pasos.sh   (arbol commiteado) → todos los pasos exit=0 · FALLOS: ninguno
$ regresion --rerun-tasks → entregas 130/61/87/2 · nucleo 527/111/118/4 · failures+errors=0 · BUILD SUCCESSFUL
$ psql -f sql/aplicar.sql → base nueva rc=0 · base existente rc=0 · humo 165 controles OK, 0 FALLA, 58 tablas selladas
$ python3 .claude/hooks/plan_status.py --path .../PLAN.md → 51/52 microtareas HECHO (98.1%)

# --- Lote 4 (H8, REV-10 2.a pasada) ---
$ guion: esquema VIEJO ced6d9ea + cuenta VERIFICADA autodeclarada -> aplicar.sql nuevo x2
ANTES: VERIFICADA metodo=DECLARACION_TITULAR cuentas=1 · DESPUES: PENDIENTE ... cuentas=1 · rastro CAMBIO_ESTADO origen=MIGRACION
0 cuentas VERIFICADA · UPDATE a VERIFICADA sin referencia -> ck_cuenta_benef_verificada_ref · 2.a corrida: 0 filas
$ CU28CuentaHeredadaTest 2/2 (emitir a la cuenta heredada -> AP-CU28-02, 0 ordenes) · TopeDeConvivenciaTest 2/2 x2 · EstadoDeLasFirmasWebTest 2/2
$ bash ci_pasos.sh (arbol commiteado) → FALLOS: ninguno
$ regresion --rerun-tasks → entregas 133/61/89/2 · nucleo 527/111/118/4 · failures+errors=0
$ python3 .claude/hooks/plan_status.py --path .../PLAN.md → 57/58 microtareas HECHO (98.3%)
```

### Dinero (regla 91.6) — lote 3: ver `evidencia/h7-dinero-91-6.txt` (desembolso al beneficiario, refondeo idempotente)

### Dinero (regla 91.6)
1. **Asientos generados**: ninguno. Emitir la orden, autorizar y aprobar un retiro no escriben en el mayor; el asiento
   `ENTREGA` nace al acreditarse el desembolso (webhook del proveedor, P-14, fuera de este trabajo). Nada de lo cambiado calcula
   ni mueve importes: R2 compara `confirmado + mutual + empresa ≥ neto` con `Dinero` exacto (sin `float`).
2. **Idempotencia ejercitada**: misma clave → misma orden, `esNueva:false`, una fila (`reintentoIdempotente`); misma clave sin
   evidencia nueva → misma orden, sin pedir otra firma (`reintentoIdempotenteNoPideOtraFirma`); aprobación de retiro con la
   misma clave → el recibo (`reintentoIdempotente`, núcleo); jti reusado → AP-CU22-14 / AP-CU11-07.
3. **Cuadre**: sin cambios en el mayor (no aplica).
4. **Reversa**: no aplica (no hay asiento). La regla de reversa se respeta en el esquema: historial y evidencias son
   append-only (UPDATE/DELETE revocados y con trigger).
5. **Redondeo**: no se divide ni se redondea nada en este trabajo.

### Seguridad (regla 90.6)
- Amenazas: un operador con ambos permisos autoriza y paga (R1); el cliente afirma una retención que no existe (R2); sesión
  robada firma una entrega o un retiro (B-20); reuso de una evidencia; lectura de cuentas de destino sin rastro.
- Controles (archivo): `CondicionesDeEmision.java` (R1, R2, orden viva) + `ck_entrega_segregacion` en la base;
  `ExigenciaDeStepUp.java` + `EvidenciaDeStepUpJwt.java` + `uq_evidencia_step_up_entrega_jti`; `StepUpDeAprobacion.java` +
  `SegundoFactorStepUp.validarDeOperador`; `LecturaDeRetiroRepositorio.registrarLectura`; permisos con `@Permiso`/
  `@PermisoAlternativo`; RLS de `orden_retiro`/`instrumento_fondeo`.
- Pruebas negativas: sin token 401, rol insuficiente o de otro módulo 403, mismo operador autoriza y emite 422, otro
  participante no ve el retiro ajeno (RLS, rol real), evidencia de otro / de RETIRO / ajena / vencida / sin MFA / reusada,
  campo no declarado 400.
- Riesgo residual: ver abajo.

### Saltos entre servicios (regla 98.8)
No hay saltos nuevos. B1 cambia solo cómo `entregas` interpreta la respuesta que ya pedía a `aportes`
(`GET /aportes/periodos/{id}/recaudo`), probado contra un servidor HTTP local real (correcto, 422 propio, 422 ajeno, cuerpo
ilegible, caída). La evidencia step-up se valida con el JWKS público de `identidad` sin llamarla (contrato `step-up-jwt.md`).

## No cubierto
- H15: la corrección de esquema P-25b se aplicó sobre una base existente SIN filas históricas de `verificacion_cuenta_destino` (el índice único viejo no admitía duplicados, así que el cambio de índice no puede fallar por datos; no se ejercitó con filas).
- H15: la revisión P-25b se probó con el emisor de evidencia DOBLE (identidad real no emite el acto: R10-26); sin gateway ni portal.
- H15: R10-28 no cambia el reintento automático tras un intento `TIMEOUT` (sigue reintentando y, agotados los intentos, la orden pasa a RECHAZADA y libera la entrega): ver Riesgos.
- H15: no se regeneró la bóveda de Obsidian (`generar_boveda.py` reescribe notas de otros módulos con deriva previa ajena); `verificar_boveda.py` TODO OK.
- `identidad` real emitiendo la evidencia (se usó un doble que firma con un JWKS real), gateway y backoffice: no se levantaron.
- `dart analyze` del cliente Dart (sin SDK).
- R10-01/R10-06 contra `grupos` REAL: la réplica con `titularUsuarioId` se ejercitó con la fixtura y con el consumidor
  leyendo el ejemplo del pacto v2; el productor no existe todavía.
- R10-03 contra `identidad` REAL y en runtime cruzado (tres servicios con un JWKS): BLOCKED; probado con el doble del
  emisor y la validación de producción de cada consumidor.
- R10-04/R10-16: la métrica `step_up_ausente_total` con alerta que sugirió REV-10 NO se hizo; queda el WARN en bitácora y
  la fecha efectiva en el log de arranque y en `GET /desembolsos/estado-de-las-firmas`.
- R10-14 en TEST/producción REAL: la corrección se probó sobre una base sintética con el esquema anterior; el conteo
  antes/después en TEST lo corre quien despliega (`select count(*) ... where estado_verificacion='VERIFICADA' and verificacion_ref is null`).
- R10-10 (BAJA, no barato): `mi-cobro` usa lo que `grupos` lista; quien está en un grupo finalizado recibe 403 porque grupos
  solo lista participaciones vigentes. Arreglarlo es del contrato de `grupos` (listar también las cerradas), no de entregas.
- R10-12 (INFO): fondear y autorizar puede hacerlo la misma persona; no se agregó control (R-SEG-04 no lo pide).
- R10-13 (INFO): `%n` literal y `usr=` no-UUID en la bitácora: no son datos financieros, sin cambio.
- `mi-cobro` contra `grupos` real: la pertenencia se probó con un doble declarado (lambda en la integración, servidor HTTP
  local en la prueba del adaptador). Si `grupos` devuelve participaciones en estado RETIRADO/EXPULSADO, hoy cuentan como
  «integra» (el adaptador no filtra por `estado`): la persona vería su entrega histórica — a confirmar con negocio.
- `turnoNumero` de `mi-cobro` va siempre `null` (la réplica no guarda el número); la app debe usar `turnoId`.
- La regla «fondeador ≠ autorizador» que sugería R4-01 «si aplica»: no se agregó (no la pidió la orquestadora); `fondeada_por`
  ya permite hacerla.
- R10-18: la anulación NO le avisa al proveedor (no hay integración, P-14); si el proveedor paga después de anulada, la
  orden sigue CANCELADA y se abre una incidencia CRITICA (probado), pero la plata ya salió: el recupero es manual.
- R10-18 en TEST real: la corrección se probó sobre una base sintética (esquema `a507d7f5` + semillas); el conteo en TEST lo
  da el NOTICE `R10-18: ordenes de desembolso en vuelo retenidas: N` de `aplicar.sql`.
- La bóveda generada (`docs/Modelos/Entidades/**`, `scripts/generar_boveda.py`) está desfasada en TODO el repositorio
  (identidad, grupos, transparencia…), no solo en entregas: no se regeneró (fuera de alcance; no está en CI). La nota de
  `orden_desembolso` todavía nombra el índice viejo `uq_orden_desembolso_entrega_viva`.
- Prueba de contrato productor de `aportes` para el 422 `AP-CU21-05` (no es mi servicio).

## Desvíos del plan
- **D-H20-1:** el `git pull --rebase` del primer push intentó linealizar el merge (conflicto en un commit de EJEC-11); se abortó al instante (`git rebase --abort`, HEAD intacto, el push ya había subido el merge `b19d7d8d0` tal cual). Después, como en D-H19-2: `git fetch` + ancestro (fast-forward) antes de cada push. Ningún force, ningún rebase.
- **D-H20-2:** `consultarEntrega.json` se corrigió en el campo roto en vez de regenerarlo entero, para no pisar el escenario de error curado.
- H19 (D-H19-1): `CU28AnulacionProveedorTest` l.159 afirmaba el `ANULACION_PENDIENTE` colgado tras un pago sobre cuenta no apta;
  `TEST_BUG` por cambio de requisito declarado (R10-40): pasa a `RETENIDA`, el resto del test intacto.
- H19 (D-H19-2): `git pull --rebase` con el merge local intentó linealizar los commits de nice-mayer; abortado al instante
  (HEAD intacto). Desde ahí `git fetch` + verificación de fast-forward antes de cada push. Ningún force, ningún rebase aplicado.
- H19 (D-H19-3): barrido de 300 líneas → `PagoSobreOrdenCerrada`, `ContradiccionDelProveedor` y `EscenarioDePagoTardio`; la
  prueba quedó en dos clases. Sin cambio de comportamiento (re-corrida completa verde).
- H19: el checkout principal tenía `gradlew.bat` renormalizado por EOL (impide cambiar de rama); no se forzó: quedó en el
  `git stash` «eol-gradlew-normalizacion» del checkout principal y se trabajó en un worktree.
- H18: además de lo planificado se agregaron 5 escenarios Gherkin a `docs/CasosDeUso/CU-28 ….md` (exigido por
  `verificar_criterios.py`) y se commitearon los generados del contrato (Postman, `catalogo-operaciones.json` y su espejo
  `apps/backoffice/.../operaciones.json`), todos salida de su generador. La evidencia del rojo se sacó con el plan ya escrito.
- H16: el barrido de 300 líneas falló por la corrección (`CU28EmitirDesembolso.java` 304); se reflowaron 3 comentarios del mismo archivo (sin cambio de código) → 299. Queda al límite: el próximo cambio ahí tiene que extraer una pieza.
- H16: además de lo planificado se agregaron 4 escenarios Gherkin a `docs/CasosDeUso/CU-28 ….md` (exigido por `verificar_criterios.py`) y los nombres de prueba se pasaron a Dado/Cuando/Entonces.
- H16: no se abrió estado nuevo de orden: se reusó RETENIDA + ANULACION_PENDIENTE (R10-18/R10-23), como pidió la orquestadora.
- H15: el pedido de revisión P-25b se modeló como **re-registrar la misma cuenta** (sin endpoint nuevo) para no tocar `apps/*` ni abrir contrato; agregado 200 en `registrarCuentaDestino` y `scripts/verificar_pruebas_web.py` saca la operación de `DIVERGENCIA_DE_ESTADO` (ya coincide).
- H15: el commit del espejo generado `apps/backoffice/.../operaciones.json` fue denegado (lote sin `apps/*`); se dejó el parche en `evidencia/`.
- H15: 1.ª corrida `*CU18*` 39/40 — TEST_BUG propio (la aserción de PII miraba también el evento de registro, que lleva el enmascarado por diseño); se acotó al evento de revisión y se agregó una condición (no se debilitó).
- H11 (`bfb9511e`): se commiteó por error un ejemplo AJENO generado (`packages/simulado/ejemplos/aportes/emitirAvisoDePagoSimulado.json`,
  lo recrea el generador del simulado en cada corrida). Retirado en H13 (`64c1774f`).
- Agregado `fondeo_entrega.fondeada_por` (expandir, anulable): sin él no había «quién fondeó».
- CU-28 anota `ejecutada_por` para que la base respalde R1 con el `ck_entrega_segregacion` que ya existía.
- Cifra «363 tablas» → 364 en `README.md` y `planes/*` (la exige `verificar_boveda.py`); `prueba_humo.sql` 55 → 57 sellos.
- `entregas` suma `libs.spring.boot.oauth2` al compilar (ya estaba en ejecución vía `comun-web`) + lockfile regenerado.
- Prueba web `faltaElSaldoRetenido` (400 sin `saldoRetenido`) **reemplazada** porque el contrato 2.3.0 cambia ese requisito
  (R2); en su lugar: sin el campo → 201, `false` → 201, y la regla del servidor la prueba la integración con base real.
- `@RequestBody(required = false)` repetido en el controlador: sin eso un `POST /autorizacion` sin cuerpo daba 415 y el
  cambio dejaba de ser compatible (lo detectó la prueba web existente).
- Gates de CI que obligaron reestructurar (barrido de 300 líneas, SQL concatenado, criterios, trinquete de pruebas web):
  `CondicionesDeEmision` extraída de CU-28; prueba de step-up partida (`BaseDeStepUp`); `RetiroPorIdWebTest` aparte;
  consultas de lectura como texto fijo parametrizado; `emitirOrdenDesembolso` sale de `DIVERGENCIA_DE_ESTADO`.
- Se regeneraron 3 ejemplos de `packages/simulado/ejemplos/` (mis operaciones nuevas). Uno ajeno que el generador también
  escribe (`aportes/emitirAvisoDePagoSimulado.json`) quedó sin commitear: deriva previa de `dev`, fuera de alcance.
- El generador de catálogo escribe `apps/backoffice/.../operaciones.json`: se commiteó por ser artefacto generado listado en
  el alcance («catálogos generados»), sin tocar código del portal.

- H6: `docs/Restricciones.md` (y `sql/40_reglas/restricciones.sql` generado) suma `pol_registro_acceso_datos_propio` sobre una
  tabla de `comun`: no estaba previsto; sin ella la lectura propia no podía dejar rastro con el rol real (hallado por la prueba).
- H6: `scripts/generar_compose.py` + `docker-compose.coolify.yml`: valores de `*_STEP_UP_EXIGIDO_DESDE` (local fijo; desplegado
  `${VAR:-2026-12-15T00:00:00Z}`), exigido por `ci_pasos.sh` paso 6h. Fuera del alcance de archivos declarado, mínimo y causado
  por este trabajo. Ídem `docs/catalogo-de-datos.md` + `catalogo-datos.json` (paso 6i), regenerados.
- H6: los `@DisplayName` de 14 pruebas `rls ·` se reescribieron con el texto de su escenario Gherkin (mismo cuerpo).
- H6: el ejemplo simulado ajeno `aportes/emitirAvisoDePagoSimulado.json` que el generador vuelve a escribir se borró sin commitear.

- H7: tabla nueva `entregas.pedido_refondeo` (append-only) y columna `turno_del_grupo.titular_usuario_id` (expandir):
  cifras citadas 364 → 365 tablas (README, planes/01, 02, 05, 06, 07, 18) y prueba de humo 57 → 58 sellos.
- H7: `fn_ent_usuario_beneficiario` vive en el esquema de reglas (`aportes`, como todas las funciones de
  Restricciones.md) y solo lee tablas de entregas; entregas la llama para usar la MISMA regla que el trigger.
- H7: las pruebas heredadas que no prueban el step-up dejaron la convivencia «9999-12-31» (prohibida por el tope) y usan
  un doble declarado que trata la firma como confirmada; la convivencia se prueba con reloj FIJO (2026-12-10).
- H7: `FixturaDeEntregas.usuario()` toma `codigo_publico` del contador de la corrida (8 hex de un UUID chocaron:
  `uq_usuario_codigo_publico`, TEST_BUG/DATA preexistente que apareció con más usuarios por corrida).
- H7: R10-08 se resolvió haciendo pasar el camino sin clave por el step-up (no se borró: lo usan 10 pruebas).

- H8: R10-16 REEMPLAZA el tope duro de R10-04 por configuración validada (pedido de la orquestadora, fecha de Pablo, P-18).
- H8: `seeders/dev/12-retiro-y-controles.json` (y su SQL generado) suma una `verificacion_ref` SINTÉTICA a las dos cuentas
  de demostración VERIFICADA: sin ella la semilla de dev chocaba con el CHECK nuevo. Fuera del alcance de archivos declarado.
- H8: el estado de las firmas se publica en `/desembolsos/...` y no en `/entregas/...`: el generador agrupa por primer
  segmento y `EntregasController` está al borde de las 300 líneas.

- H9: 32 pruebas heredadas autorizaban o emitían con una sesión PARTICIPANTE (TEST_BUG: un camino imposible en
  producción); ahora firman operadores (`BaseDeEntregas.deOperador`), Riesgos y Tesorería personas distintas.
- H9/H10: el chequeo del actor quedó en entregas (autorizar, emitir) y en núcleo (aprobar, rechazar). 8 pruebas
  heredadas de núcleo aprobaban como participante (TEST_BUG); ahora operadores (`BaseDeBilletera.operadorDe`).

## Riesgos residuales y deuda
- R10-40 · la orden acreditada desde `ANULACION_PENDIENTE` pierde quién pidió la anulación (`anulada_*` a NULL, lo exige el
  CHECK); queda en el texto de resolución de la incidencia de desenlace y en la bitácora del servicio, no en columnas.
- R10-43 · el freno AP-CU28-22 depende de que la incidencia siga abierta: una persona que la resuelva sin conciliar destraba
  la emisión (es la decisión humana que se pide, pero no hay doble control sobre esa resolución).
- R10-37 · la «retenida por desenlace» se reconoce por su incidencia `DESEMBOLSO_RECHAZADO` con `evidencias @> [{ordenId}]`
  (no hay columna de motivo): si alguien borrara esa incidencia la orden ya no se concilia sola (falla cerrado: sigue RETENIDA).
- R10-38 (Baja) sigue abierto: `intento_desembolso` sin trigger de transiciones; no entró en este lote.
- R10-39 · una orden ya ACREDITADA con OTRA referencia solo abre incidencia (no anota el intento): la segunda referencia vive en
  `evidencias` de la incidencia.
- R10-28 · desde 2.9.0 cualquier código de fallo fuera de `NO_EJECUTADA` (o ninguno) es `TIMEOUT`: más órdenes irán a ANULACION_PENDIENTE (falla cerrado, lo buscado). Riesgo preexistente que esto NO cubre: tras `TIMEOUT` el desembolso se reintenta y, agotados los intentos, la orden pasa a RECHAZADA y libera la entrega aunque el desenlace siga desconocido (posible doble pago si el primero se ejecutó). Proponer a REV-10 como hallazgo aparte.
- P-25b · un titular puede pedir revisión una y otra vez (cada RECHAZADA admite una revisión, por otro operador que el último que rechazó): sin tope. A confirmar con Pablo.
- 2.9.0 · `EN_REVISION` es un valor nuevo de enum en dos respuestas: un cliente con enum cerrado sin regenerar falla al leerlo (changelog (12)).
- R10-18 · el estado `RETENIDA` se agrega a los enumerados de estado de orden (entregas 2.6.0): un consumidor con
  enumerado cerrado que no regenere su cliente puede fallar al leerlo. Declarado en el changelog (9).
- R10-20 · desplegar esta versión sin cargar las dos variables deja entregas y núcleo sin arrancar (es lo buscado, 90.3.4).
- **Convivencia**: hasta la fecha de corte, una autorización/emisión/aprobación sin evidencia pasa (con aviso en bitácora).
  Es el estado actual del sistema, no una regresión; el corte es una variable.
- `AP-CU28-08` está repetido desde antes (422 retenida por medida / 410 respuesta manual): anotado en el contrato, no
  renumerado para no romper clientes.
- El mojibake de `TraduccionDeRestricciones` (`Properties.load` en ISO-8859-1) sigue para las DEMÁS reglas traducidas desde
  la base: `plataforma/**` está fuera de alcance. B4 se cerró en `entregas` porque R-DES-01 ya no llega a esa traducción.
- `puedoAutorizar`/`puedoEmitir`/`puedeDecidir` son ayudas de UI: el servidor vuelve a decidir en cada acto.
- **Cierre deliberado del camino del dinero hasta que otros carriles entreguen**: sin `titularUsuarioId` de grupos no
  hay emisión manual; sin verificador de titularidad no hay cuenta VERIFICADA; sin evidencia v2 de identidad no hay firma
  con step-up (y desde el 2026-12-15 tampoco sin ella). Es falla cerrada, no una regresión silenciosa, y está declarado
  en los contratos.
- `mi-cobro` depende de `grupos` en el camino de lectura (un salto, timeout + circuit breaker): si `grupos` cae, la persona no
  ve su cobro (503, falla cerrado). Es una lectura, no el camino del dinero.
- La política nueva sobre `comun.registro_acceso_datos` permite a cualquier sesión de usuario insertar filas «leí mis propios
  datos»: no expone nada, pero alguien podría inflar su propio rastro. Lectura del registro sigue reservada.

## Decisiones y ambigüedades (a confirmar)
- A23 · R10-37: solo la RETENIDA por desenlace (R10-33) se acredita sola con la confirmación del proveedor; la retenida por
  cuenta no apta (R10-18) sigue esperando a una persona aunque la cuenta vuelva a estar apta · REV-10 / Pablo.
- A24 · R10-37: `montoAcreditado` es opcional (si el proveedor no lo informa, se acredita el monto de la orden) y la incidencia
  de monto distinto usa el tipo existente `MONTO_NO_COINCIDE`; la de otra referencia, `ENTREGA_DUPLICADA` · REV-10 / Pablo.
- A21 · H17: colisión de ID `R-DES-07` entre EJEC10 y EJEC1 → la regla de deducción de EJEC1 pasa a `R-DES-09` (la evidencia histórica de EJEC1 conserva el número viejo) · orquestadora / EJEC1 / Pablo.
- A22 · H17: colisión de versión OpenAPI núcleo (dos `1.6.0`) → se agrega `1.8.0` de integración sin renumerar las entradas publicadas · orquestadora / Pablo.
- A19 · R10-33: «rechazo definitivo documentado» = intento `FALLIDO` (lista `NO_EJECUTADA`, que incluye `CUENTA_INACTIVA` reintentable); si todos los intentos son FALLIDO la orden queda RECHAZADA aunque alguno fuera reintentable · Pablo / Tesorería al documentar los códigos del proveedor (P-14).
- A20 · R10-33: la incidencia usa el tipo existente `DESEMBOLSO_RECHAZADO` (severidad ALTA) en vez de crear un tipo «desenlace desconocido» en el catálogo · Pablo.
- A17 · P-25b (decisión de Pablo 2026-12-02, recibida en el pedido de la orquestadora): «pedir revisión» = re-registrar la misma cuenta RECHAZADA; revisión por el MISMO endpoint y el MISMO acto `VERIFICAR_CUENTA_DESTINO` · Pablo.
- A18 · P-25b: el revisor tiene que ser distinto de quien tomó la decisión revisada (la última RECHAZADA), no de todos los que rechazaron antes; sin tope de revisiones · Pablo.
- A19 · R10-28: sin contrato del proveedor (P-14), «no ejecutada» = `CUENTA_INEXISTENTE`, `CUENTA_CERRADA`, `TITULAR_NO_COINCIDE`, `MONEDA_INCOMPATIBLE` (los `DEFINITIVOS` ya existentes) + `CUENTA_INACTIVA` (grabado FALLIDO en las semillas de volumen); comparación exacta · Tesorería / dueño del proveedor (P-14).
- A20 · bitácora del pedido de revisión con `origen = API_PUBLICA` (el catálogo no distingue app móvil/web desde el servidor) · dueño de auditoría.
- A15 · R10-23: «la orden llegó al proveedor» = tiene un intento PENDIENTE o TIMEOUT; sin intento abierto (el proveedor ya
  contestó un fallo) se anula sin preguntarle · Tesorería / dueño del proveedor (P-14).
- A16 · R10-23: el adaptador de producción contesta «no se sabe» siempre (falla cerrado) hasta que exista el contrato del
  proveedor · Pablo.
- A12 · R10-18: sin contra-asiento (el asiento de un desembolso solo viaja al acreditarse); RETENIDA cuenta como viva;
  solo se anula una RETENIDA sin pago informado; anula un operador ≠ quien emitió, con step-up · Pablo / Tesorería.
- A13 · R10-18: SLA de la incidencia `CUENTA_DESTINO_NO_VERIFICADA` = 24 h, **SINTÉTICO** (`aportaya.incidencia-cuenta-destino.sla`) · operaciones.
- A14 · R10-20: el compose desplegado pide la variable sin omisión (`${VAR}`, como los demás secretos obligatorios) · quien despliega.
- A1 · «saldo retenido» = fondeo `FONDEADO` de esa entrega que cubre su neto · Tesorería / dueño de núcleo.
- A2 · Propósito `ADMIN` y audiencia de identidad para los tres actos de operador · seguridad.
- A3 · Convivencia con fecha 2026-12-15T00:00:00Z · **decisión de Pablo**, registrada por la orquestadora (2026-12-02).
- A6 · B-34 difiere de la propuesta de EJEC-3 (`contrato-propuesto-mi-cobro.yaml`): misma ruta y forma; `turnoNumero` siempre
  `null` + `turnoId` agregado (la réplica no tiene número); 403 `AP-CU22-19` en vez de 404 para quien no integra (el
  orquestador admitía 404/403; no integrar es una negativa de permiso, no un recurso ausente); 503 `AP-CU22-18` si `grupos` no responde.
- A11 · R10-14: toda cuenta VERIFICADA sin `verificacion_ref` se considera autodeclarada (nunca existió verificador) ·
  orquestadora / Pablo (P-25).
- A8 · R10-01: «beneficiario» = comprador del título si hubo cesión, si no el titular del turno que publica grupos, y
  solo si ese titular ES el beneficiario de la entrega · Pablo / dueño de grupos.
- A9 · R10-06: sin afectado resoluble la lectura del operador falla cerrada (detalle 503, bandeja omite y cuenta) en vez
  del registro agregado · orquestadora (P-20 como confirmación).
- A10 · R10-03: actos `APROBAR_RETIRO`/`RECHAZAR_RETIRO` separados; el monto atado es lo SOLICITADO en el retiro y el NETO
  en la entrega · Seguridad / dueño de identidad.
- A7 · R4-17: refondear se admite en `BLOQUEADA_POR_FONDO_INCOMPLETO`, `PROGRAMADA` y `LISTA_PARA_ENTREGA`; desde `AUTORIZADA`
  en adelante se **rechaza** (AP-CU22-17) en vez de invalidar la autorización · Tesorería / negocio.
- A4 · «Último cambio de cuenta» = `instrumento_fondeo.verificado_en` · negocio.
- A5 · Separación de funciones con el código existente `AP-CU22-04` (422) también en CU-28.
- Versionado: cambio **compatible** (campos opcionales nuevos, operaciones nuevas, `saldoRetenido` opcional y `deprecated`
  pero aceptado) en vez de versión nueva, porque ningún cliente integrado en `dev` llama hoy a `autorizarEntrega` ni a
  `emitirOrdenDesembolso`, y el portal de retiros sigue funcionando durante la convivencia (regla 96.4.1, 98.1.3).

## Recursos

- H19 (2026-12-03): `dockerd`, contenedor `ejec10-pg` (bases `pasanaku`, `limpia`, `nm`) y daemon de Gradle levantados por esta
  sesión en el worktree `/home/user/wt-ejec10`; se bajan al cerrar.
- H17 (2026-12-03): `dockerd`, contenedor `ejec10-pg` (127.0.0.1:5433) y daemon de Gradle levantados por esta sesión; se
  bajan al cerrar (`./gradlew --stop`, `docker rm -f ejec10-pg`, `dockerd` detenido).
- Al cerrar: contenedor `pg-ejec10` (Postgres para jOOQ) y `dockerd` levantados por esta sesión → se bajan antes de
  terminar (ver el mensaje de cierre).
- Nube (2026-12-02): `dockerd` levantado en el contenedor, Postgres `ejec10-pg` (127.0.0.1:5433) para jOOQ y
  Testcontainers; al cerrar se corrió `./gradlew --stop`, `docker stop ejec10-pg` y se bajó `dockerd`.
