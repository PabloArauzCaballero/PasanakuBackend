> **AVANCE: 65 / 66 — 98,5 %.** H11 (sexta pasada de REV-8, nube 2026-12-02): **R8-27 (Media) corregido a nivel TESTED** — el ataque A3 de REV-8 (reembolso aprobado sobre plata ya devuelta) rojo en HEAD y verde después, con la precondición en la escritura; A1/A2/A4 verdes; R8-28 (Baja) declarado manual. Regresión `aportes` `--rerun-tasks` BUILD SUCCESSFUL (95+229+121+4, 0 fallos) y `ci_pasos.sh` 15/15 «FALLOS: ninguno». Única microtarea no hecha: H7.S1.M2 DESCARTADO. **Pendiente de REV-8, no autoaprobado.**

# Reporte — EJEC8 · B-15: ningún periodo pasaba a ABIERTO después de iniciar el grupo

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec8-apertura-periodo` (desde `dev` `da44e755`)
- Peldaño de evidencia (regla 30), por área:
  - `servicios/grupos` (apertura de periodos): **VERIFIED** — test dirigido contra Postgres real con el rol `svc_grupos`
    (falla antes, pasa después), regresión completa del módulo en verde, y el camino real ejercitado en el stack
    NGINX→gateway→16 servicios→Postgres/Kafka con persistencia comprobada en base. **No** `REGRESSION_VERIFIED` del sistema:
    solo se corrió la regresión de `grupos`, no la de los 15 servicios ni CI.
  - Recorrido del ciclo central: **VERIFIED_FUNCTIONAL** (sin UI; dos corridas con la misma tabla).


## H11 — Sexta pasada de REV-8 (R8-27 Media; R8-28 Baja) — relevo d, nube 2026-12-02 — pendiente REV-8

- H11.S1.M1 HECHO: `./gradlew :servicios:aportes:integrationTest --tests '*CU14ReversaConReembolsoSolicitado*'` en HEAD
  `8d185b3cb` → `6 tests completed, 2 failed` (A3 y segundo reembolso: «Expecting code to raise a throwable»), A1/A2/A4 verdes
  (`evidencia/h11-r8-27-rojo.txt`).
- H11.S1.M2 HECHO: CU-14 en NO_REVERTIBLE escribe la marca del **pago** (`aportes.evento_consumido`, `id_evento=pagoId`,
  consumidor `aportes.transacciones-reversadas.pago-no-aplicado`, append-only, misma transacción, bajo el candado de la
  obligación). `PagoRepositorio.ejecutarReembolso` exige `NOT EXISTS` de esa marca **en el INSERT** del historial
  (precondición en la escritura); `aprobar` traduce el rechazo a AP-CU19-01 «La plata de ese pago ya volvio a la billetera».
  `./gradlew :servicios:aportes:integrationTest --tests '*CU14*' --tests '*CU19*'` → `BUILD SUCCESSFUL`, 61 tests, 0 fallos,
  `CU14ReversaConReembolsoSolicitadoTest` 6/6 (`evidencia/h11-r8-27-verde.txt`).
- H11.S2.M1 HECHO (R8-28, Baja): no se construyó herramienta; el javadoc de CU-14 (`CU14RevertirAporte.java:135`) declara que el
  destrabe es **manual**: no hay caso de uso de reproceso; solo un evento con otro `eventoId` de la misma original lo reaplica
  (`nucleo` emite uno por reversa). La fila `requiereRevision:true` no tiene cierre automático (deuda, abajo).
- H11.S3.M1 HECHO: `./gradlew --continue --rerun-tasks :servicios:aportes:test :servicios:aportes:integrationTest
  :servicios:aportes:webTest :servicios:aportes:testBarrido :servicios:aportes:check` → `BUILD SUCCESSFUL in 1m 50s`; test 95,
  integrationTest 229, webTest 121, testBarrido 4, 0 fallos (`evidencia/h11-regresion-aportes.txt`).
- H11.S3.M2 HECHO: `bash docs/trabajo/2026-12-01-ejec8-apertura-periodo/evidencia/ci_pasos.sh` → 15 pasos `exit=0`,
  `FALLOS: ninguno` (`evidencia/h11-ci-pasos.txt`).

Peldaño de H11: **TESTED** (dirigidos + regresión de `aportes` contra Postgres 16 real de Testcontainers). Sin cambios de
esquema: `sql/` intacto (el paso 5 de `ci_pasos` confirma `generar_ddl.py` sin diff), no hay deriva que verificar. Sin
contrato tocado: el código de error es el AP-CU19-01 existente (`CodigoError.de(19, 1)`), solo cambia el mensaje.

### Evidencia (H11)

```text
$ ./gradlew :servicios:aportes:integrationTest --tests '*CU14ReversaConReembolsoSolicitado*'   (HEAD 8d185b3cb, antes)
CU14ReversaConReembolsoSolicitadoTest > rechaza · A3 secuencial: ... FAILED   Expecting code to raise a throwable.
CU14ReversaConReembolsoSolicitadoTest > rechaza · un segundo reembolso ... FAILED   Expecting code to raise a throwable.
6 tests completed, 2 failed                                         (evidencia/h11-r8-27-rojo.txt)

$ ./gradlew :servicios:aportes:integrationTest --tests '*CU14*' --tests '*CU19*'                 (después)
BUILD SUCCESSFUL in 28s · 61 tests, 0 fallos                        (evidencia/h11-r8-27-verde.txt)

$ ./gradlew --continue --rerun-tasks :servicios:aportes:{test,integrationTest,webTest,testBarrido,check}
BUILD SUCCESSFUL in 1m 50s · test 95 · integrationTest 229 · webTest 121 · testBarrido 4 · 0 fallos
                                                                    (evidencia/h11-regresion-aportes.txt)
$ bash docs/trabajo/2026-12-01-ejec8-apertura-periodo/evidencia/ci_pasos.sh
FALLOS: ninguno                                                     (evidencia/h11-ci-pasos.txt)
```

Base: Postgres 16 de Testcontainers (fresca por JVM); para `generateJooq`, `postgres:16` en 5433 con `sql/aplicar.sql` exit 0.
Docker Hub respondió sin 429. Ninguna corrida descartada en H11.

### Completado / A medias / Pendiente (H11)

- Completado: H11.S1.M1, H11.S1.M2, H11.S2.M1, H11.S3.M1, H11.S3.M2 (5/5, salidas arriba).
- A medias: ninguna.
- Pendiente: revisión independiente de REV-8 sobre H11 (no autoaprobado); DECISION_REQUIRED A11-1 (abajo, Pablo).

### Dinero (regla 91.6) en H11

- Asientos: H11 no genera asientos; `aportes` no toca el mayor (lo escribe `nucleo`). La corrección **impide** un movimiento
  (`aportes.reembolso_ejecutado`) que habría sacado plata ya devuelta.
- Idempotencia: la marca por pago va por `Consumidos.registrar` (`ON CONFLICT DO NOTHING` sobre la clave única); test
  `segundoReembolsoTampoco`: la reversa llega dos veces con otro evento → 1 sola marca.
- Cuadre: A3 deja `monto_pagado=500.00`, cuota `PAGADO`, 0 filas de historial del reembolso y 0 `reembolso_ejecutado`.
- Reversa: sin cambio (la aplica `nucleo`); el reproceso tras destrabar sigue en `CU14ReversaNoAplicadaTest` verde.
- Redondeo: no aplica (no se calcula ningún importe nuevo).

### No cubierto (H11)

- Stack de 16 servicios no re-corrido; listener Kafka real no ejercitado (los tests llaman `procesar` directo).
- Una solicitud **nueva** sobre un pago marcado todavía se registra como SOLICITADO (no mueve plata; su aprobación se
  rechaza, test `segundoReembolsoTampoco`). No se bloqueó en `solicitar` por el límite de 300 líneas de `PagoRepositorio`.
- La regresión corre como superusuario `pasanaku`: el INSERT de la marca en `aportes.evento_consumido` con el rol
  `svc_aportes` se apoya en el GRANT existente (mismo camino que las marcas de R8-24), no se ejercitó con el rol.

### Riesgos residuales y deuda (H11)

- Un reembolso SOLICITADO sobre un pago marcado queda vivo hasta que operaciones lo rechace: el sistema no puede rechazarlo
  solo porque `historial_estado_reembolso.ejecutado_por` es NOT NULL con FK a usuario.
- R8-28: destrabe 100 % manual; la fila `requiereRevision:true` de la bitácora no tiene fila de resolución.

### Decisiones y ambigüedades (H11)

- **A11-1 (DECISION_REQUIRED, Pablo)**: se mantuvo «un reembolso SOLICITADO bloquea la reversa (NO_REVERTIBLE)» y la defensa
  va en la aprobación (opción 2 del INFORME). La alternativa (contar solo EJECUTADOS y dejar que la reversa se aplique) cambia
  la decisión de negocio vigente y tres tests existentes; no se tomó sin confirmación.
- Marca en `aportes.evento_consumido` con `id_evento = pagoId` y consumidor propio: tabla de `aportes`, append-only, sin esquema
  nuevo; `aportes` no tiene SELECT sobre `comun.bitacora_evento`.

## H10 — Quinta pasada de REV-8 (R8-23, R8-24 Media; R8-25, R8-26 Baja) — relevo c, nube 2026-12-02 — pendiente REV-8

INFORME de REV-8: `origin/claude/mvp-rev8-apertura-periodo:docs/trabajo/2026-12-02-rev8-aportes/INFORME.md` (FAIL, 0 Alta,
2 Media, 2 Baja). Lote: solo `servicios/aportes` + `contratos/pactos/aportes-notificaciones-aporte-cobrado.json`. **Sin
cambios de esquema** (`sql/` intacto: no hay deriva que verificar). No se tocó notificaciones, entregas, grupos, identidad ni
`apps/*`. Peldaño de H10: **TESTED** (dirigidos + regresión de `aportes` contra Postgres real en Testcontainers); no se
re-corrió el stack de 16 servicios (ver «No cubierto»), así que no se declara `VERIFIED`.

### Estado de cada hallazgo

| ID | Sev. | Estado | Qué cambió (archivo) | Test que lo prueba |
|---|---|---|---|---|
| R8-23 | Media | **CORREGIDO (TESTED)** | `CU19ReembolsarPago.solicitar` toma `obligaciones.bloquear` (el mismo candado que CU-14 y la compensación) y **recién después** lee el estado del pago; `PagoRepositorio.solicitarReembolso` pasa a `INSERT … SELECT … WHERE estado vigente IN ('ACREDITADO','CONCILIADO')` (vacío → AP-CU19-01 «fue REVERSADO»); `aprobar` bloquea la obligación ANTES de ejecutar y `ejecutarReembolso` exige en su `INSERT` el pago vigente; si no ejecuta y el pago está REVERSADO → AP-CU19-01 | `CU19CarreraConReversaTest` (3): `solicitudPrimero` y `reversaPrimero` con dos transacciones reales en dos hilos (la primera queda abierta hasta que la otra termina o aparece un candado en espera en `pg_locks`), `aprobarSobrePagoReversado` (doble de datos declarado: la fila REVERSADO que dejaba la carrera). La regla de pago vigente vive en `dominio/PagoReembolsable`. **Rojo en HEAD** 3/3 (`h10-r8-23-rojo.txt`: «expected NO_REVERTIBLE but was REVERTIDO», «Expecting code to raise a throwable»), **verde** después (`h10-r8-23-verde.txt`) |
| R8-24 | Media | **CORREGIDO (TESTED)** | `CU14RevertirAporte`: la marca por original se **lee** bajo el candado y se **escribe solo si la reversa se aplica**; `OBLIGACION_INEXISTENTE`, `SIN_PAGO_QUE_COINCIDA` y `NO_REVERTIBLE` dejan UNA fila en `comun.bitacora_evento` (append-only, encadenada por hash) con `entidad='transaccion_reversada'`, `entidad_id=<original>`, `accion='RECHAZO'`, `valor_nuevo={resultado, obligacionId, pagoId, eventoId, requiereRevision:true}` (sin importes ni datos de personas), una por original (marca `aportes.transacciones-reversadas.no-aplicada`); contador `aportes.reversas{resultado}` en el consumidor; el WARN apunta a la bitácora | `CU14ReversaNoAplicadaTest` (6): fila con cada resultado no aplicado, mismo mensaje ×2 → 1 fila (DUPLICADO), otro evento misma original → 1 fila, **reproceso tras destrabar** (reembolso rechazado → la re-entrega se aplica una vez, luego YA_REVERTIDO), aplicada → 0 filas, contador por resultado (`h10-r8-24-dirigidos.txt`). Sin rojo previo: el test usa la API nueva (contador, constante); la ausencia de fila en HEAD la estableció REV-8 por lectura + `conReembolso` |
| R8-25 | Baja | **CORREGIDO (TESTED)**; aviso/recargo = DECISION_REQUIRED | La reversa aplicada emite `aportes.aporte_revertido` por outbox en la misma transacción (`pagoId`, `obligacionId`, `transaccionOriginalId`, `monto`, `moneda`, `estadoDeLaObligacion`); `servicios/aportes/README.md` lo documenta junto con el consumo de `transaccion_reversada` | `CU14ReversaNoAplicadaTest`: aplicada → 1 evento, no aplicada → 0, re-entrega → sigue 1 (`h10-r8-25-dirigidos.txt`) |
| R8-26 | Baja | **CORREGIDO (TESTED)** | Pacto `contratos/pactos/aportes-notificaciones-aporte-cobrado.json` traído **byte a byte** de EJEC-12 (`b58cccfc5`; `cmp` contra `origin/claude/mvp-ejec12-notificaciones` idéntico → el alta se fusiona sin conflicto); el productor lo lee | `CU21EventoDeAporteTest.cumpleElPactoConNotificaciones`: `consumidorExige` + todos los `campos`, `usuarioId` = quien paga, monto con 2 decimales, `grupoNombre` texto no vacío, `periodoNumero` entero JSON ≥ 1 (`h10-r8-26-pacto.txt`, 7/7) |

### Dinero (regla 91.6) en H10

1. **Asientos**: ninguno. `aportes` no escribe el mayor (el contra-asiento de la reversa lo hace `nucleo-financiero`, que no
   cambió). H10 solo cambia **cuándo** `aportes` acepta un reembolso y **qué** registra al no aplicar una reversa.
2. **Idempotencia**: `CU14ReversaNoAplicadaTest.idempotente` (mismo mensaje ×2 → DUPLICADO, 1 fila) y
   `reprocesoTrasDestrabar` (re-entrega → REVERTIDO una vez, luego YA_REVERTIDO; 1 marca, 1 evento); CU-19 conserva
   `CU19IdempotenciaTest` 6/6.
3. **Cuadre de la cuota**: `reversaPrimero` — dos pagos de Bs 250, reversa de uno → `monto_pagado` 250.00 `PAGADO_PARCIAL`,
   cero reembolsos sobre el pago REVERSADO; `solicitudPrimero` — `monto_pagado` 500.00 `PAGADO`, pago ACREDITADO.
4. **Reversa**: el caso es justamente la reversa CU-14; el contra-asiento sigue en `nucleo` (sin cambios en H10).
5. **Redondeo**: no aplica (no hay división; importes `DECIMAL`, `Dinero`).

### No cubierto (H10)

- No re-corrí el stack de 16 servicios ni el recorrido (`ciclo_central_stack.sh` + `ciclo_central_recorrido.py`): la carrera
  se ejercitó con dos transacciones reales contra Postgres, no con dos personas en el stack.
- El consumidor de `notificaciones` del pacto (`ConsumidorDeAvisosDelCicloKafkaTest#pactoConAportes`) vive en EJEC-12; acá
  solo corre el lado productor.
- Nadie consume `aporte_revertido` ni lee la bitácora `transaccion_reversada`/`RECHAZO` desde una pantalla: el rastro es
  consultable por SQL y por la métrica, no hay bandeja de operaciones en UI.
- No hay caso de uso para **rechazar** un reembolso en `aportes`: el reproceso tras destrabar se probó con un doble de datos
  (fila `RECHAZADO` en el historial, declarado en el test).

### Decisiones y ambigüedades (H10)

- **A10-1 (técnica, registrada)**: el rastro de R8-24 va a `comun.bitacora_evento` (opción 1 del INFORME) y no a una tabla
  nueva: ya es append-only, encadenada por hash e indexada por `entidad`/`entidad_id`/`accion`; evita un cambio de esquema.
  Si Pablo quiere una bandeja con estado (abierta/resuelta), eso sí es tabla nueva → **DECISION_REQUIRED (Pablo)**.
- **A10-2**: la bitácora se escribe con `origen='API_PUBLICA'` porque `AuditoriaRepositorio` lo fija para todo `aportes`
  (hallazgo previo, no cambiado: fuera de alcance; lo correcto para un consumidor Kafka sería otro origen).
- **A10-3**: R8-25 — si `aporte_revertido` debe avisar a la persona o frenar el recargo de mora: **DECISION_REQUIRED (Pablo)**.
- Lock ordering: CU-19 toma advisory(pago+clave) → obligación; CU-14 y la compensación toman solo la obligación; no hay ciclo.
  La misma carrera existía con la compensación (`CU21CompensarAporte` lee reembolsos bajo la obligación) y queda cerrada por
  el mismo candado.

### Corridas descartadas, clasificadas (regla 80.4)

1. `generateJooq` → «Connection to 127.0.0.1:5433 refused»: **ENVIRONMENT** (la generación de jOOQ necesita la base viva).
   Se levantó `postgres:16` en 5433 con `sql/aplicar.sql` (exit 0).
2. `docker run postgres:16` → «429 Too Many Requests» de Docker Hub: **EXTERNAL**, transitorio; Testcontainers la bajó
   minutos después.
3. Base local reusada → `uq_usuario_telefono_e164` en `INSERT identidad.usuario`: **DATA** (fixtura determinista sobre base
   usada, igual que en REV-8); se usa base fresca de Testcontainers.
4. `CU19CarreraConReversaTest` 1.ª versión: `-Werror` por arreglo genérico (**TEST_BUG**) y la compensación no reversa un
   pago con reembolso (el armado no servía: **TEST_BUG**); se reemplazó por un doble de datos declarado.
5. `CU14ReversaNoAplicadaTest` 1.ª corrida: `ejecutado_por` NOT NULL en el doble de datos (**TEST_BUG**).
6. Regresión 1 (`h10-regresion-aportes-1.txt`): barrido 300 líneas (`CU19ReembolsarPago.java` 314, `PagoRepositorio.java` 301)
   y `spotlessJavaCheck` → **PRODUCT_BUG propio** de H10; corregido (regla a `dominio/PagoReembolsable`, `spotlessApply`).
7. `ci_pasos.sh` 1 (`h10-ci-pasos-1.txt`): `6d verificar_criterios` — una prueba de CU-19 sin prefijo admitido → **TEST_BUG**
   de convención; renombrada a «rechaza · …», sin tocar la aserción.

### Evidencia (H10)

```text
$ ./gradlew :servicios:aportes:integrationTest --tests '*CU19CarreraConReversa*'   (HEAD, antes del arreglo)
CU19CarreraConReversaTest > concurrencia · la solicitud CU-19 abierta gana ... FAILED
    expected: NO_REVERTIBLE
     but was: REVERTIDO
CU19CarreraConReversaTest > ... aprobar ... FAILED      Expecting code to raise a throwable.
CU19CarreraConReversaTest > concurrencia · la reversa CU-14 abierta gana ... FAILED   Expecting code to raise a throwable.
3 tests completed, 3 failed                                      (evidencia/h10-r8-23-rojo.txt)

$ ./gradlew --continue --rerun-tasks :servicios:aportes:test :servicios:aportes:integrationTest \
    :servicios:aportes:webTest :servicios:aportes:testBarrido :servicios:aportes:check
BUILD SUCCESSFUL in 2m 2s
test tests=95 failures=0 · integrationTest tests=223 failures=0 · webTest tests=121 failures=0 · testBarrido tests=4 failures=0
                                                                 (evidencia/h10-regresion-aportes-2.txt)
$ bash docs/trabajo/2026-12-01-ejec8-apertura-periodo/evidencia/ci_pasos.sh
FALLOS: ninguno                                                  (evidencia/h10-ci-pasos-2.txt)
```

Base de las corridas: Postgres 16 de Testcontainers (fresca por JVM) con `sql/aplicar.sql`; para `generateJooq`, `postgres:16`
en 5433 con `sql/aplicar.sql` exit 0.

### Completado / A medias / Pendiente (H10)

- Completado: H10.S1.M1, H10.S1.M2, H10.S2.M1, H10.S3.M1, H10.S3.M2, H10.S4.M1, H10.S4.M2 (7/7, salidas arriba y en `evidencia/h10-*`).
- A medias: ninguna.
- Pendiente: revisión independiente de REV-8 sobre H10 (no autoaprobado); DECISION_REQUIRED A10-1 y A10-3 (Pablo).

### Candado de la regla 65 al cerrar H10

`blocker_gate.py` lista 14 microtareas `EN CURSO` de `docs/trabajo/2026-12-01-mvp-ciclo-central/PLAN.md`. Ese trabajo es de
otra sesión y está fuera del lote de EJEC-8 (regla 00 §3): no se tocó. Este plan (EJEC8) no tiene ninguna microtarea en
`EN CURSO` ni `BLOQUEADO`.

## Hasta dónde llega el ciclo real ahora (stack desde cero, corrida final)

[recorrido-final-2.txt](./evidencia/recorrido-final-2.txt) · la corrida 1 da la misma tabla ([diff-tablas-final.txt](./evidencia/diff-tablas-final.txt)).

| Paso | Antes (dev) | Después (esta rama) | Evidencia (resumen literal) |
|---|---|---|---|
| P1 alta + KYC | PASS | PASS | alta APROBADA; sin fotos 422 AP-CU01-09 |
| P2 organizador + grupo | PASS | PASS | ABIERTO_A_INSCRIPCION; cupos=2 → 400 |
| P3 ≥75 % | PASS | PASS | 3/4 ocupados; 2/4 → 422 AP-CU69-16 |
| P4a inicio | PASS | PASS | CONFORMADO 3 cupos / 3 periodos |
| **P5·apertura** | **FAIL** 422 AP-CU21-04, periodo 1 `PROGRAMADO` | **PASS** | periodo 1 `ABIERTO` tras el inicio, sin doble; generar → 200 `creadas=0` (la cuota 1 ya la abrió el consumidor de `grupo_iniciado`); inválido: periodo 2 `PROGRAMADO` → 422 AP-CU21-04 |
| P5 aportes cuota 1 | PASS **contra doble** (UPDATE manual del periodo) | **PASS real** | 3/3 PAGADO; duplicado mismo `pagoId` `esNuevo:false`, 1 fila; 3 asientos cuadran |
| P4b sorteo | PASS | PASS | revelación verificada, 3 turnos |
| P4b·verificación pública | FAIL (B2) | FAIL (B2, ajeno) | `GET /grupos/sorteos/{id}/paquete` → 422 AP-DOM-01 |
| P6·cuenta, P6 | PASS | PASS | P6 contra doble del enfriamiento (24 h), como en EJEC5 |
| P6·acreditación | BLOCKED | BLOCKED (por diseño) | webhook del proveedor de desembolsos no existe |
| **P7 periodo 2** (nuevo) | — (no existía; el periodo 2 nunca se abría) | **PASS** | periodo 2 `ABIERTO` **por el trabajo programado real**; generar → 200 `creadas=3`, otra vez `creadas=0`; 3/3 cuota 2 PAGADO; duplicado mismo `pagoId`; 3 asientos 100.00/100.00; cobrado 2.1.02 = 300.00 = esperado; periodo 3 `PROGRAMADO` → 422 AP-CU21-04 · **contra doble solo del reloj** (fecha_inicio del periodo 2 = hoy) |
| Cuadre | PASS | PASS | 0 asientos descuadrados en todo el mayor |

## Causa raíz (demostrada)

[evidencia/causa-raiz.txt](./evidencia/causa-raiz.txt), sobre el stack real con el código de `dev`:

1. La transición `Periodo.abrir()` del modelo (`docs/entidades/02_grupos_turnos.puml:363`, estados `PROGRAMADO → ABIERTO`)
   **no la implementaba nadie**: el único escritor de `grupos.periodo` era el `INSERT … 'PROGRAMADO'` de
   `CalendarioDelGrupoRepositorio.java:46`; `git grep "UPDATE grupos.periodo" dev` solo encuentra UPDATE de fechas en tests.
   No es RLS ni GRANT: `svc_grupos` tiene `UPDATE` sobre el esquema (`sql/00_base/03_permisos.sql:37`) y `grupos.periodo` no
   tiene política de fila ni trigger de estado.
2. La cadena outbox → Kafka → consumidor **sí funciona**: `grupos.grupo_iniciado` `PUBLICADO` (intentos 1),
   `aportes.evento_consumido` de `aportes.grupo-iniciado` = 1, y la primera generación tras el doble del guion devolvió
   `creadas: 0` porque la cuota 1 ya existía.
3. El periodo 1 se podía pagar igual (`ConsultasRepositorio.java:267` admite `PROGRAMADO|ABIERTO|EN_GRACIA`), pero
   **generar obligaciones exige `ABIERTO`** (`GenerarObligacionesDelPeriodo.java:81`). Los dos criterios son distintos a
   propósito (pagar vs. abrir cuotas nuevas); la consecuencia real es que **ninguna cuota de los periodos 2..N podía nacer**
   y que el endpoint de operaciones respondía 422 también para el periodo 1. Coincide con la corrección R5-01 de REV-5.

## Corrección (servicio dueño: `grupos`)

- `CalendarioDelGrupoRepositorio.java:62-78` `abrirElPrimero`: `UPDATE … SET estado='ABIERTO' WHERE grupo_id=? AND numero=1 AND estado='PROGRAMADO'`.
- `CalendarioDelGrupoRepositorio.java:80-103` `abrirLosQueLlegaron(hoy)`: abre los `PROGRAMADO` con `fecha_inicio <= hoy`, en grupos
  `CONFORMADO|ACTIVO|EN_CURSO`, sin periodo anterior todavía `PROGRAMADO`; toda la condición en el `UPDATE … RETURNING` (regla 96.3.2).
- `CU69IniciarGrupo.java:137-140` llama `abrirElPrimero` en la misma transacción del inicio (después de generar el calendario,
  antes de emitir `grupo_iniciado`). El pago de la cuota 1 no cambia: `PROGRAMADO` y `ABIERTO` lo admiten igual.
- `AperturaDePeriodos.java` (nuevo): caso de uso con contexto de sistema; repite la pasada hasta que no abre nada (se pone al día).
- `AperturaDePeriodosDiaria.java` (nuevo): `@Scheduled` 00:05 `America/La_Paz` + `@SchedulerLock("grupos-apertura-periodos")`,
  apagable con `aportaya.grupos.trabajos.habilitados=false`. El lock ahorra trabajo; la exclusión la da el `UPDATE`.
- Sin cambios de esquema (no hacen falta), sin cambios en `aportes`, ni en `apps/**`.


## H9 — P-22: la cuota PAGADA cuyo aporte se reversa vuelve a PENDIENTE / EN_MORA — microtareas 6/6 HECHO (nube), pendiente REV-8

Detenido el 2026-12-02 en la Mac de Pablo; retomado y cerrado en la sesión de nube del mismo día (Docker levantado en el
contenedor; Postgres 16 por Testcontainers para las suites; stack real para el recorrido). **No autoaprobado:** queda para REV-8.
Peldaño del área `aportes` (P-22): **VERIFIED** (dirigidos + regresión del módulo + camino real en el stack con persistencia
comprobada y re-entrega real). No `REGRESSION_VERIFIED` del sistema: no se corrió la regresión de los 15 servicios ni el CI remoto.

### Completado (H9)
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H9.S1.M1 | Reversa CU-14 de un aporte: pago `ACREDITADO→REVERSADO`, cuota `PAGADO→PENDIENTE` (o `EN_MORA` vencida), una sola vez | `./gradlew :servicios:aportes:integrationTest --tests '*CU14ReversaDeAporte*'` | PASS 8/8 + 7/7 — `evidencia/h9-dirigidos-nube-1.txt` (nube, Postgres 16 por Testcontainers) |
| H9.S1.M2 | Borde Kafka lee el ejemplo del pacto y rechaza el sobre incompleto | `./gradlew :servicios:aportes:test --tests '*ConsumidorDeTransaccionesReversadas*'` | PASS 3/3 — mismo archivo; re-corrido `h9-dirigidos-nube-3.txt` 3/3 |
| H9.S1.M3 | La cuota se actualiza con la precondición en el `UPDATE` (`version` leída bajo candado, misma moneda, `monto_pagado >= monto`); si no afecta 1 fila se aborta la tx entera | `./gradlew :servicios:aportes:integrationTest --tests '*CU14ReversaDeAporte*'` | rojo con el CU14 anterior (`evidencia/h9-m3-rojo.txt`: 8 tests, 1 failed «Expecting code to raise a throwable»); verde 8/8 + 8/8 (`evidencia/h9-dirigidos-nube-2.txt`) |
| H9.S2.M1 | Regresión `aportes` + `grupos` con `--rerun-tasks` (integrationTest + check, incluye barrido y ArchUnit) | `./gradlew --continue --rerun-tasks :servicios:grupos:integrationTest :servicios:grupos:check :servicios:aportes:integrationTest :servicios:aportes:check` | 1.ª FAIL (`h9-regresion-1.txt`: `ObligacionRepositorio.java 305 lineas (limite 300)`), corregido moviendo `revertirPagoSiSigue` a `ReversaDePagoRepositorio`; 2.ª PASS `h9-regresion-2.txt`: BUILD SUCCESSFUL, aportes integration 213 / test 95 / barrido 4 / web 121, grupos 368 / 132 / 2 / 184, 0 fallos |
| H9.S2.M2 | Réplica de los pasos `boveda`/`contratos` del CI | `bash …/evidencia/ci_pasos.sh` | 1.ª FAIL `6b verificar_seguridad.py`: «CU14ReversaDeAporteTest.java:55 — SQL concatenado (prohibición 2)» (TEST_BUG: el formateador partió el literal) → bloque de texto; dirigidos re-corridos PASS (`h9-dirigidos-nube-3.txt`); 2.ª «FALLOS: ninguno» (`h9-ci-pasos.txt`) |
| H9.S2.M3 | Recorrido del ciclo en el stack real con la reversa CU-14 de un aporte y P-22 | `bash despliegue/ensayos/ciclo_central_stack.sh` + `python3 -I scripts/ciclo_central_recorrido.py` | stack 16/16 + nginx 200 (`h9-stack-arranque.txt`); recorrido rc=0 (`h9-recorrido.txt`): Reversa PASS espejo exacto, **P-22·cuota PASS**; re-entrega real por Kafka (`h9-stack-idempotencia.txt`) |
| H8.S2.M1 | (cerrada acá) R8-22: el guion exige espejo exacto de la reversa | mismo recorrido | «2.1.01 BOB neto 0.00, 2.1.02 BOB neto 0.00; ESPEJO» |

Salida literal de los casos testigo (system-out de `CU14ReversaDeAporteTest`):
```text
P-22 REVERSA | pago=ab18b9a0-… ACREDITADO -> REVERSADO | cuota PAGADO -> PENDIENTE | monto_pagado 500.00 -> 0.00
P-22 IDEMPOTENCIA | mismo evento x2 -> REVERTIDO, DUPLICADO | monto_pagado=0.00 | filas REVERSADO del pago=1
```

### Dinero (regla 91.6) — reversa CU-14 de un aporte en el stack real
1. **Asientos de la reversa** (los escribe `nucleo-financiero`, dueño del mayor; `aportes` no escribe asientos), literal de `h9-recorrido.txt`:
```text
  mayor · asientos generados por la reversa (numero, origen, glosa, Σdebe, Σhaber):
    32 | PAGO | Reversa: CU-14 ERROR_OPERATIVO, solicitud 6ff864b2-873e-4205-a4af-72f3 | 100.00 | 100.00 | CUADRA
      asiento 32: 2.1.02 Dinero electrónico por pagar — grupos    debe     100.00 haber       0.00 BOB
      asiento 32: 2.1.01 Dinero electrónico por pagar — usuarios  debe       0.00 haber     100.00 BOB
    total del tramo: Σdebe=100.00 Σhaber=100.00
  espejo exacto del asiento original: original=1 asiento, contra-asiento=1; 2.1.01 BOB neto 0.00, 2.1.02 BOB neto 0.00; ESPEJO
==> P-22·cuota: PASS — cuota=PENDIENTE; pagos REVERSADO=1; monto_pagado=0.00; marcas por original=1
```
2. **Idempotencia**, ejecutada dos veces:
   - Suite: `P-22 IDEMPOTENCIA | mismo evento x2 -> REVERTIDO, DUPLICADO | monto_pagado=0.00 | filas REVERSADO del pago=1`.
   - Stack, re-entrega REAL por Kafka del mensaje del tópico (`h9-stack-idempotencia.txt`):
```text
… reverso 314fcb79-… (original a5a84631-…) -> REVERTIDO      (entrega original del recorrido)
… reverso 314fcb79-… (original a5a84631-…) -> DUPLICADO      (mismo event_id re-publicado)
… reverso 3aaeeb70-… (original a5a84631-…) -> YA_REVERTIDO   (mismo cuerpo, otro event_id)
antes y después: obligacion | PENDIENTE | 0.00 | version 2 · historial REVERSADO 1 · marca por original 1 · bitácora 1
contra_asientos | debe | haber  →  1 | 100.00 | 100.00   (el mayor no ganó asientos)
```
3. **Cuadre**: recorrido `Cuadre: PASS — descuadrados=0; mayor 300.00 == contrato 300.00 == pozo de entregas 300.00`.
4. **Caso de reversa**: es el propio caso (contra-asiento 32 arriba); el asiento original sigue (append-only, `el asiento original sigue (1)`).
5. **Redondeo**: no aplica — la reversa resta exactamente el importe del pago (`BigDecimal`, escala 2, sin división).

### Microservicios (regla 98.8) — P-22
- Saltos: `nucleo-financiero` (CU-14: billetera + contra-asiento + outbox `transaccion_reversada`) → Kafka → `aportes`
  (`ConsumidorDeTransaccionesReversadasKafka` → `CU14RevertirAporte`). `aportes` no lee la base de `nucleo`.
- Contrato: pacto `contratos/pactos/nucleo-financiero-aportes-transaccion-reversada.json` verificado del lado consumidor (3/3);
  el mensaje real del tópico tenía los campos del pacto (`origenTipo`, `origenId`, `monto`, `moneda`). Verificación del lado
  productor contra ESTE pacto: no hecha (lote de `nucleo`).
- Duplicado: arriba (DUPLICADO / YA_REVERTIDO en el stack).
- Caída del dependido: no ejercitada en el stack para este consumidor (ver No cubierto); la caída a mitad de transacción sí, en suite.
- Inconsistencia transitoria: entre el commit de CU-14 en `nucleo` y el consumo en `aportes` la cuota sigue `PAGADO` (en el stack, ~1 s).

### A medias (H9)
ninguna.

### Pendiente (H9)
| ID | Estado | Qué lo destraba |
|---|---|---|
| Revisión de H9 | TODO | REV-8 (revisión independiente; esta sesión no se autoaprueba) |

### No cubierto (H9)
- Las suites corren con el usuario dueño del contenedor de Testcontainers, no con `svc_aportes`; el rol real se ejercitó solo en el stack (P-22·cuota PASS).
- Caída de `aportes` con el evento en el tópico (apagar el contenedor y volver): no ejercitada; la recuperación depende del offset no confirmado del consumidor, como los otros consumidores de `aportes`.
- Productor (`nucleo`) contra el pacto nuevo: no verificado.
- La traza: el log del consumidor muestra `traza=sin-traza` aunque el mensaje trae `trace_id` (igual que los otros consumidores de `aportes` y que el FAIL B5 del recorrido, que es de `nucleo`). Observación para REV-8.
- Recorrido: `P4b·verificación pública` FAIL (B2, `grupos`, ajeno) y `Traza` FAIL (B5, `nucleo`, ajeno) — iguales a corridas anteriores; `P6·acreditación` BLOCKED por diseño (webhook del proveedor de desembolsos inexistente).

### Decisiones, ambigüedades y riesgos (H9)
- A9-1 (confirmar con Pablo / REV-8): el evento no trae `pagoId`; con varios pagos vigentes del mismo importe se revierte el más
  reciente. Estado y saldo de la cuota quedan iguales; cambia qué pago queda para un reembolso CU-19. Arreglo de fondo: `pagoId`
  aditivo en `transaccion_reversada` (lote nucleo).
- H9.S1.M3 (pedido de la tarea de nube): la cuota ya se tocaba bajo el candado `FOR UPDATE`; se agregó igual la precondición en la
  escritura (`version`, `moneda`, `monto_pagado >= monto`) con aborto de la transacción entera si no afecta una fila. El método nuevo
  vive en `ReversaDePagoRepositorio` (no en `ObligacionRepositorio`, que llegaba a 305 líneas y rompía el barrido de 300).
- Riesgo: si `aportes.periodo_recaudado` ya salió hacia `entregas`, la cuota que vuelve a PENDIENTE no lo retracta (sin contrato
  para eso: DECISION_REQUIRED, Pablo).
- Desvío del entorno: en el checkout principal (rama `main`) `gradlew.bat` aparece modificado solo por fin de línea; no se tocó ni se
  commitea. Se trabajó en el worktree `../ejec8` de la rama.

## H8 — Cuarta pasada de REV-8 (R8-20, R8-21, R8-22) y B-58 — A MEDIAS (detenido)

Detenido el 2026-12-02 por un pedido de detención recibido de la sesión orquestadora de la cuenta. Rama
`claude/mvp-ejec8-apertura-periodo` (merge de `origin/claude/nice-mayer-29szbv` @ `f172dcdc` al abrir).

### Completado (H8)
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H8.S1.M1 | `grupos.periodo.cuotas_confirmadas` / `cuotas_confirmadas_en` (puml + `COLUMNAS_AGREGADAS`) | `generar_ddl.py` + `aplicar.sql` HEAD→nueva ×2 + `h8_deriva.py` | exit 0 ×2, «DERIVA: ninguna» (26 tablas), jOOQ con las 2 columnas — `evidencia/h8-esquema-x2.txt` |
| H8.S1.M2 | R8-20: la reconciliación compara el CONTEO de aportes con los cupos ocupados; menos → re-aviso (aportes genera solo las faltantes) | `:servicios:grupos:integrationTest --tests '*CU21ReconciliacionDeCuotasTest*'` | 7/7 PASS — `evidencia/h8-dirigidos-grupos.txt` |
| H8.S1.M3 | R8-21: marca de confirmado; régimen = 0 consultas; cupos cambian → vuelve a preguntar; plazo medido (temporizador) y corte ordenado | mismo + `ReconciliacionDeCuotasDePeriodosTest` | 7/7 y 4/4 (×3) PASS |
| H8.S3.M1 | B-58 grupos: admisibilidad 1.1.0 con `grupoNombre`/`periodoNumero` solo al titular y de su grupo | `--tests '*CU21RotuloDelPeriodoTest*'` | 3/3 PASS |
| H8.S3.M2 | B-58 aportes: `aporte_cobrado` lleva el rótulo; pacto v2 compatible; D-5 = `usuarioId` ya publicado | `CU21EventoDeAporteTest`, `HechosDeGruposPorHttpTest`, web, `ConsumidorDeAportesKafkaTest` (núcleo) | 6/6, 11/11, 35/35, 4/4 PASS — `evidencia/h8-dirigidos-aportes.txt` |

### A medias (H8)
ninguna. H8.S2.M1 y H8.S4.M1 se cerraron en la sesión de nube del 2026-12-02 (ver H9):
- H8.S2.M1: espejo exacto corrido en el stack real (`evidencia/h9-recorrido.txt`, «… neto 0.00; ESPEJO», Reversa PASS).
- H8.S4.M1: regresión `--rerun-tasks` en verde (`h9-regresion-2.txt`), `ci_pasos.sh` «FALLOS: ninguno» (`h9-ci-pasos.txt`),
  recorrido rc=0 (`h9-recorrido.txt`, `B-58·rotulo` PASS 6/6) y escenario de cobertura parcial en el stack
  (`h8-escenario-cobertura-parcial.txt`, exit=0):
```text
[19:26:03]    cuotas: 2 de 3 · marca de confirmado: ''
… R8-20 · periodo 5590d73c-… ABIERTO con 2 de 3 cuotas en aportes: re-…
[19:27:46]    cuotas del periodo 3: 3
… reconciliacion de cuotas OK: 1 consultas, 0 incompletos, 0 re-avisados, 1 confirmados …
… reconciliacion de cuotas OK: 0 consultas, 0 incompletos, 0 re-avisados, 0 confirmados …   (×2 vueltas siguientes)
[19:31:47] RESULTADO periodo 3: cuotas=3 cupos_distintos=3 generaciones=2 avisos_periodo_abierto=2 confirmadas=3
```
  La falta se inyectó borrando una cuota en la base DESCARTABLE del ensayo (declarado en el guion); doble del reloj para abrir el periodo 3.

### Riesgos, desvíos y decisiones (H8)
- DECISION_REQUIRED (Pablo): cupo que pasa a OCUPADO a mitad de periodo — con H8 recibe la cuota del periodo en curso en la siguiente vuelta.
- Riesgo: una cuota ANULADA con su cupo aún OCUPADO deja el periodo «incompleto» y se re-avisa cada vuelta (visible en el gauge `periodos_abiertos_incompletos`).
- Riesgo: un periodo confirmado no se vuelve a preguntar; si aportes perdiera una cuota DESPUÉS de confirmar (no hay camino que borre), nadie lo ve.
- Generados regenerados con su generador: catálogo de operaciones (incluye `apps/backoffice/.../operaciones.json`, autorización de la ronda 3) y catálogo de datos (por las columnas nuevas).
- Gauges con referencia fuerte: una prueba leyó NaN por GC (TEST_BUG de fragilidad).
- No se abrió PR: las instrucciones de esta sesión prohíben crear PR sin pedido explícito de la persona usuaria; el estado queda en este reporte y en la rama.

## H7 — Tercera pasada de REV-8 (`a5decaa0`) e integración

**Merge de `origin/claude/nice-mayer-29szbv`** (tip `32c7ef76`, contiene `a41c792e6`): add/add en los dos guiones, resuelto sobre
la versión integrada de EJEC-5 (REV-5). En P5 queda el camino integrado (cuota 1 por `grupo_iniciado`, sin endpoint) más la
verificación de apertura del periodo 1. P7·periodo 2 es el de EJEC8, en lugar del que esperaba B1 en FAIL. De `ESPERADOS`
sale la entrada de B1, y se conservan los overrides de cron del ensayo.
**`TEST_BUG` del guion integrado** (no causado por EJEC8): con B-47 (`8bfcde17`) el contra-asiento comparte el `origen_id` de
la transacción reversada. Por eso «el asiento original sigue» contaba 2. Ahora cuenta el asiento «Aporte cobrado» (sigue en 1)
y Reversa pasa. Se quita de `ESPERADOS` la entrada de B7, ya corregido en la integración. Evidencia:
[recorrido-h7-antes-del-arreglo-del-guion-consola.txt](./evidencia/recorrido-h7-antes-del-arreglo-del-guion-consola.txt).

**R8-18 — reconciliación contra la fuente de verdad.** Sin releer Kafka:
- **Quién la hace:** `grupos` (dueño del estado del periodo y con identidad de servicio), con `ReconciliacionDeCuotas` +
  `PeriodosPorReconciliar` + el trabajo `ReconciliacionDeCuotasDePeriodos` (cada hora, ShedLock).
- **Cómo recorre:** por lotes (keyset por id) sus periodos `ABIERTO` de grupos en curso, salteando los que tienen un aviso de
  menos de `margen` (15 min).
- **A quién pregunta:** a `aportes`, por el endpoint nuevo y mínimo `GET /aportes/periodos/{id}/cuotas` → `{periodoId,
  generadas}`, solo `SERVICIO_GRUPOS` (decisión de la orquestadora, 04:05; `aportes.yaml` 1.2.0).
- **Qué hace con la respuesta:** al periodo que no tiene cuotas le vuelve a publicar `grupos.periodo_abierto`, y el
  consumidor idempotente genera.
- **Visibilidad:** gauge `aportaya.grupos.reconciliacion_cuotas.periodos_abiertos_sin_cuotas` (la señal para alertar; el repo
  no tiene reglas de alerta: queda la métrica y un WARN por periodo), `reavisados`, `sin_respuesta`, último éxito y MDC.
- **Desvío:** primero usé `recaudo` con `SERVICIO_GRUPOS` como alternativo. `IdentidadDeServicioWebTest` (F1.L1.M07, BOLA)
  lo prohíbe. No lo debilité: revertí y pedí la decisión.

**R8-19:** «`aportes` no contestó» no es «sin cuotas». Se cuenta aparte y deja la vuelta en ERROR, sin mover el último éxito.

**Preexistentes de la integración en `aportes`, corregidos con autorización y sin cambiar comportamiento:**
- **`AportesController`:** tenía 302 líneas; ahora tiene 257 y las rutas B-39 pasan a `RutasDeObligacionesDelParticipante`, con
  el mismo patrón que `RutasDelCobroDeAportes`.
- **`CU21ObligacionesDelParticipanteTest`:** tenía 340 líneas y quedó partido por responsabilidad. El armado va a
  `BaseDeObligacionesDelParticipante`; la consulta de una obligación queda con 5 casos y el listado pasa a
  `CU21ObligacionesAbiertasDelParticipanteTest` con 6. Son los mismos 11 nombres.
- **Spotless:** aplicado en los 7 archivos que la integración traía sin formato.

**Pruebas:**
- Rojo del hueco ([h7-rojo-hueco.txt](./evidencia/h7-rojo-hueco.txt)): con `reavisar` mutado para no publicar,
  `CU21ReconciliacionDeCuotasTest` da 2/4 FAIL («expected: 2 but was: 1»). Con el código, verde 4/4.
- Dirigidos ([h7-dirigidos-endpoint.txt](./evidencia/h7-dirigidos-endpoint.txt)):

  | Prueba | Resultado | Qué cubre |
  |---|---|---|
  | `CuotasDelPeriodoWebTest` | 7/7 | grupos 200, cinco roles/servicios 403, 401, 400 |
  | `IdentidadDeServicioWebTest` | intacto, verde | sigue el 403 en `recaudo` |
  | `CU21CuotasDelPeriodoConsultaTest` | 1/1 | conteo con `svc_aportes` |
  | `CuotasDelPeriodoPorHttpTest` | 4/4 | cliente contra un `aportes` simulado |
  | `CU21ReconciliacionDeCuotasTest` | 4/4 | hueco, margen, `aportes` caído y lotes, con `svc_grupos` |
  | `ReconciliacionDeCuotasDePeriodosTest` | 3/3 | OK con hueco, sin respuesta = ERROR, falla = ERROR |

**Runtime** (stack desde cero con el código final; evidencia en
[h7-escenario-aviso-borrado.txt](./evidencia/h7-escenario-aviso-borrado.txt)):
```text
04:30:16 listener: attempts=4} exhausted for aportaya.grupos.periodo_abierto-0@12 · cuotas del periodo 3: 0
04:30:25 kafka-delete-records -> low_watermark: 13 · avisos que el broker todavia entrega desde el principio: 0
04:31:45 WARN R8-18 · periodo 40dfe33d-… ABIERTO sin cuotas en aportes: re-aviso publicado
04:31:45 OK: 10 revisados, 1 sin cuotas, 1 re-avisados, 0 sin respuesta de aportes  -> cuotas del periodo 3: 3
04:32:45 OK: 9 revisados, 0 sin cuotas, 0 re-avisados, 0 sin respuesta  · final: cuotas=3 generaciones=1
R8-19 (h7-r8-19-aportes-caido.txt): aportes apagado -> 04:33:45 WARN «reconciliacion de cuotas en ERROR … sin respuesta»;
levantado -> 04:34:45 OK, 0 sin respuesta
```

**Gates:**
- **CI:** `ci_pasos.sh` → «FALLOS: ninguno» ([ci-pasos-salida-h7.txt](./evidencia/ci-pasos-salida-h7.txt)). El primer intento
  falló por dos defectos míos, que corregí: un comentario entre `@Permiso` y el método rompía el generador de Postman, y el
  nombre de una constante de prueba se leía como credencial
  ([ci-pasos-salida-h7-intento1.txt](./evidencia/ci-pasos-salida-h7-intento1.txt)).
- **Regresión con `--rerun-tasks`:** 0 fallidos; barrido y spotless de `aportes` en verde
  ([regresion-h7.txt](./evidencia/regresion-h7.txt)):

  | Módulo | test | integrationTest | webTest | testBarrido |
  |---|---|---|---|---|
  | `grupos` | 132 | 361 | 184 | 2 |
  | `aportes` | 90 | 195 | 120 | 4 |

- **Recorrido integrado:** salida 0 en dos corridas, «coincide con lo esperado», tablas idénticas
  ([recorrido-h7-final.txt](./evidencia/recorrido-h7-final.txt), [diff-tablas-h7-final.txt](./evidencia/diff-tablas-h7-final.txt)).
  La primera tanda dio P7 FAIL por un `TEST_BUG` de mi paso: leía el estado del aviso antes de que el relevo lo publicara. Ahora
  espera por condición ([recorrido-h7-final-p7-carrera-del-guion-consola.txt](./evidencia/recorrido-h7-final-p7-carrera-del-guion-consola.txt)).

**No cubierto en H7:**
- La regla de alerta sobre el gauge: el repo no tiene configuración de alertas.
- Dos réplicas de `grupos` reconciliando a la vez. La exclusión la dan el lock de fila en `reavisar` y el consumidor
  idempotente; ShedLock solo ahorra trabajo.
- El cron horario por omisión: en el ensayo corre cada minuto con margen de 1 min.
- Un periodo cuyo grupo pasa a `SUSPENDIDO` con cuotas faltantes: no se revisa, por diseño (A2/R8-04, decisión de Pablo).
- Regresión de los otros 13 servicios.

## H6 — Segunda vuelta de REV-8 (2026-12-02, `6b7da476`: FAIL por R8-13)

> **RETIRADO en H7 (R8-18):** la relectura de Kafka de esta sección se reemplazó por la reconciliación contra la fuente de
> verdad. Las clases `ReconciliacionDePeriodosAbiertos` y `RelecturaDePeriodosAbiertosKafka` y sus 3 pruebas se borraron con el
> mecanismo que probaban (regla 80.5.5: justificado y registrado acá y en el PLAN). Lo de abajo queda como historia.

**R8-13 (Alta) — causa reproducida y red de seguridad agregada.** El manejador de errores de la plataforma
(`ConfiguracionMensajeria.java:61-64`, de otro dueño: la cola muerta la hace EJEC-12) confirma el offset tras ~16 s de fallos,
así que un `grupos.periodo_abierto` que `aportes` no pudo procesar se perdía y el periodo quedaba ABIERTO sin cuotas.
Corrección del lado del negocio, en el dueño de las cuotas: `ReconciliacionDePeriodosAbiertos` (`aportes/trabajos`,
cada hora, ShedLock `aportes-reconciliacion-periodos`, plazo configurable, MDC, contadores `vueltas{resultado}`,
`recuperados`, `rechazados` y gauge `ultimo_exito_epoch_segundos`) relee `aportaya.grupos.periodo_abierto` **desde el
principio** con `RelecturaDePeriodosAbiertosKafka` (consumidor propio, sin confirmar offsets, hasta los offsets finales
tomados al empezar) y pasa cada evento por el **mismo** `CU21AbrirCuotaDelPeriodo`: con marca → DUPLICADO; sin marca → genera
por el camino idempotente; inválido → rechazado y la vuelta sigue.
- **Por qué así y no preguntándole a `grupos`:** ver la decisión registrada en el PLAN (H6). Un endpoint nuevo obligaba a
  tocar `apps/**` y `aportes` no tiene identidad de servicio.
- **Límite declarado:** alcanza mientras el broker retenga el aviso (7 días por omisión). Más allá, sigue la salida manual
  del endpoint de operaciones.

Escenario de REV-8 reproducido en el stack real ([h6-escenario-rev8.txt](./evidencia/h6-escenario-rev8.txt), guion
[h6_escenario_rev8.sh](./evidencia/h6_escenario_rev8.sh)):
```text
1. REVOKE INSERT ON aportes.evento_consumido FROM svc_aportes
2. doble del reloj -> periodo 3 ABIERTO por el trabajo de grupos; evento PUBLICADO
02:57:15.687 ERROR o.s.k.listener.DefaultErrorHandler … attempts=4} exhausted for aportaya.grupos.periodo_abierto-0@3
   lag del listener: offset=4 fin=4 lag=0 · cuotas del periodo 3 con el permiso quitado: 0
4. GRANT … ; cuotas al restaurar: 0 (el listener ya no lo reintenta)
02:57:30.537 … R8-13 · periodo 287e07d7-… recuperado: evento 44ac525c-… sin procesar, 3 cuota(s) nueva(s)
02:57:30.537 … reconciliacion de periodos abiertos OK: 4 leidos, 1 sin procesar recuperados, 3 cuotas nuevas, 0 rechazados
02:58:30.531 … reconciliacion de periodos abiertos OK: 4 leidos, 0 sin procesar recuperados, 0 cuotas nuevas, 0 rechazados
RESULTADO periodo 3: cuotas=3 cupos_distintos=3 generaciones=1 marca=1
```

**Pruebas** ([h6-aportes-dirigidos.txt](./evidencia/h6-aportes-dirigidos.txt)):
- `CU21ReconciliacionDePeriodosTest` 3/3, contra Postgres real con `svc_aportes`. Cubre: aviso sin procesar → cuotas, y otra
  vuelta → nada; aviso ya procesado → nada; aviso que no cierra junto a uno válido → rechazado + el válido genera.
- `RelecturaDePeriodosAbiertosKafkaTest` 4/4, contra el `MockConsumer` de kafka-clients (**doble declarado del broker**; el
  broker real se ejercitó en el escenario de arriba). Cubre: lee todo lo anterior, no lee lo posterior, tópico vacío y plazo
  vencido.
- `ReconciliacionDePeriodosAbiertosTest` 2/2. Cubre: MDC, métricas, último éxito y el `catch`.

**R8-14 (Media):** reescribí en términos de producto el flujo 1 y los escenarios de CU-21, antes de tocar las pruebas. Quedó
dicho quién dispara la generación, la reconciliación y su límite. Saqué los datos de prueba, el detalle interno y la promesa
«el reintento lo vuelve a evaluar». Hay 3 escenarios nuevos de la reconciliación. Después alineé los nombres de las pruebas a
esa especificación, y la del escenario «aunque las haya creado otro camino» ahora crea las cuotas de verdad por el endpoint de
operaciones. **Los escenarios siguen sin validación de un responsable de producto (Pablo).**

**Bajas:**
- R8-16, aplicado: `RegistroDelCalendario` inserta en orden de `cupo_id`.
- R8-15, reclasificado: el arreglo de 3 decimales en el borde es endurecimiento. En runtime termina igual (reintento y
  descarte) y el productor no puede emitir 3 decimales. Ahora la reconciliación lo cuenta como rechazado en cada vuelta.
- R8-17, registrado para plataforma: el `ERROR` del `DefaultErrorHandler` sale con `traza=sin-traza`.
  `InterceptorDeTrazaKafka` no lee la cabecera `correlation_id` del sobre del outbox. Es de `plataforma/**`, que no se toca.

**Gates:** `ci_pasos.sh` → «FALLOS: ninguno» ([ci-pasos-salida-h6.txt](./evidencia/ci-pasos-salida-h6.txt)). Regresión con
`--rerun-tasks`, 0 fallidos, spotless y jacoco OK ([regresion-h6.txt](./evidencia/regresion-h6.txt)):

| Módulo | test | integrationTest | webTest | testBarrido |
|---|---|---|---|---|
| `grupos` | 128 | 349 | 184 | 2 |
| `aportes` | 85 | 186 | 106 | 4 |

Recorrido real con el stack desde cero: misma tabla que H5, P7 PASS ([recorrido-h6-1.txt](./evidencia/recorrido-h6-1.txt)).

**No cubierto en H6:**
- Un aviso más viejo que la retención del broker.
- La reconciliación con el cron por omisión (horario): se vio con el de cada minuto del ensayo.
- Dos réplicas de `aportes` a la vez. La exclusión la dan la marca y la unicidad en la base, no ShedLock.
- Las métricas leídas desde un colector: el stack no tiene `otel-collector`.
- Un aviso inválido que se queda rechazado en cada vuelta durante toda la retención: hoy solo hay contador y log, falta una
  alerta.

## H5 — Observaciones de REV-8 (2026-12-02)

Fuente: `origin/claude/mvp-rev8-apertura-periodo` @ bbdf961c (PASS con observaciones: 0 Bloq · 0 Alta · 5 Media · 7 Baja).

| Hallazgo | Qué se hizo | Dónde | Evidencia |
|---|---|---|---|
| R8-01 Media | `grupos` emite `grupos.periodo_abierto` por outbox en la **misma transacción** de cada apertura (periodo 1 al iniciar; 2..N por fecha), con el calendario de `CalendarioDeAportesRepositorio` (el mismo hecho que el endpoint HTTP). Pacto v1 `contratos/pactos/grupos-aportes-periodo-abierto.json`. `aportes` lo consume (`ConsumidorDePeriodoAbiertoKafka` → `CU21AbrirCuotaDelPeriodo`), idempotente por `event_id` (`evento_consumido`) y por periodo + cupo, reusando la validación y el registro de `GenerarObligacionesDelPeriodo` (`generarDesde`). | `PublicacionDePeriodoAbierto.java`, `AperturaDePeriodos.java`, `CU69IniciarGrupo.java:137-140`; `aportes`: `CU21AbrirCuotaDelPeriodo.java`, `ConsumidorDePeriodoAbiertoKafka.java`, `GenerarObligacionesDelPeriodo.java` (+`generarDesde`) | [h5-grupos-dirigidos.txt](./evidencia/h5-grupos-dirigidos.txt) (productor contra el pacto), [h5-aportes-dirigidos.txt](./evidencia/h5-aportes-dirigidos.txt) (consumidor con rol `svc_aportes`: correcto, mismo mensaje 2 veces → 1, otro id → 0, inválidos sin marca; pacto consumidor) |
| R8-02 Media | Traza de la vuelta en el MDC (`trazaId`), renglón por vuelta (también con 0), contadores `aportaya.grupos.apertura_periodos.vueltas{resultado}` y `.abiertos`, gauge `.ultimo_exito_epoch_segundos`. | `AperturaDePeriodosDiaria.java` | `AperturaDePeriodosDiariaTest` 3/3; runtime: 0 renglones `traza=sin-traza` ([h5-runtime.txt](./evidencia/h5-runtime.txt)) |
| R8-03 Media | Tope **derivado** (periodos por abrir al empezar + 1) que corta con excepción y revierte todo; `@Transactional(timeoutString=…timeout-segundos:120)`. | `AperturaDePeriodos.java`, `CalendarioDelGrupoRepositorio.porAbrir` | test «repositorio roto … corta en el tope» PASS (pasadas = por abrir + 1; nada abierto ni emitido) |
| R8-04 Media | **Sin cambio** (DECISION_REQUIRED, Pablo; lo registra la orquestadora). | — | — |
| R8-05 Baja | Cron horario `0 5 * * * *` (idempotente). | `AperturaDePeriodosDiaria.java` | — |
| R8-06 Baja | El inicio arma el calendario con `reloj.hoy()` (La Paz), no con la fecha UTC. | `CU69IniciarGrupo.java:133` | regresión `CU69*` 92/92 |
| R8-07 / R8-08 Baja | `reloj.hoy()` en la apertura; UUID de proceso propio `…00b5`. | `AperturaDePeriodos.java` | — |
| R8-09 Media (plataforma) | **Registrado** para el dueño de plataforma (`%n` literal en el log). | — | — |
| R8-10 Baja | **Registrado** para la sesión de `aportes` (comentario de `CU21AbrirPrimeraCuota`). | — | — |
| R8-11 Baja | El doble del reloj del recorrido corre el calendario entero (monótono: 1 → 11-24, 2 → 12-01, 3 → 12-08). | `scripts/ciclo_central_recorrido.py` (P7) | [h5-runtime.txt](./evidencia/h5-runtime.txt) |
| R8-12 Baja | Frases corregidas en este reporte; test del disparador (éxito, 0 aperturas, `catch`). | este archivo, `AperturaDePeriodosDiariaTest` | — |
| (nuevo) `PRODUCT_BUG` | El borde nuevo dejaba escapar un importe con 3 decimales como `ErrorDeDominio`; ahora es rechazo de lectura. | `ConsumidorDePeriodoAbiertoKafka.java` | `PactoPeriodoAbiertoTest.rechazosDelBorde` rojo → verde |

**Recorrido real después de H5** (stack desde cero, 3 corridas con tabla idéntica, [diff-tablas-h5.txt](./evidencia/diff-tablas-h5.txt), [recorrido-h5-3.txt](./evidencia/recorrido-h5-3.txt)):

| Paso | Veredicto | Evidencia |
|---|---|---|
| P1 · P2 · P3 · P4a | PASS | sin cambios |
| P5·apertura | PASS | periodo 1 ABIERTO al iniciar; la cuota 1 la crea el primero entre `grupo_iniciado`, `periodo_abierto` y el endpoint: 3 obligaciones, 1 generación ([h5-carrera-y-consumidores.txt](./evidencia/h5-carrera-y-consumidores.txt): en la corrida 2 ganó el endpoint y los dos consumidores dieron 0) |
| P5 (cuota 1) | PASS real | 3/3 PAGADO, duplicado sin efecto, 3 asientos cuadran |
| P4b | PASS | — |
| P4b·verificación pública | FAIL (B2, ajeno) | 422 AP-DOM-01 |
| P6·cuenta · P6 | PASS | P6 contra doble del enfriamiento (EJEC5) |
| P6·acreditación | BLOCKED (por diseño) | — |
| **P7 (cuota 2)** | **PASS** | el trabajo real abre el periodo 2 → `grupos.periodo_abierto` PUBLICADO → `aportes` crea 3 cuotas **sin el endpoint manual** (marca de consumido 1); **la misma fila del outbox re-publicada por Kafka → DUPLICADO**, cuotas 3, generaciones 1; 3/3 PAGADO; asientos 41-43 100.00/100.00; 2.1.02 = 300.00 = esperado; periodo 3 → 422 · contra doble solo del reloj |
| Cuadre | PASS | 0 descuadrados |

**Gates:** `ci_pasos.sh` (de `origin/claude/mvp-ejec7-importe-con-moneda`) → **«FALLOS: ninguno»** ([ci-pasos-salida.txt](./evidencia/ci-pasos-salida.txt); el primer intento falló en `6d verificar_criterios.py` porque los 5 escenarios nuevos no estaban en la bóveda: se agregaron al bloque `gherkin` de `docs/CasosDeUso/CU-21 …md`). Regresión con `--rerun-tasks`: `grupos` 128 + 349 + 184 + 2 y `aportes` 81 + 181 + 106 + 4, **0 fallidos**, spotless y jacoco OK ([regresion-h5.txt](./evidencia/regresion-h5.txt)).

**No cubierto en H5:** dos contenedores `grupos` reales compitiendo por ShedLock; el cron horario por omisión disparando (se vio el de cada minuto del ensayo); la métrica leída desde un colector (sin `otel-collector` en el stack; se observó en el test con `SimpleMeterRegistry`); alerta sobre «periodo con fecha cumplida todavía PROGRAMADO»; caída de `aportes` mientras se publica (el outbox retiene; no ejercitado); regresión de los otros 13 servicios.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Stack real 16/16 con código de `dev` | `bash despliegue/ensayos/ciclo_central_stack.sh` | PASS, [stack-arranque-antes.txt](./evidencia/stack-arranque-antes.txt) «servicios healthy: 16/16», «nginx … 200» |
| H1.S1.M2 | Corte reproducido | `python3 scripts/ciclo_central_recorrido.py` | `P5·apertura FAIL` 422 AP-CU21-04, [recorrido-antes.txt](./evidencia/recorrido-antes.txt) |
| H1.S1.M3 | Causa raíz demostrada | `psql` + `git grep` | [causa-raiz.txt](./evidencia/causa-raiz.txt) |
| H2.S1.M1 | Test que falla antes | integrationTest sin la línea de `CU69IniciarGrupo` | 5/8 FAIL «PROGRAMADO», [test-antes-sin-cambio.txt](./evidencia/test-antes-sin-cambio.txt) |
| H2.S1.M2 | Apertura por fecha | `./gradlew :servicios:grupos:integrationTest --tests '*CU21AperturaDePeriodosTest*'` | 8/8 PASS, [test-despues.txt](./evidencia/test-despues.txt) |
| H2.S1.M3 | Periodo 1 al iniciar | ídem | PASS |
| H2.S1.M4 | Trabajo programado | contenedor healthy + log real (no hay `ArranqueTest` que lo cubra; el disparador se prueba desde H5 con `AperturaDePeriodosDiariaTest`) | PASS, [trabajo-programado-real.txt](./evidencia/trabajo-programado-real.txt) `B-15 · periodo c4c7b33a… ABIERTO` |
| H2.S1.M5 | Duplicado / concurrencia | ídem (segunda vuelta, reintento del inicio, dos vueltas a la vez en dos hilos sin ShedLock: prueba la precondición del `UPDATE`, no dos réplicas reales) | PASS |
| H2.S1.M6 | Regresión de `grupos` | `./gradlew --continue --rerun-tasks -p servicios/grupos integrationTest check` | BUILD SUCCESSFUL; 125+345+184+2 tests, 0 fallidos; spotless y jacoco OK, [regresion-grupos.txt](./evidencia/regresion-grupos.txt) |
| H3.S1.M1 | Imagen nueva en el stack | `bootJar` + `docker build` + compose | `grupos: healthy` |
| H3.S1.M2 | Recorrido real tras el arreglo | `python3 scripts/ciclo_central_recorrido.py` ×2 | P5·apertura PASS, P5 PASS sin doble; [diff-tablas-despues.txt](./evidencia/diff-tablas-despues.txt) TABLAS IDENTICAS |
| H3.S1.M3 | Cuadre | consultas en [despues-base.txt](./evidencia/despues-base.txt) | 0 descuadrados; asientos 29-31 100.00/100.00 |
| H3.S1.M4 | Aportes reales del periodo 2 | stack desde cero (`--bajar` + `--sin-build`) + recorrido ×2 | P7 PASS, [recorrido-final-1.txt](./evidencia/recorrido-final-1.txt), [recorrido-final-2.txt](./evidencia/recorrido-final-2.txt), [diff-tablas-final.txt](./evidencia/diff-tablas-final.txt) |
| H4.S1.M1 | Este reporte | `python3 .claude/hooks/report_gate.py --self-test` | PASS «14 PASS, 0 FAIL» |
| H4.S1.M2 | Rama publicada | `git ls-remote origin claude/mvp-ejec8-apertura-periodo` | PASS «9e78bdaf… refs/heads/claude/mvp-ejec8-apertura-periodo» |

## A medias

ninguna

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| Transiciones `ABIERTO → EN_GRACIA → CERRADO/LIQUIDADO` | no implementadas (fuera de alcance) | dueño de `grupos` + producto |
| B2, B3, B4 de EJEC5 | ajenos | sus dueños |

## Evidencia

```text
$ ./gradlew --no-daemon --continue --rerun-tasks -p servicios/grupos integrationTest check
BUILD SUCCESSFUL in 3m 1s
== resultados test             TOTAL tests=125 fallidos=0
== resultados integrationTest  TOTAL tests=345 fallidos=0
== resultados webTest          TOTAL tests=184 fallidos=0
== resultados testBarrido      TOTAL tests=2 fallidos=0

$ (sin la línea abrirElPrimero) integrationTest --tests "*CU21AperturaDePeriodosTest*"
TOTAL tests=8 fallidos=5    Expecting actual: ["PROGRAMADO","PROGRAMADO","PROGRAMADO"] to contain exactly ["ABIERTO","PROGRAMADO","PROGRAMADO"]
$ (con el cambio) TOTAL tests=8 fallidos=0

$ docker logs aportaya-grupos   (trabajo real, cron cada minuto solo en el override del ensayo)
2026-12-02 01:01:00.039 [scheduling-3] INFO  b.a.g.t.AperturaDePeriodosDiaria - B-15 · periodo c4c7b33a-464e-4980-9028-57597cdd00b6 ABIERTO
```

Índice de `evidencia/`: `stack-arranque-antes.txt`, `stack-arranque-final.txt`, `recorrido-antes*.txt`, `causa-raiz.txt`,
`test-antes-sin-cambio.txt`, `test-despues.txt`, `regresion-grupos.txt`, `recorrido-despues-{1,2}*.txt`,
`diff-tablas-despues.txt`, `despues-base.txt`, `trabajo-programado-real.txt`, `logs-servicios.txt`,
`recorrido-final-{1,2}*.txt`, `diff-tablas-final.txt`, `logs-final.txt`. Barrido de datos personales: 0 coincidencias de
teléfono, correo, JWT o `Bearer`.

## Dinero (regla 91.6)

El cambio no calcula ni mueve importes: solo habilita que nazcan cuotas. Igual se ejercitó el dinero que habilita:

1. **Asientos** — cuota 1 (P5): 3 asientos `PAGO` 100.00/100.00 (2.1.01 debe, 2.1.02 haber); cuota 2 (P7): asientos 35-37,
   `Σdebe=300.00 Σhaber=300.00` ([recorrido-final-2.txt](./evidencia/recorrido-final-2.txt), «asientos generados por P7»).
2. **Idempotencia** — apertura: segunda vuelta y reintento del inicio no abren nada; dos vueltas a la vez (dos hilos, sin ShedLock) abren una vez
   (test). Obligaciones: generar otra vez → `creadas=0`; un solo evento `aportes.obligaciones_generadas` turno 2 `creadas=3`.
   Pago: misma `Idempotency-Key` → mismo `pagoId`, `esNuevo:false`, 1 fila.
3. **Cuadre** — `SELECT count(*) … HAVING sum(debe) <> sum(haber)` = 0; cobrado 2.1.02 del periodo 2 = 300.00 = Σ `monto_esperado`.
4. **Reversa** — no ejercitada (no aplica al cambio; ver No cubierto).
5. **Redondeo** — no aplica: 3 × 100.00 BOB, sin divisiones.

## Microservicios (regla 98.8)

1. **Saltos**: `grupos` (abre el periodo, transacción local) → nada sincrónico nuevo. `aportes` pregunta a `grupos` el
   calendario al generar (ya existía). Ningún evento nuevo.
2. **Contrato**: no cambió ningún contrato ni pacto (`grupos-aportes-grupo-iniciado.json` intacto; el estado del periodo no
   viaja en el evento).
3. **Duplicado**: ver Dinero §2.
4. **Caída del dependido**: no ejercitada (el cambio no agrega llamadas remotas).
5. **Traza**: X-Request-Id por pedido en la evidencia; sin colector OTel.
6. **Inconsistencia si falla en el medio**: abrir el periodo 1 va en la transacción del inicio (o todo o nada); el trabajo
   diario es una transacción por vuelta y la siguiente retoma.

## Seguridad (regla 90.6)

- Amenaza: que alguien abra un periodo a discreción (adelantar cobros). Control: no hay endpoint; solo el inicio
  (autorizado como organizador, `CU69IniciarGrupo.java:89`) y el trabajo de sistema. Test: los 8 del dirigido con el rol de
  producción. Riesgo residual (corregido en H5 tras REV-8): la transición no dejaba rastro ni tenía tope/timeout ni último éxito; ahora emite `grupos.periodo_abierto` por outbox, corta en un tope derivado con timeout de transacción y publica métricas. Queda: sin alerta configurada sobre esas métricas (ni sobre las de la reconciliación de H6). Los logs del trabajo llevan solo ids.

## No cubierto

- **Contra doble, declarado**: en P7 la `fecha_inicio` del periodo 2 se adelanta a hoy por SQL (el reloj); la transición la
  hace el trabajo real. El cron cada minuto vive solo en el override temporal del guion del ensayo; en producción corre
  00:05 La Paz y **no se observó un disparo con el cron por omisión**. P6 sigue contra el doble del enfriamiento de EJEC5.
- Grupos `ACTIVO`/`EN_CURSO` (solo se ejercitó `CONFORMADO`; los otros entran por el mismo `IN`).
- Cambio de día en zona Bolivia vs UTC alrededor de medianoche (el test usa fechas explícitas).
- Regresión de los otros 14 servicios; CI; UI.

## Desvíos del plan

- El test se renombró a `CU21AperturaDePeriodosTest` para que corra en el corredor con Postgres (`integrationTest`).
- Se quitó la constante `TOPE_DE_PASADAS` (el barrido `sin-umbral-literal` la marcó).
- El guion `scripts/ciclo_central_recorrido.py` (de EJEC5) ganó la rama PASS de `P5·apertura` y el paso `P7`;
  `despliegue/ensayos/ciclo_central_stack.sh` gana el cron por minuto en su override temporal y necesita
  `python3 scripts/generar_compose.py` antes (en un clon limpio `servicios.yml` no existe; primer intento rc=5).
- H3.S1.M4 se agregó por pedido de la orquestadora (corrección R5-01 de REV-5).

## Riesgos residuales

- Si el trabajo no corre un día (caída), el periodo se abre en la vuelta siguiente; no hay alerta de «periodo con fecha
  cumplida todavía PROGRAMADO».
- `CU21AbrirPrimeraCuota.java:18,41` (aportes) dice que el periodo 1 está «todavía PROGRAMADO» al iniciar: ahora es falso
  como comentario/etiqueta (el valor no se usa para decidir nada). No se tocó (otra sesión en `aportes`).

## Decisiones y ambigüedades (a confirmar con Pablo)

- **A1**: el periodo 1 se abre al iniciar aunque su `fecha_inicio` sea futura (derivado de R-GRP-20 + CU-21 flujo 1).
- **A2**: los periodos 2..N se abren el día de su `fecha_inicio` (La Paz), en orden, solo en grupos `CONFORMADO|ACTIVO|EN_CURSO`
  (un `SUSPENDIDO` no abre).
- **A3**: resuelto en H5: las cuotas 2..N las genera `aportes` al consumir `grupos.periodo_abierto`; el endpoint de operaciones sigue existiendo (su retiro es parte de F2.L1.M04 y no se hizo).
- **R8-04 (REV-8)**: abrir N con N-1 impago o en un grupo `CONFORMADO` sin sorteo: decisión de Pablo; no se cambió.

## Candado de bloqueos (regla 65) al cerrar H7

`blocker_gate.py` señaló 15 microtareas `EN CURSO` de `docs/trabajo/2026-12-01-mvp-ciclo-central/PLAN.md`. Ese plan es el de la
orquestadora y llegó con el merge de `origin/claude/nice-mayer-29szbv` (último cambio `a41c792e`, no es de esta sesión).
- **La fila de este trabajo** es H2.S1.M24 (B-15). Su DoD es «revisora PASS EJEC-8», que depende de la próxima pasada de REV-8
  sobre `56e5b870`: no es un bloqueo de ejecución.
- **El resto** son trabajos delegados a otras sesiones ejecutoras, en curso.
- **Este plan** (`2026-12-01-ejec8-apertura-periodo/PLAN.md`) tiene 0 microtareas `EN CURSO` o `BLOQUEADO`.

No se editó el plan compartido: sus estados los consolida la orquestadora. Queda constancia acá.
