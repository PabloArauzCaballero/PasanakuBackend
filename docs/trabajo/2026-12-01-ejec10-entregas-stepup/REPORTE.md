# Reporte — EJEC10 · brechas S1 de entregas (B-12) y contratos de dinero con step-up (B-20)

> **AVANCE: 25 / 26 — 96,2 %.** (H4.S1.M2 A MEDIAS: el cliente Dart se generó pero no se analizó, no hay SDK de Dart en el contenedor.)

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec10-entregas-stepup` (desde `dev` `da44e755`)
- Peldaño de evidencia (regla 30), por área:
  - `entregas` (R1, R2, B1–B4, step-up, lecturas): **TESTED** — pruebas dirigidas con PostgreSQL real (Testcontainers) y el
    **rol real** `svc_entregas` (`SET LOCAL ROLE`), rojas antes y verdes después, + `check` (formato, barrido, cobertura).
  - `nucleo-financiero` (step-up de la aprobación, `GET /billetera/retiros/{id}`): **TESTED** — ídem con `svc_nucleo_financiero`.
  - Esquema: **TESTED** — `generar_ddl.py` ×2 idéntico, `aplicar.sql` sobre base existente y nueva, semillas ×2, humo 166/0.
  - **No** `VERIFIED`: no se levantó el stack con gateway ni el backoffice; la evidencia step-up la firma un **doble
    declarado** de `identidad` (JWKS real por HTTP, regla 65), no `identidad` real.

## Completado

| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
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
| H5.S1.M3 | Rama publicada y aviso a la orquestadora | `git ls-remote origin claude/mvp-ejec10-entregas-stepup` | PASS (salida abajo) |

## A medias

### H4.S1.M2 — Clientes generados (Angular / Dart)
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
| Fecha de fin de la convivencia del step-up (`aportaya.step-up.operadores.exigido-desde`, hoy 2026-12-15T00:00:00Z en los dos servicios) | DECISION_REQUIRED | Pablo / seguridad; se cambia por variable (`ENTREGAS_STEP_UP_EXIGIDO_DESDE`, `NUCLEO_STEP_UP_EXIGIDO_DESDE`) |
| Escenarios Gherkin de los criterios nuevos en `docs/CasosDeUso/CU-22`, `CU-28` y `CU-11` | TODO (fuera de mi alcance de archivos) | dueño de la bóveda; hoy las pruebas pasan el gate con el prefijo `rls ·` (corren con el rol real) |
| Retención en el **mayor** de `nucleo-financiero` como fuente de R2 | DECISION_REQUIRED (A1) | Tesorería + dueño de núcleo: publicar una consulta del saldo por pagar del periodo; hoy la fuente es el fondeo afirmado por `aportes` |
| Portal: mandar `evidenciaMfa`, usar `GET /entregas*` y `GET /billetera/retiros/{id}` | TODO (otra sesión, `apps/**`) | la sesión del portal |
| Verificación contra `identidad` real (no el doble) y con gateway | TODO | stack completo (guion de ejec5) + un operador con TOTP |

## Evidencia

Índice de `evidencia/`: `h0-base-entregas.txt` · `h1-h2-esquema.txt` · `h1-rojo-antes.txt` · `h1-b1.txt` ·
`h1-h3-verde-despues.txt` · `h2-h3-nucleo.txt` · `h4-artefactos.txt`.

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
```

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
- `identidad` real emitiendo la evidencia (se usó un doble que firma con un JWKS real), gateway y backoffice: no se levantaron.
- `dart analyze` del cliente Dart (sin SDK).
- Rastro de lectura de `GET /entregas*` en `comun.registro_acceso_datos`: `entregas` no conoce el `usuario_id` del
  beneficiario (solo `participante_id` de `grupos`); la respuesta no lleva datos personales (solo identificadores e importes).
- La regla «fondeador ≠ autorizador» que sugería R4-01 «si aplica»: no se agregó (no la pidió la orquestadora); `fondeada_por`
  ya permite hacerla.
- Prueba de contrato productor de `aportes` para el 422 `AP-CU21-05` (no es mi servicio).

## Desvíos del plan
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

## Riesgos residuales y deuda
- **Convivencia**: hasta la fecha de corte, una autorización/emisión/aprobación sin evidencia pasa (con aviso en bitácora).
  Es el estado actual del sistema, no una regresión; el corte es una variable.
- `AP-CU28-08` está repetido desde antes (422 retenida por medida / 410 respuesta manual): anotado en el contrato, no
  renumerado para no romper clientes.
- El mojibake de `TraduccionDeRestricciones` (`Properties.load` en ISO-8859-1) sigue para las DEMÁS reglas traducidas desde
  la base: `plataforma/**` está fuera de alcance. B4 se cerró en `entregas` porque R-DES-01 ya no llega a esa traducción.
- `puedoAutorizar`/`puedoEmitir`/`puedeDecidir` son ayudas de UI: el servidor vuelve a decidir en cada acto.

## Decisiones y ambigüedades (a confirmar)
- A1 · «saldo retenido» = fondeo `FONDEADO` de esa entrega que cubre su neto · Tesorería / dueño de núcleo.
- A2 · Propósito `ADMIN` y audiencia de identidad para los tres actos de operador · seguridad.
- A3 · Convivencia con fecha 2026-12-15T00:00:00Z · Pablo.
- A4 · «Último cambio de cuenta» = `instrumento_fondeo.verificado_en` · negocio.
- A5 · Separación de funciones con el código existente `AP-CU22-04` (422) también en CU-28.
- Versionado: cambio **compatible** (campos opcionales nuevos, operaciones nuevas, `saldoRetenido` opcional y `deprecated`
  pero aceptado) en vez de versión nueva, porque ningún cliente integrado en `dev` llama hoy a `autorizarEntrega` ni a
  `emitirOrdenDesembolso`, y el portal de retiros sigue funcionando durante la convivencia (regla 96.4.1, 98.1.3).

## Recursos
- Al cerrar: contenedor `pg-ejec10` (Postgres para jOOQ) y `dockerd` levantados por esta sesión → se bajan antes de
  terminar (ver el mensaje de cierre).
