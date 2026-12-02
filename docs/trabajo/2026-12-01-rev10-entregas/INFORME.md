# INFORME — REV10 · revisión de `claude/mvp-ejec10-entregas-stepup` contra `origin/dev` (da44e755)

> **5.ª PASADA (head `5d022fee`) · WIP (parada ordenada) · veredicto parcial: FAIL.** R10-21 y R10-22 CERRADOS (anulación con evidencia de la identidad REAL de EJEC-13 aceptada; otra entrega/acto/monto → AP-CU28-20). **R10-23 SIGUE ABIERTO (Media latente)**: un intento con respuesta TIMEOUT se graba `FALLIDO`, así que la orden se anula sin confirmación del proveedor. Nuevo R10-25 Baja. Ver «5.ª pasada».
>
> **4.ª PASADA (head `93fccb49`) · VEREDICTO: FAIL.** **R10-21 ALTA**: anular con evidencia v2 real da 500 (`ck_evidencia_step_up_entrega_acto` no admite `ANULAR_DESEMBOLSO`); desde el corte, la única salida de una orden RETENIDA queda rota. **R10-22 MEDIA**: identidad v2 (ejec13 @4a36dd74) no conoce `ANULAR_DESEMBOLSO`. **R10-23 MEDIA latente**: anular sin confirmación del proveedor abre una ventana de doble pago. R10-18 cerrado en lo demás (RETENIDA, trigger en UPDATE, carreras OK); H10 y R10-20 PASS. Ver «4.ª pasada».
>
> **ADENDA (head `fb433aa1`): PASS** — control de actor operador (AP-CU22-22 / AP-CU28-14) rojo→verde; las 32 pruebas cambiadas no pierden ni debilitan aserciones. Abiertos sin cambio: R10-18 Media, R10-10 Baja.
>
> **3.ª PASADA (head `2d8b04b9`) · VEREDICTO: PASS con observaciones.** R10-14 CERRADO (corrección por la fuente única,
> con rastro, 2.ª corrida 0, CHECK + trigger). R10-16 y R10-17 CERRADOS. Nuevo: **R10-18 MEDIA** (órdenes en vuelo a una cuenta
> degradada siguen vivas, y acreditarlas no vuelve a mirar la cuenta: bloqueante para habilitar el webhook del proveedor) ·
> R10-19 INFO · R10-20 INFO. Abierto de antes: R10-10 (Baja). R10-15 se cuenta en REV-13. Ver «3.ª pasada» al final.
>
> 2.ª pasada (`ced6d9ea`): FAIL condicionado — R10-14 Alta. 1.ª pasada (`66a6bcc7`): FAIL — 1 Bloqueante · 3 Alta · 4 Media · 3 Baja · 2 Info.

- Fecha: 2026-12-02 · Revisor: sesión REV10 (solo lectura de producto; únicamente docs en `claude/mvp-rev10-entregas`)
- Método: lectura del diff completo de las áreas de dinero, ejecución real (PostgreSQL 16 + Testcontainers, rol real
  `svc_entregas`/`svc_nucleo_financiero`), pruebas de reproducción propias (temporales, borradas tras correr; fuente en
  `evidencia/r3-repro-fuente.java.txt`). No se confió en el `REPORTE.md` del trabajo revisado.

## Veredicto por ítem

| # | Ítem | Veredicto | Evidencia |
|---|---|---|---|
| 1 | Separación de funciones (fondear/autorizar/emitir) | **FAIL** | R1 en sí PASS (quien autorizó no emite, 422 AP-CU22-04, `ck_entrega_segregacion`). Pero el **emisor elige libremente la cuenta destino**: desvía el pozo a su propia cuenta → R10-01 (reproducido, `evidencia/r3-repro.txt`) |
| 1b | ¿La convivencia sin step-up hasta 15-12 abre algo sobre la separación? | PASS (no la abre) · ver R10-04 | R1 se decide antes y con independencia del step-up (`CondicionesDeEmision.java:57`); los tests de R1 corren con step-up en convivencia y siguen rechazando |
| 2 | Step-up: tokens manipulados | PASS | `CU22StepUpTest.evidenciasInvalidas` y equivalentes CU28/CU11 (firma ajena, otro `sub`, propósito RETIRO, otra `aud`, sin `acr=mfa`, no-JWT, vencida −1 s, `jti` reusado, acto que revierte no gasta) en verde en `r1`/`r5` |
| 2b | Step-up: ¿atada al recurso y al monto? | **FAIL** | No. Ni `entregaId` ni monto ni servicio en la evidencia; la misma evidencia `ADMIN`/`aud=aportaya-nucleo-financiero` se acepta en tres servicios con almacenes de `jti` distintos → R10-03 |
| 3 | `GET /entregas/mi-cobro` (IDOR, oráculo, mínimos, rastro, política nueva) | PASS (con R10-10 Baja) | Sin parámetro de identidad: participante lo resuelve `grupos` con el token de la persona; no integra → 403 igual exista o no el grupo (sin oráculo); respuesta mínima con cuenta enmascarada; rastro en la misma tx. Política `pol_registro_acceso_datos_propio` = INSERT solo con consultor = afectado = sesión: no permite fabricar rastro de otro (test `rls · INVALIDO` en verde con rol real) |
| 4 | `GET /billetera/retiros/{id}` | PASS (con R10-11 Baja) | Solo `enmascarado` (nunca número); lectura en `comun.registro_acceso_datos` con afectado = titular en la misma tx; permiso RETIRO_APROBAR/AUDITORIA_LEER + RLS; 404 sin distinguir ajeno/inexistente. Tests con rol real verdes |
| 5 | B-33: 0 datos financieros en la bitácora | PASS | `evidencia/r2-b33-grep.txt`: 149 líneas de bitácora de entregas en la corrida, **0** coincidencias de importes, número, documento, titular o entidad |
| 6 | Refondeo | **FAIL** | Permiso ENTREGA_EJECUTAR y rechazo AP-CU22-17 tras AUTORIZADA: PASS. La `Idempotency-Key` se **ignora**: dos reintentos = 2 eventos y dos reescrituras → R10-05 (reproducido) |
| 7 | Contratos «compatibles» | **FAIL** (redacción) | Ningún campo pasó a requerido hoy. Pero `saldoRetenido` pasó de requerido-y-decisorio a opcional-**ignorado** (cambio de semántica, 98.1.3) y `evidenciaMfa` pasará a obligatorio el 15-12 sin versión mayor → R10-09 |
| 8 | Tests con rol real + regresión `--rerun-tasks` + `ci_pasos.sh` | PASS | entregas 112/58/85/2 · núcleo 524/109/118/4 · 0 fallos/errores/omitidas (`r1`, `r5`); `ci_pasos.sh` «FALLOS: ninguno» (`r4`); avance 37/39 recalculado con `plan_status.py` |
| 9 | Palabras del reporte vs evidencia | **FAIL** (parcial) | Peldaño `TESTED` honesto. Sobre-afirma: «refondeo … Idempotency-Key» (se ignora), «contratos compatibles», y R1 presentado como cierre de la separación cuando el destino queda libre |
| B-48 | ¿CU-18 acepta auto-declaración del titular como verificación? | **FAIL → hallazgo R10-02** | Sí: `metodo` es texto libre y lo manda el propio titular; `DECLARACION_TITULAR` deja la cuenta `VERIFICADA` (reproducido) |

## Hallazgos

### R10-01 · BLOQUEANTE (preexistente, no cerrado por R1) · La orden de desembolso acepta como destino CUALQUIER cuenta verificada, no la del beneficiario
- Dónde: `servicios/entregas/src/main/java/bo/aportaya/entregas/aplicacion/CondicionesDeEmision.java:64`
  (`cuentas.ver(dsl, entrada.cuentaDestinoId())` sin comparar titular con beneficiario);
  `sql/40_reglas/restricciones.sql` `fn_des_validar_cuenta_destino` (solo estado y enfriamiento).
- Impacto: el autorizador firma «corresponde pagarle a X», pero el **emisor** decide a dónde va la plata. Una sola
  persona con ENTREGA_EJECUTAR desvía el pozo de cualquier entrega AUTORIZADA a su cuenta. Los cuatro ojos (R-SEG-04)
  no cubren el dato que importa; incumple 91.3.3 (desembolso a la cuenta verificada **del beneficiario**).
- Reproducción (rol real `svc_entregas`, `evidencia/r3-repro.txt`):
  ```text
  REV10 B-48 · verificar(metodo=DECLARACION_TITULAR) por el PROPIO titular -> estado=VERIFICADA
  REV10 R10-01 · orden=2b13e811-… estado=ENVIADA_A_PROVEEDOR esNueva=true · titular de la cuenta destino == emisor? true · == beneficiario? false
  ```
- Corrección: fijar el destino en la **autorización** (la firma cubre beneficiario + cuenta + neto) y que la orden
  solo pueda usar esa cuenta; respaldo en base (trigger que compare `orden_desembolso.cuenta_destino_id` con la cuenta
  autorizada de la entrega). Requiere participante→usuario desde `grupos` (mismo bloqueo que H6.S4.M3): sin eso, no
  habilitar la emisión manual.

### R10-02 · ALTA (B-48; preexistente, conocido como F3.L2.M03 sin hacer) · CU-18 acepta la auto-declaración del titular como verificación
- Dónde: `servicios/entregas/src/main/java/bo/aportaya/entregas/web/CuentasBancariasController.java:92` →
  `CU18RegistrarCuentaDestino.java:148,159`; contrato `metodo: { type: string, maxLength: 20 }` sin enum.
- Impacto: «VERIFICADA» no prueba nada: el propio dueño la marca con cualquier texto (`DECLARACION_TITULAR`,
  `MICRODEPOSITO` sin microdepósito). Solo el enfriamiento de 24 h separa el alta del cobro. Con R10-01, es el
  habilitante del desvío.
- Reproducción: las dos líneas `REV10 B-48` de arriba.
- Corrección: la de `ANEXO-L2-garantia-entregas.md` F3.L2.M03 — retirar `POST /cuentas-bancarias/{id}/verificacion`
  del dueño; solo un resultado firmado de un verificador de titularidad (o microdepósito confirmado) deja VERIFICADA.

### R10-03 · ALTA · La evidencia step-up no está atada al recurso, al monto ni al servicio: un MFA, varios actos
- Dónde: entregas `infraestructura/EvidenciaDeStepUpJwt.java:67-69`; núcleo `infraestructura/SegundoFactorStepUp.java:51-53`
  (+ `StepUpDeAprobacion.java:73`); identidad `infraestructura/EvidenciaDeStepUpJwt.java:70-72`. Los tres aceptan
  `aud=aportaya-nucleo-financiero` + `proposito=ADMIN`; consumen el `jti` en tablas distintas
  (`entregas.evidencia_step_up_entrega`, `evidencia_mfa_consumida`, `identidad.evidencia_step_up_consumida`).
- Impacto: una confirmación (vigencia PT5M, `CU04StepUp.java:52`) sirve para autorizar/emitir en entregas **y**
  aprobar un retiro en núcleo **y** un acto de admin en identidad. Dentro de entregas, la evidencia pedida para la
  entrega A autoriza la entrega B por otro monto: el segundo factor no confirma «qué» se firma.
- Reproducción: CONFIRMADO por lectura (comprobaciones idénticas, almacenes de `jti` separados). En runtime cruzado:
  BLOCKED — exige identidad + entregas + núcleo con el mismo JWKS levantados juntos.
- Corrección: audiencia por servicio (`aportaya-entregas`), claim de acto y recurso (`entregaId`, hash del neto)
  firmados por identidad y verificados contra el pedido; o consumo único del `jti` en identidad.

### R10-04 · MEDIA · Convivencia: hasta 2026-12-15 basta con omitir `evidenciaMfa`, y la fecha se puede correr sin límite
- Dónde: `ExigenciaDeStepUp.java:77`, `StepUpDeAprobacion.java:56`; `application.yml` (`ENTREGAS_STEP_UP_EXIGIDO_DESDE`,
  `NUCLEO_STEP_UP_EXIGIDO_DESDE`) y `docker-compose.coolify.yml:238,628`.
- Impacto: un token de acceso de operador robado autoriza/emite/aprueba sin segundo factor durante 13 días; la fecha
  es una variable de entorno sin tope ni ADR que la ate, así que la convivencia puede prolongarse en silencio. Solo
  queda un WARN (sin métrica ni alerta). No abre la separación de funciones (ítem 1b).
- Corrección: tope duro en el arranque (rechazar `exigido-desde` > fecha del ADR), métrica `step_up_ausente_total` con
  alerta, y declarar en el reporte que el control no está activo hasta esa fecha.

### R10-05 · MEDIA · El refondeo ignora la `Idempotency-Key` (operación de dinero sin clave, 91.1.4)
- Dónde: `servicios/entregas/src/main/java/bo/aportaya/entregas/web/EntregasController.java:201-203` (el parámetro
  `idempotencyKey` no se usa; `CU22EntregarPozoCompleto.refondear(UUID, ctx)` no la recibe);
  `RegistroDelFondeo.java:146-147` emite el evento y reescribe cifras en cada llamada mientras siga el faltante.
- Reproducción (`evidencia/r3-repro.txt`):
  ```text
  REV10 R10-05 · dos refondeos del mismo pedido (sin clave en el caso de uso) -> eventos pozo_refondeado=2 confirmado=5500.00
  ```
- Corrección: persistir la clave (`ClaveIdempotencia.deHecho("refondeo", key)`) y devolver el resultado guardado al
  reintento; test de doble disparo.

### R10-06 · ALTA · `GET /entregas` y `GET /entregas/{id}` se publicaron sin rastro de lectura (90.2.7)
- Dónde: `aplicacion/ConsultarEntregas.java:64,78` (sin escritura en `comun.registro_acceso_datos`); el trabajo lo
  declara H6.S4.M3 BLOQUEADO/DECISION_REQUIRED, pero el endpoint se expuso igual con beneficiario, bruto, deducciones
  y neto para tres permisos.
- Impacto: lecturas de datos financieros atribuibles a una persona sin rastro — exactamente lo que 90.2.7 prohíbe. La
  decisión pendiente justifica no exponer, no exponer sin control.
- Corrección: no publicar hasta la decisión, o registrar ya en una bitácora propia de entregas con `participante_id`
  como afectado y migrar cuando exista el mapeo.

### R10-07 · MEDIA · Núcleo en perfil `local` (servidor TEST) rechaza toda evidencia real de operador
- Dónde: `nucleo-financiero/.../infraestructura/SegundoFactorLocal.java:28` (`@Profile({"local","test"})`, `doble-local`
  false por omisión) frente a entregas, que valida el JWT real en todos los perfiles (`EvidenciaDeStepUpJwt.java`, comentario de clase).
- Impacto: en TEST, una evidencia presente → AP-CU11-07 siempre; desde 2026-12-15 no se podrá aprobar ni rechazar
  ningún retiro en TEST. Comportamiento distinto entre servicios para el mismo token.
- Reproducción: CONFIRMADO por lectura; en runtime BLOCKED (requiere el despliegue TEST).
- Corrección: `validarDeOperador` real (JWKS) también en `local`, como entregas.

### R10-08 · BAJA · Siguen públicos dos caminos de aprobación de retiro sin step-up
- Dónde: `ResolucionDeRetiro.java:191-198` y `CU11RetirarSaldo.java:151-158` (`aprobar(ordenId, ctx)`,
  `rechazarRevision(ordenId, ctx)`): no llaman a `stepUp.exigir`, ni siquiera después de la fecha. Hoy sin llamador web.
- Corrección: retirarlos o hacerlos pasar por `resolverConClave` con la evidencia.

### R10-09 · MEDIA · «Contratos compatibles» con cambio de semántica
- Dónde: `entregas.yaml:1266` (`saldoRetenido`: era requerido y decidía; ahora opcional, `deprecated` e **ignorado**);
  R2 convierte en 422 AP-CU28-04 emisiones que antes salían; `evidenciaMfa` (entregas 2.4.0 y núcleo 1.6.0) pasa a
  obligatorio el 15-12 sin versión mayor.
- Impacto: un consumidor que mandaba `saldoRetenido:false` para frenar una orden ahora la ve salir. El cambio es
  defendible por seguridad, pero no es «solo se agrega» (98.1.3).
- Corrección: declarar el cambio de semántica y la fecha de corte como incompatibles en el changelog del contrato,
  con aviso a los consumidores (portal/backoffice).

### R10-10 · BAJA · mi-cobro ignora el `estado` de la participación
- Dónde: `infraestructura/ParticipacionPorHttp.java:41`. Depende de que `grupos` devuelva solo vigentes (máx. 50): una
  persona de un grupo finalizado recibe 403 en vez de su cobro. Sin exposición de datos ajenos.

### R10-11 · BAJA · `puedeDecidir` engañoso para AUDITORIA_LEER
- Dónde: `ConsultarRetiro.java:43`: no mira el permiso; Auditoría recibe `true`. El servidor vuelve a decidir al
  aprobar: solo induce a error de UI.

### R10-12 · INFO · Fondear y autorizar puede hacerlo la misma persona; el autorizador puede «reintentar» la emisión
- No hay control `fondeada_por <> autorizada_por` (R-SEG-04 no lo pide: no es incumplimiento). Con la misma clave, el
  autorizador recibe la orden que emitió otro (`CU28EmitirDesembolso.java:82`, antes de R1): no crea nada.
  Las tres funciones juntas en una persona: **no** (R1 lo impide), pero ver R10-01, que vuelve irrelevante R1.

### R10-13 · INFO · Bitácora con `%n` literal y `usr=` con valores no-UUID (`bandeja`, `registro`)
- Visto en `evidencia/r2-b33-grep.txt`. No son datos financieros; fuera del alcance de B-33.

## Evidencia (en `evidencia/`)

| Archivo | Qué prueba |
|---|---|
| `r1-regresion-entregas.txt` | `check webTest integrationTest testBarrido --rerun-tasks`: 112/58/85/2, 0 fallos, BUILD SUCCESSFUL |
| `r2-b33-grep.txt` | 0 datos financieros en 149 líneas de bitácora real de entregas |
| `r3-repro.txt` + `r3-repro-fuente.java.txt` | R10-01, R10-02 (B-48) y R10-05 reproducidos con rol real |
| `r4-ci-pasos.txt` | `ci_pasos.sh` (de ejec7) sobre 66a6bcc7: FALLOS: ninguno |
| `r5-regresion-nucleo.txt` | núcleo 524/109/118/4, 0 fallos, BUILD SUCCESSFUL; pruebas nuevas con `SET LOCAL ROLE` |

```text
$ ./gradlew :servicios:entregas:check :servicios:entregas:webTest :servicios:entregas:integrationTest :servicios:entregas:testBarrido --rerun-tasks --continue
BUILD SUCCESSFUL in 1m 38s
integrationTest {'tests': 112, 'skipped': 0, 'failures': 0, 'errors': 0}
test {'tests': 58, 'skipped': 0, 'failures': 0, 'errors': 0}
webTest {'tests': 85, 'skipped': 0, 'failures': 0, 'errors': 0}
testBarrido {'tests': 2, 'skipped': 0, 'failures': 0, 'errors': 0}
$ ./gradlew :servicios:nucleo-financiero:check … --rerun-tasks --continue
BUILD SUCCESSFUL in 3m 15s
integrationTest {'tests': 524, …, 'failures': 0, 'errors': 0} · test 109 · webTest 118 · testBarrido 4
$ bash ci_pasos.sh
FALLOS: ninguno
```

## No cubierto
- Ataque cruzado de R10-03 en runtime (identidad + entregas + núcleo con un solo JWKS): BLOCKED, confirmado por lectura.
- R10-07 en el despliegue TEST real: BLOCKED, confirmado por lectura.
- `alg=none` / `iss` distinto / `jti` no-UUID no tienen test dedicado (el código los rechaza por lectura).
- `grupos` real para mi-cobro (el trabajo lo probó contra un doble; no se re-verificó).
- Portal/backoffice y `dart analyze`: fuera de esta revisión.


---

# 2.ª pasada — head `ced6d9ea` (2026-12-02)

Pedido de la orquestadora: reproducir cada cierre con test rojo→verde y rol real, intentar romper R10-01, confirmar «falla
cerrado» en runtime, compatibilidad de entregas 2.5.0 / núcleo 1.7.0 con sus consumidores, 91.6, `ci_pasos.sh` y regresión.

## Reproducción

| Comprobación | Resultado | Evidencia |
|---|---|---|
| Regresión entregas `--rerun-tasks` | PASS · 130/61/87/2, 0 fallos/errores/omitidas | `evidencia/r7-regresion-entregas-ced6d9ea.txt` |
| Regresión núcleo `--rerun-tasks` | PASS · 527/111/118/4, 0 fallos/errores/omitidas | `evidencia/r8-regresion-nucleo-ced6d9ea.txt` |
| `ci_pasos.sh` (de ejec7) | PASS · «FALLOS: ninguno» | `evidencia/r9-ci-pasos-ced6d9ea.txt` |
| Ataques propios a R10-01/R10-02, rol real `svc_entregas`, operador BACKOFFICE | 5/6 bloqueados; **A4 abre pago** | `evidencia/r6-ataques-2a-pasada.txt` (+ fuente) |

```text
REV10b A1 cuenta verificada de un TERCERO -> rechazada AP-CU28-12
REV10b A2 cuenta del beneficiario cambiada y en ENFRIAMIENTO -> rechazada AP-CU28-02
REV10b A3 el titular 'verifica' por API -> estado=PENDIENTE · orden -> rechazada AP-CU28-02
REV10b A4 cuenta AUTODECLARADA antes del fix (dato heredado) -> ORDEN EMITIDA estado=ENVIADA_A_PROVEEDOR esNueva=true
REV10b A5 fondeo con beneficiarioId de un COMPLICE (no titular del turno) -> rechazada AP-CU28-13
REV10b A6 INSERT directo como svc_entregas a cuenta ajena -> ERROR: R-DES-02: la cuenta destino ... no es del beneficiario
```
Rojo→verde de R10-01: en `66a6bcc7` la orden a una cuenta ajena salía (`r3-repro.txt`, «titular == emisor? true»); en
`ced6d9ea` la rechazan la app (A1, AP-CU28-12) y la base (A6, R-DES-02). El título cedido lo cubre el test del trabajo
(`CU28TitularDelDestinoTest.cesionDelDerecho`, verde en `r7`); no hay ningún escritor vivo de `cesion_derecho` (cesión
retirada, 410), y `fn_ent_usuario_beneficiario` exige `participante_destino_id = beneficiario`. La función es
`SECURITY DEFINER` con `search_path` fijo y ningún rol de servicio tiene `CREATE` en `aportes`/`entregas` (consulta en
`pg_proc`/`has_schema_privilege`): no se puede secuestrar por `search_path`. Un único camino de emisión
(`DesembolsosController` → `CU28EmitirDesembolso`) y el trigger `tg_orden_desembolso_cuenta_verificada` lo respaldan.

## Estado de los hallazgos de la 1.ª pasada

| ID | Estado | Cómo se comprobó |
|---|---|---|
| R10-01 | **CERRADO** | A1, A5, A6 (propios) + `CU28TitularDelDestinoTest` (6) en verde, rol real |
| R10-02 | **CERRADO para cuentas nuevas**; abierto para las heredadas → R10-14 | A3 (PENDIENTE) / A4 (paga) |
| R10-03 | **CERRADO** en entregas y núcleo (aud propia de entregas, `acto`+`recurso`+`monto`+`moneda`); residual en identidad → R10-15 | lectura de `EvidenciaDeStepUpJwt.atada`, `EvidenciaDeOperadorJwt.validar`; `CU22StepUpAtaduraTest`, `CU11AprobacionStepUpTest` verdes |
| R10-04 | **CERRADO** (tope fijo 2026-12-15 en código; fecha posterior no arranca) | `TopeDeConvivenciaTest` ×2 verdes; ver R10-16 |
| R10-05 | **CERRADO** (`pedido_refondeo` con `UNIQUE`, append-only; otra entrega → AP-CU22-21) | `CU22RefondeoIdempotenteTest` verde en `r7` (no re-atacado con prueba propia) |
| R10-06 | **CERRADO** (fila por afectado; sin titular → 503 AP-CU22-20 / omitida en bandeja) | `CU22LecturaDeEntregasTest` verde en `r7` |
| R10-07 | **CERRADO** (`EvidenciaDeOperadorJwt` `@Component` sin `@Profile`) | lectura + regresión núcleo |
| R10-08 | **CERRADO** (`resolverAprobacion` llama `exigirStepUp`, `ResolucionDeRetiro.java:235`) | lectura + regresión |
| R10-09 | **CERRADO** (2.5.0 / 1.7.0 declaran incompatibles con corte); impacto en consumidores → R10-16 | `git diff` de los yaml |
| R10-10 | ABIERTO (Baja) | sin cambios en `ParticipacionPorHttp` |
| R10-11 | **CERRADO** (`puedeDecidir` exige `puedeAprobar`, `ConsultarRetiro.java:44`) | lectura + regresión |
| R10-12 / R10-13 | Info, sin cambios | — |

## Hallazgos nuevos

### R10-14 · ALTA · Las cuentas autodeclaradas ANTES del fix siguen pagando: «falla cerrado» es falso para los datos heredados
- Dónde: no hay migración ni regla para las filas `VERIFICADA` existentes. Hasta `66a6bcc7`, `CU18RegistrarCuentaDestino.verificar`
  escribía VERIFICADA a pedido del propio titular, y nunca existió un verificador real, así que **toda** cuenta VERIFICADA
  de una base existente (TEST/producción) es autodeclarada. `CondicionesDeEmision.java` y `fn_des_validar_cuenta_destino` solo
  miran `estado_verificacion`.
- Reproducción: A4 (arriba): cuenta del beneficiario con `metodo_verificacion='DECLARACION_TITULAR'`, VERIFICADA y fuera de
  enfriamiento → `ORDEN EMITIDA ENVIADA_A_PROVEEDOR`.
- Impacto: el reporte de EJEC10 afirma «hasta entonces NINGUNA cuenta queda VERIFICADA por API y no hay desembolso posible
  (falla cerrado)». En una base con historia, hay desembolso posible a cuentas cuya titularidad nadie comprobó (91.3.3). El
  destino ya es del beneficiario (R10-01 cerrado), así que no es robo por un tercero, pero el número de cuenta no está
  verificado.
- Corrección: migración por la fuente única que pase a `PENDIENTE` (con su fila de historial y evento) toda cuenta VERIFICADA
  sin resultado de un verificador, y/o una columna `verificacion_ref` NOT NULL para VERIFICADA exigida por el trigger
  R-DES-02. Verificar en TEST con un conteo antes y después.

### R10-15 · MEDIA · Residual de R10-03: identidad sigue aceptando la evidencia de núcleo
- Dónde: `servicios/identidad/.../infraestructura/EvidenciaDeStepUpJwt.java:70-72` (sin cambios en este trabajo): acepta
  `aud=aportaya-nucleo-financiero` + `proposito=ADMIN` e ignora `acto`/`recurso`. Una evidencia v2 emitida para aprobar un
  retiro en núcleo también se gasta una vez en un acto de administración de identidad (almacenes de `jti` distintos).
- Reproducción: CONFIRMADO por lectura; en runtime BLOCKED (identidad todavía no emite v2).
- Corrección: incluir en el contrato step-up v2 la audiencia propia de identidad y su `acto`, y validarlos ahí.

### R10-16 · MEDIA · Corte del 2026-12-15 sin productores ni consumidores listos, y sin prórroga posible sin release
- Hechos: el tope está fijo en el código (`ExigenciaDeStepUp.TOPE_DE_CONVIVENCIA`, `StepUpDeAprobacion.TOPE_DE_CONVIVENCIA`);
  `identidad` no emite la evidencia v2 (sin cambios en `servicios/identidad`); `grupos` no publica `titularUsuarioId`;
  el backoffice aprueba retiros **sin** `evidenciaMfa` (`apps/backoffice/.../cu11-aprobacion-de-retiro.ts:17,31`).
  Ningún consumidor usa `saldoRetenido`, `mi-cobro` ni la emisión/autorización (la app móvil solo tiene un texto «Retenido»
  de billetera, otro concepto; `apps/web` no los usa).
- Impacto: desde el 15-12 se paralizan la aprobación de retiros con doble firma y toda emisión/autorización (falla cerrado,
  pero es una caída programada en 13 días). Es la decisión correcta en seguridad; el riesgo es de coordinación.
- Corrección: plan con dueño y fecha para identidad v2, grupos v2 y el backoffice antes del 15-12, o decisión registrada de
  aceptar la parálisis.

### R10-17 · INFO · `fn_ent_usuario_beneficiario` vive en el esquema `aportes`
- Se crea con el `search_path` de la base (primero `aportes`) y entregas la llama como `aportes.fn_ent_usuario_beneficiario`.
  Solo lee tablas de entregas y está bien blindada, pero la propiedad es de otro servicio (98.1). Moverla a `entregas`.

## 91.6
PASS con «no aplica» justificado: ninguna operación tocada escribe en el mayor; idempotencia ejercitada (refondeo, orden,
`jti`); la evidencia confirma el neto exacto con `BigDecimal.compareTo`; sin división ni redondeo
(`docs/trabajo/2026-12-01-ejec10-entregas-stepup/evidencia/h7-dinero-91-6.txt`, contrastado con el código).

## No cubierto (2.ª pasada)
- R10-05 y R10-06 no se re-atacaron con prueba propia: se apoyan en los tests del trabajo, verdes en mi corrida.
- Grep B-33 sobre la nueva corrida: no repetido (la corrida de ataques pisó los XML de `integrationTest`).
- R10-15 y el corte del 15-12 en runtime: BLOCKED (identidad v2 inexistente).


---

# 3.ª pasada — head `2d8b04b9` (2026-12-02)

| Comprobación pedida | Veredicto | Evidencia |
|---|---|---|
| Corrección R10-14 sobre una base **con historia** (esquema + semillas + dev de `origin/dev`, con cuentas VERIFICADA, PENDIENTE, en enfriamiento y una orden en vuelo) | PASS | `evidencia/r10-correccion-r1014-base-con-historia.txt` |
| Idempotente, por el mecanismo declarado (generada por `scripts/generar_ddl.py`, incluida en `sql/aplicar.sql`); 2.ª corrida 0 | PASS: bitácora R10-14 = 2 filas tras la 1.ª corrida y 2 tras la 2.ª; `VERIFICADA sin ref = 0` | ídem |
| Órdenes en vuelo a una cuenta degradada | **FAIL → R10-18** | ídem: orden `ENVIADA_A_PROVEEDOR` sigue viva con la cuenta en `PENDIENTE` |
| `GET /desembolsos/estado-de-las-firmas`: sin PII y sin acceso sin rol | PASS: devuelve solo una fecha, dos booleanos, un enum y un conteo (`additionalProperties: false`); sin token 401, PARTICIPANTE/BILLETERA_OPERAR 403 (`EstadoDeLasFirmasWebTest.negativos`, verde) | `r11` |
| Config inválida hace fallar el arranque | PASS para inválida y vacía (arranque real con `SpringBootTest`); la variable **ausente** usa el valor por omisión → R10-20 | `evidencia/r12-arranque-config-invalida.txt` |
| Ningún DDL de entregas toca el esquema `aportes` | PASS con una salvedad → R10-19: la única línea es `DROP FUNCTION IF EXISTS aportes.fn_ent_usuario_beneficiario(UUID)` (retira lo que la propia rama creó; `dev` nunca la tuvo); la función vive ahora en `entregas` con `search_path = entregas` | `git diff origin/dev 2d8b04b9 -- sql/ \| grep aportes\.` |
| Regresión `--rerun-tasks` | PASS · entregas 133/61/89/2 · núcleo 527/111/118/4 · 0 fallos/errores/omitidas | `evidencia/r11-regresion-ci-2d8b04b9.txt` |
| `ci_pasos.sh` | PASS · «FALLOS: ninguno» | ídem |

```text
## ANTES   (cuentas)  2ab5fc34 VERIFICADA MICRODEPOSITO en_enfriamiento=t · e45f98e9 VERIFICADA MICRODEPOSITO · 2228d056 PENDIENTE
           (orden)    3ec39908 ENVIADA_A_PROVEEDOR -> e45f98e9
## CORRIDA 1: psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql (2d8b04b9) -> exit=0
## DESPUES  2ab5fc34 PENDIENTE (sigue en enfriamiento) · e45f98e9 PENDIENTE · 2228d056 PENDIENTE
           3ec39908 | ENVIADA_A_PROVEEDOR | cuenta PENDIENTE
           bitacora R10-14 filas=2
## CORRIDA 2 -> exit=0 · bitacora R10-14 filas=2 · VERIFICADA sin ref=0
## funcion: entregas.fn_ent_usuario_beneficiario
```

## Hallazgos de la 3.ª pasada

### R10-18 · MEDIA (bloqueante para habilitar el webhook del proveedor) · Las órdenes en vuelo hacia una cuenta degradada siguen vivas y se acreditarían sin control
- Hechos: `fn_des_validar_cuenta_destino` es `BEFORE INSERT` (solo frena órdenes nuevas). La corrección R10-14 baja la cuenta a
  `PENDIENTE` pero no toca, ni cuenta, ni reporta las órdenes vivas hacia ella (reproducido: `3ec39908` queda
  `ENVIADA_A_PROVEEDOR` hacia una cuenta `PENDIENTE`). `CU28EmitirDesembolso.anotarRespuesta`
  (`servicios/entregas/src/main/java/bo/aportaya/entregas/aplicacion/CU28EmitirDesembolso.java:141`) pasa a `ACREDITADA` y
  emite el asiento sin volver a mirar la cuenta. Además `uq_orden_desembolso_entrega_viva` impide emitir otra orden para esa
  entrega, y no hay camino para anular la orden: la entrega queda trabada.
- Por qué Media y no Alta: hoy no hay forma de llegar a `ACREDITADA`. La anotación manual responde 410 y el webhook firmado
  no existe (P-14), así que no se mueve dinero. El reporte de EJEC10 no menciona las órdenes en vuelo.
- Corrección: en la corrección, listar y contar las órdenes vivas cuya cuenta se degradó y pasarlas a un estado de retención
  (o abrir una incidencia), con historial; en `anotarRespuesta` (y en el futuro webhook), rechazar o retener si la cuenta destino
  ya no está VERIFICADA con `verificacion_ref`; agregar un camino de anulación con cuatro ojos.

### R10-19 · INFO · El único DDL sobre `aportes` es el `DROP` de la función que la propia rama había creado ahí
- `sql/40_reglas/restricciones.sql`: `DROP FUNCTION IF EXISTS aportes.fn_ent_usuario_beneficiario(UUID)`. Es limpieza
  idempotente de un artefacto de esta misma rama, que nunca llegó a `dev`. Aceptable; se deja anotado porque el pedido era
  «ningún DDL de entregas toca `aportes`».

### R10-20 · INFO · «Falla si falta» no aplica si la variable no existe
- `application.yml:99` (entregas), `application.yml:34` (núcleo) y `docker-compose.coolify.yml:238,628` dan
  `2026-12-15T00:00:00Z` por omisión. Inválida o vacía sí frenan el arranque (`r12`). Sin el tope duro (retirado por
  decisión P-18), la fecha se puede correr por configuración; queda visible en la bitácora de arranque y en el GET nuevo.
  Es la decisión registrada; no se cuenta como defecto. El comentario de `ExigenciaDeStepUp.java:76` nombra
  `GET /entregas/firmas/estado`, pero la ruta real es `/desembolsos/estado-de-las-firmas`.

## Estado consolidado
- Cerrados: R10-01…09, R10-11, R10-14, R10-16, R10-17 (R10-02 con R10-14). R10-15: en REV-13.
- Abiertos: **R10-18 (Media)**, R10-10 (Baja); Info: R10-12, R10-13, R10-19, R10-20.

## No cubierto (3.ª pasada)
- Una base de TEST/producción real: se usó `dev` con datos sintéticos. La orden en vuelo y el enfriamiento se simularon con dos
  `UPDATE` declarados.
- Arranque real de núcleo con config inválida: solo se corrió el de entregas (el código es el mismo patrón).


---

# Adenda a la 3.ª pasada — head `fb433aa1` (H9, control REV-13 M1)

| Comprobación | Veredicto | Evidencia |
|---|---|---|
| Autorizar/emitir exigen sesión de operador (`ActoDeOperador`, rol `BACKOFFICE` del token) antes de tocar la base | PASS: con el control anulado (`if (false)`, solo en el worktree), `CU22ActorOperadorTest` queda ROJO (2/2); restaurado, VERDE | `evidencia/r13-fb433aa1-actor-operador.txt` |
| 403 con código en la web (AP-CU22-22 / AP-CU28-14) | PASS: `EntregasControllerWebTest` y `DesembolsosControllerWebTest` +2 aserciones cada uno, verdes | ídem |
| ¿Las pruebas cambiadas debilitaron alguna aserción? | PASS: el conteo de aserciones por archivo es igual o mayor (29→29, 54→54, 19→19, 26→26, 15→15, 47→47, 33→35, 15→17, 0→8 la nueva); las líneas quitadas solo cambian el contexto de firma (participante → operador / Tesorería); se conservan los códigos esperados (p. ej. AP-CU22-03) | ídem |
| Regresión entregas `--rerun-tasks` | PASS · 135/61/91/2, 0 fallos/errores/omitidas | ídem |
| `ci_pasos.sh` | PASS · «FALLOS: ninguno» | ídem |

Observación (sin severidad): el rol sale del token verificado (`ContextoSesion.rol()`), así que es identidad verificable (98.6).
El permiso fino lo sigue exigiendo la página. Núcleo (aprobar retiro) todavía no tiene el control equivalente: EJEC-10 lo anunció y
queda para cuando llegue. No se corrió la regresión de núcleo porque este delta no lo toca (`git diff --stat` solo muestra entregas).
R10-18 sigue abierto.


---

# 4.ª pasada — head `93fccb49` (diff `fb433aa1..93fccb49`, 2026-12-02)

| Comprobación pedida | Veredicto | Evidencia |
|---|---|---|
| Carrera: dos anulaciones simultáneas | PASS ×5: una `CANCELADA` y la otra AP-CU28-15 (candado sobre la orden) | `evidencia/r14-4a-pasada-reproducciones.txt` |
| Carrera: anular y emitir otra a la vez → nunca dos vivas | PASS ×5: anular `CANCELADA` + emitir AP-CU28-09; 0 vivas. Respaldo en base: `uq_orden_desembolso_viva_por_entrega` (`CANCELADA` excluida), y `traducir` usa el nombre nuevo (`CondicionesDeEmision.java:153`) | ídem |
| Carrera: anular mientras llega el pago del proveedor | PASS ×5: el pago informado gana el candado → anular AP-CU28-16; la orden sigue `RETENIDA`; incidencias abiertas | ídem |
| RETENIDA sin salida que acredite sin cuenta apta | PASS: el trigger R-DES-02 corre en `UPDATE OF estado` hacia `CREADA/ENVIADA/EN_PROCESO/ACREDITADA`; `sobreDetenida` nunca mueve una orden detenida; `CU28OrdenEnVueloTest.laBaseNoAcredita` (UPDATE directo, cualquier rol) verde | `r16` |
| Acto `ANULAR_DESEMBOLSO` de punta a punta | **FAIL → R10-21 y R10-22** | `r14` |
| Las 8 pruebas heredadas de H10 (núcleo) no pierden aserciones | PASS: conteos iguales o mayores (CU11AprobacionTest 28→28, CU11AprobacionStepUpTest 15→19, BilleteraAprobacionWebTest 13→15, …). La única línea `-` con aserción (`autoAprobacionProhibida`) se reescribe firmando como operador **el mismo usuario solicitante** y conserva `hasMessageContaining("propia solicitud")` | `r16` |
| R10-20: sin variables no arranca | PASS por lectura: `application.yml` sin valor por omisión; `ArranqueTest`/`ArranqueProduccionTest`/`ArranqueRecargaQrTest` la fijan explícitamente y `TopeDeConvivenciaTest` (+3) verde | `r16` |
| 91.6 | PASS «no aplica» justificado: RETENIDA y CANCELADA no escriben en el mayor (el asiento nace solo en ACREDITADA, `CU28EmitirDesembolso.anotarRespuesta`); no hay importes nuevos ni redondeo | lectura |
| Regresión `--rerun-tasks` | PASS · entregas 146/62/95/2 · núcleo 528/112/119/4 · 0 fallos/errores/omitidas | `r16` |
| `ci_pasos.sh` | PASS · «FALLOS: ninguno» | `r16` |

## Hallazgos de la 4.ª pasada

### R10-21 · ALTA · Anular con evidencia step-up real revienta en la base (500): la salida de RETENIDA no funciona
- Dónde: `sql/10_tablas/04_entregas_fondo/evidencia_step_up_entrega.sql:14`:
  `ck_evidencia_step_up_entrega_acto CHECK (acto IN ('AUTORIZAR_ENTREGA', 'EMITIR_DESEMBOLSO'))` (fuente: `scripts/modelo.py`).
  `CU28AnularOrden.anular` → `ExigenciaDeStepUp.exigir(..., Acto.ANULAR_DESEMBOLSO)` → `EvidenciaStepUpRepositorio.consumir`
  inserta `acto='ANULAR_DESEMBOLSO'`.
- Reproducción (rol real, convivencia vencida, evidencia v2 firmada por el JWKS de prueba, atada a la entrega y al monto de la orden):
  `IntegrityConstraintViolationException … violates check constraint "ck_evidencia_step_up_entrega_acto" · estado final=RETENIDA`.
- Por qué no lo vio la suite: las 32 aserciones de `CU28AnulacionTest` y las de `AnulacionDeOrdenWebTest` anulan **sin**
  evidencia (convivencia) o con un validador que siempre rechaza; ninguna llega a consumir un `jti` real.
- Impacto: hoy, una anulación con evidencia presente → 500 (no AP-CU28-20). Desde el corte de la convivencia, **toda**
  anulación falla: la orden RETENIDA queda trabada para siempre, porque es viva, bloquea emitir otra y no tiene otra salida.
  Falla cerrado (no paga), pero el camino que cierra R10-18 no existe.
- Corrección: ampliar el CHECK por la fuente única (`CK_AMPLIADOS` en `modelo.py`) con `ANULAR_DESEMBOLSO`, más una prueba de
  `CU28Anulacion` con evidencia v2 real (patrón `BaseDeStepUp`) en los tres niveles.

### R10-22 · MEDIA · Hueco de integración: identidad v2 no emite `ANULAR_DESEMBOLSO`
- `origin/claude/mvp-ejec13-stepup-v2` @4a36dd74: `servicios/identidad/.../dominio/AtaduraDeEvidencia.java:38-40` mapea solo
  `AUTORIZAR_ENTREGA`, `EMITIR_DESEMBOLSO` → `aportaya-entregas` y `APROBAR_RETIRO` (+ `RECHAZAR_RETIRO`) → núcleo; el enum del
  contrato (`identidad.yaml:2524-2527`) y el catálogo de operaciones no traen `ANULAR_DESEMBOLSO`. El contrato step-up de
  EJEC-10 (`docs/auditoria-produccion/contratos/step-up-jwt.md:74`) sí lo declara.
- Impacto: aun corregido R10-21, nadie puede pedir esa evidencia; desde el corte, anular es imposible.
- Corrección: sumar `ANULAR_DESEMBOLSO → aportaya-entregas` (recurso = entrega, monto = el de la orden) en EJEC-13, con su test.

### R10-23 · MEDIA (latente; bloqueante para habilitar el webhook) · Anular libera la entrega sin confirmar con el proveedor que no pagó
- `CU28AnularOrden.anular` solo exige que no haya un pago **ya informado** (`pagoInformado`). Una orden RETENIDA puede haber
  salido hacia el proveedor (`ENVIADA_A_PROVEEDOR` antes de retenerse). Si se anula, se emite otra y después el proveedor
  informa que pagó la primera, `sobreDetenida` solo anota el pago y abre una incidencia CRITICA: el doble pago ya ocurrió.
- Hoy no se mueve dinero (no hay webhook ni proveedor, P-14).
- Corrección: antes de liberar la entrega, exigir la confirmación del proveedor de que la orden no se ejecutó (o una anulación
  aceptada por el proveedor) cuando la orden llegó a `ENVIADA_A_PROVEEDOR`/`EN_PROCESO`.

## Estado consolidado (4.ª pasada)
- Cerrados: R10-01…09, R10-11, R10-14, R10-16, R10-17, R10-20; R10-18 cerrado en retención, trigger y carreras.
- Abiertos: **R10-21 (Alta)**, **R10-22 (Media)**, **R10-23 (Media, latente)**, R10-10 (Baja). Info: R10-12, R10-13, R10-19.
  R10-15 se cuenta en REV-13.

## No cubierto (4.ª pasada)
- R10-20 en un arranque real sin la variable: no se corrió (solo lectura + tests del trabajo).
- R10-23 en runtime: no hay proveedor ni webhook; el hallazgo sale de lectura más las carreras.
- La integración entregas ↔ identidad v2 en runtime: BLOCKED (EJEC-13 no está integrado en esta rama).


---

# 5.ª pasada — head `5d022fee` (WIP: se detuvo por pedido del usuario, 2026-12-02)

| Comprobación | Veredicto | Evidencia |
|---|---|---|
| R10-21: anular con evidencia v2 real | **PASS**: el CHECK de acto se amplió por la fuente (`modelo.py`/.puml → `generar_ddl`); la anulación con evidencia real llega a `CANCELADA` | `evidencia/r18-anulacion-identidad-real.txt` |
| R10-22: evidencia emitida por la identidad **real** de EJEC-13 (@0acace0b) | **PASS**: el `EmisorDeAcceso` y `AtaduraDeEvidencia` reales emiten `aud=aportaya-entregas, acto=ANULAR_DESEMBOLSO, recurso, monto, moneda` y entregas la acepta. La de otra entrega, otro acto (EMITIR) u otro monto → AP-CU28-20. No se ejercitó el desafío TOTP de `CU04StepUp`: se llamó al emisor real con una clave RSA generada | ídem |
| R10-23: una orden que llegó al proveedor solo se anula con cancelación CONFIRMADA | **FAIL → sigue abierto** | ídem |
| Pago tardío después de CANCELADA | PASS: la orden sigue CANCELADA, se abre una incidencia y la entrega no se da por entregada | ídem |
| ANULACION_PENDIENTE: salida y alerta | PARCIAL → R10-25: la incidencia de retención queda abierta (alerta). Solo **el mismo** operador puede reintentar; otro recibe AP-CU28-15 | ídem |
| Llamada al proveedor fuera de la tx y reintento idempotente | PASS: `pedir` (tx) → `proveedor.cancelar` (sin tx) → `resolver` (tx); clave `anulacion-<orden>` idéntica en los 3 reintentos. Un pago informado durante la pendiente impide confirmar (AP-CU28-16, vuelve a RETENIDA) | ídem |
| Deriva del esquema | PASS: `generar_ddl.py` + `git diff --exit-code -- sql/` en `ci_pasos.sh` | `r20` |
| Regresión `--rerun-tasks` | PASS · entregas 153/62/96/2 · núcleo 528/112/119/4 · 0 fallos | `r20` |
| `ci_pasos.sh` | PASS · «FALLOS: ninguno» | `r20` |

## R10-23 · MEDIA (latente) · SIGUE ABIERTO · un TIMEOUT del proveedor se graba FALLIDO y la orden se anula sin confirmación
- `RetencionDeOrdenRepositorio.llegoAlProveedor` y el trigger R-DES-07 miran `resultado IN ('PENDIENTE','TIMEOUT')`, pero
  **ningún código escribe `TIMEOUT`**: `RetencionEnVuelo.cerrarIntento` y `CU28EmitirDesembolso.anotarRespuesta` graban todo
  no-éxito como `FALLIDO` (con `codigo_error='TIMEOUT'`).
- Reproducción: orden emitida, respuesta `exitoso=false, codigoError=TIMEOUT` (desenlace desconocido) → RETENIDA. Con el
  proveedor en «no sabe», la anulación pasa directo a `CANCELADA` sin llamarlo (`claves al proveedor=[]`) y libera la entrega.
  Es justo el caso de doble pago que R10-23 debía cerrar.
- Corrección: grabar `TIMEOUT` (o tratar `codigo_error='TIMEOUT'` como llegado) y cubrirlo en el trigger y en la prueba.

## R10-25 · BAJA · ANULACION_PENDIENTE solo la puede retomar quien la pidió
- `CU28AnularOrden.pedir`: con `mia=false`, otro operador recibe AP-CU28-15. Si quien la pidió no está, nadie la mueve. Lo
  único que queda es la incidencia de retención abierta, sin reasignación ni job que reintente. Con el adaptador de producción
  (siempre «no se sabe») toda anulación de orden en vuelo queda así.

## No verificado (por la parada)
- La comparación de aserciones de las pruebas cambiadas (`CU28AnulacionTest` 11 líneas, `AnulacionDeOrdenWebTest`).
- Que el ejemplo retirado de `aportes` no tenga consumidores.
- La segunda vía de emitir con una ANULACION_PENDIENTE viva: mi prueba firmó mal la evidencia (AP-CU28-11, error mío); la base
  lo impide por `uq_orden_desembolso_viva_por_entrega`, que no excluye ANULACION_PENDIENTE (verificado por lectura).
