# Plan — MKT Ola 2 · L2: billetera y retiros del socio (nucleo-financiero)

- Fecha: 2026-12-05 · Repos afectados: PasanakuBackend (solo `servicios/nucleo-financiero` y `packages/simulado`) ·
  Rama: `claude/mkt-ola2-L2-billetera` desde `origin/claude/marketplace-ola2-plan` (PR #620) ·
  Predecesor: [../LOTES-OLA-2.md](../LOTES-OLA-2.md) «Prompt L2», [../PLAN.md](../PLAN.md) H2.S5.M1–M3 y H2.S6.M1–M5.
- Resultado observable: el ADMIN o VENTAS de un socio ve en el portal su billetera calculada del mayor (disponible,
  por liberar, en retiro) y sus movimientos; el ADMIN retira su saldo a la cuenta verificada del negocio con segundo
  factor, sin comisión, detrás de la bandera; `pagarAlAliado` acredita la cuenta `SOCIO_COMERCIAL` del socio.
- Kill-test: `pagarAlAliado` de una retención con `socioComercialId` deja el crédito en `OBLIGACION_ALIADOS` y no en
  la cuenta del socio (o la segunda llamada escribe otro asiento); o `GET /billeteras-de-socio/{id}` con publicidad
  caída devuelve un número.

## Alcance
- IN: exactamente los archivos de «archivos L2» de `LOTES-OLA-2.md` (subpaquetes nuevos `socios/` en main y test,
  `BilleterasDeSocioController`, `CU13PagarAlAliado`, `CU13RetenerSaldo`, `CuerpoDeRetencion`, `SolicitudDeRetiro`,
  `RetencionRepositorio`, `CuentaBilleteraRepositorio`, `MapeoDeBilletera`, `application.yml`, el webTest del
  controlador, los siete ejemplos de `packages/simulado/ejemplos/nucleo-financiero/` y esta carpeta).
- OUT (aunque se vea roto): contratos `*.yaml`, `sql/**`, `docs/entidades/**`, compose/Coolify, `CU11RetirarSaldo`,
  `ReglasDeRetiro`, pruebas existentes de CU-11/CU-13/CU-139 (siguen verdes SIN tocarlas), la instrucción al proveedor
  de una orden AUTORIZADA en producción (H8-01, es F3.S5.M2), la reclasificación del saldo histórico de
  `OBLIGACION_ALIADOS` (decisión de contabilidad).
- Dependencias de otros lotes por contrato, con doble declarado en tres niveles (regla 65):
  - publicidad `consultarRepresentacion` (L1): correcto = ADMIN/VENTAS/ATENCION · límite = sin vínculo (404) y socio
    SUSPENDIDO · inválido = no responde / 5xx / cuerpo ilegible / otro socio en la respuesta → 503 sin números.
  - publicidad razón social + NIT del socio (L1: `verExpedienteDeSocio` para el operador, `verPerfilDelPortal` para el
    ADMIN, con el token de quien pide): correcto = coincide · límite = mayúsculas/espacios distintos, NIT con espacios ·
    inválido = no coincide (422 AP-CU149-05), socio inexistente (404), no responde (503).

### Ambigüedades y brechas registradas (supuesto tomado · a quién confirmar)
| # | Tema | Supuesto | Confirma |
|---|---|---|---|
| A-L2-1 | PLAN de la Ola 2 dice «ATENCIÓN → 404» y «VENTAS → 404» en retiro; el CU-148/149 y el prompt L2 dicen 403 AP-CU148-01 / AP-CU149-02 | Manda el CU y el contrato: 403 con código | Orquestadora |
| A-L2-2 | Nivel de debida diligencia de la cuenta SOCIO_COMERCIAL (define qué límite de RETIRO aplica, R-LIM-01) | `ESTANDAR` (KYB «paquete estándar», D11) | Cumplimiento |
| A-L2-3 | Umbral de doble aprobación del retiro del socio | El mismo de CU-11 (`aportaya.retiro.doble-aprobacion-desde`) | Pablo / Cumplimiento |
| B-L2-1 | Brecha de esquema: `instrumento_fondeo` no tiene columna para el número cifrado ni `registrado_por` | Se guarda hash con pimienta + enmascarado (igual que el instrumento de la persona); quién registró queda en `respuesta_idempotente` (operación `REGISTRAR_CUENTA_SOCIO`); sin ese rastro la verificación se niega (403 AP-CU149-04, falla cerrado). Cambio exacto pedido: `instrumento_fondeo.registrado_por UUID NULL FK identidad.usuario` y `numero_cifrado TEXT NULL` | Orquestadora (PR de esquema) |
| B-L2-2 | Brecha de contrato: `consultarRepresentacion` no trae razón social ni NIT | Se piden con el token de quien opera a `verExpedienteDeSocio` (operador) o `verPerfilDelPortal` (ADMIN), por contrato | Orquestadora / L1 |
| B-L2-3 | Brecha de despliegue: el compose de nucleo no tiene `URL_PUBLICIDAD`, `URL_IDENTIDAD`, la cuenta de servicio `SERVICIO_NUCLEO_FINANCIERO` ni `SOCIOS_CUENTAS_PIMIENTA` | Defaults de red (`http://publicidad:8080`, `http://identidad:8080`); sin credencial → 503 AP-CU148-02 (falla cerrado); sin pimienta → registrar 503; config a medias → no arranca (90.3.4) | Despachadora (compose) |

## H1 — Billetera y retiros del socio en nucleo-financiero
**CA:** Dado un socio con ventas liberadas, cuando su ADMIN consulta la billetera, entonces ve el disponible calculado
del mayor y puede retirarlo a la cuenta verificada fuera del enfriamiento, una sola vez por clave, sin comisión.
**Relevo 2 2026-12-05 (15:00 UTC):** retomado desde `da9a10a14` (M3 WIP); merge de `origin/claude/marketplace-ola2-plan` ya al día.
**Relevo 2026-12-05 (14:00 UTC):** la sesión anterior se cortó con solo este PLAN empujado; se retomó desde `13fc1d9f4`
(merge de `origin/claude/marketplace-ola2-plan`: ya al día). Commit + push tras cada microtarea.

**DoD:** los comandos de «DoD» de L2 en `LOTES-OLA-2.md` con salida literal en `evidencia/` + los cinco puntos de la
regla 91.6 en `REPORTE.md`.
**Estado:** HECHO (10/10; el gate de `verificar_criterios` quedó resuelto por #679)

### H1.S1 — Saldo por socio (H2.S5.M1–M3, CU-148)
**CA:** la retención guarda el socio; `pagarAlAliado` acredita la cuenta del socio; la billetera se autoriza por
publicidad y falla cerrado.
**DoD:** integrationTest PG real + webTest + unitarios en tres niveles.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 (H2.S5.M1) | Retención `COMPRA_A_ALIADO` con `socioComercialId` (MapeoDeBilletera, CU13RetenerSaldo, CuerpoDeRetencion, RetencionRepositorio) | con socio → la fila lo guarda; otro motivo con socio → 422 AP-CU13-05 | `integrationTest --tests '*CU148RetencionConSocioTest'` verde | HECHO — 4/4 PASS, [evidencia](evidencia/H1.S1.M1-retencion-con-socio.txt) |
| H1.S1.M2 (H2.S5.M2) | `pagarAlAliado` con socio abre/encuentra la cuenta SOCIO_COMERCIAL (ON CONFLICT, R-BIL-34) y la acredita por precio − comisión; sin socio como hoy | asiento cuadra; repetición sin segundo asiento; dos aperturas → una cuenta; CU-139 existentes verdes | `integrationTest --tests '*CU148PagoAlSocioTest' --tests '*CU13PagoAlAliado*'` verde + ASIENTO pegado | HECHO — 7/7 + CU-139 13/13 + cierre 5/5 PASS, [evidencia](evidencia/H1.S1.M2-pago-al-socio.txt) |
| H1.S1.M3 (H2.S5.M3) | `consultarBilleteraDeSocio` / `listarMovimientosDeSocio` + `RepresentacionPorHttp` (timeout 2 s, circuit breaker, falla cerrado) + `SaldoDeSocio` | ADMIN/VENTAS ven; ATENCIÓN 403 AP-CU148-01; no representa 404; publicidad caída 503 sin números | `test --tests '*SaldoDeSocioTest' --tests '*RepresentacionPorHttpTest'` + `webTest` + `integrationTest --tests '*CU148BilleteraDeSocioTest'` verdes | HECHO — unit 3+3, integ 6/6 (PG real), web 9/9; 1 PRODUCT_BUG corregido (mapeo por nombre), [evidencia](evidencia/H1.S1.M3-billetera-del-socio.txt) · contra DOBLE de publicidad |

### H1.S2 — Retiro del socio (H2.S6.M1–M5, CU-149)
**CA:** solo ADMIN, con step-up, solo disponible, a cuenta verificada fuera del enfriamiento, sin comisión; doble envío
no duplica; bandera apagada 409.
**DoD:** integrationTest PG real (concurrencia incluida) + webTest con la bandera en los dos valores.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 (H2.S6.M1) | `registrarCuentaBancariaDeSocio` / `consultarCuentaBancariaDeSocio` sobre `instrumento_fondeo` (hash con pimienta, enmascarado, titular validado, enfriamiento configurable) | registrar → PENDIENTE y `bloqueado_hasta = ahora + enfriamiento`; titular ≠ socio 422 AP-CU149-05; misma cuenta en otro socio 409 AP-CU11-04 | `integrationTest --tests '*CU149CuentaDelNegocioTest'` verde | HECHO — integ 11/11 (PG real) + web 11/11; 2 rojos corregidos (PRODUCT_BUG CAST timestamptz, TEST_BUG), [evidencia](evidencia/H1.S2.M1-M2-cuenta-del-negocio.txt) · contra DOBLE de publicidad |
| H1.S2.M2 (H2.S6.M2) | `verificarCuentaBancariaDeSocio` (operador distinto de quien registró) | mismo operador → 403 AP-CU149-04; otro → VERIFICADO sin acortar el enfriamiento | `integrationTest --tests '*CU149CuentaDelNegocioTest'` verde | HECHO — casos `M2 ·` (cuatro ojos 403 AP-CU149-04, verificar sin acortar, 409 AP-CU149-03, sin rastro falla cerrado) en la misma corrida 11/11, [evidencia](evidencia/H1.S2.M1-M2-cuenta-del-negocio.txt) |
| H1.S2.M3 (H2.S6.M3) | `solicitarRetiroDeSocio` reusando `SolicitudDeRetiro` (CU-11) con costo 0 | enfriamiento 422 AP-CU11-03; sin step-up 422 AP-CU11-02; sin verificar 409 AP-CU149-03; misma clave → misma orden; dos simultáneos por el total → uno | `integrationTest --tests '*CU149RetiroDelSocioTest'` verde + ASIENTO del pago y CONTRA-ASIENTO | HECHO — integ 8/8 (PG real) + web 14/14 + regresion CU11* 86/86; ASIENTO, IDEMPOTENCIA, CONCURRENCIA, REVERSA pegados; [evidencia](evidencia/H1.S2.M3-retiro-del-socio.txt) · contra DOBLES (publicidad, step-up, proveedor) |
| H1.S2.M4 (H2.S6.M4) | Bandera `aportaya.socios.retiros.habilitados` (`BanderaDeRetirosDeSocio`) | apagada → 409 AP-CU149-01 sin efecto; encendida → el retiro llega al caso de uso | `test --tests '*BanderaDeRetirosDeSocioTest'` + `webTest` (dos clases, propiedad en true y false) | HECHO — unit 3/3, web apagada 1/1 (409 sin llegar al caso de uso) y encendida 1/1 (201), [evidencia](evidencia/H1.S2.M4-bandera.txt) |
| H1.S2.M5 (H2.S6.M5) | `listarRetirosDeSocio` | del más nuevo al más viejo, desempate por id, cursor estable | `integrationTest --tests '*CU149RetiroDelSocioTest'` + `webTest` | HECHO — integ caso `M5 ·` PASS (8/8) + web 15/15 (200 enmascarado + cursor, 403, limite 51 → 400), [evidencia](evidencia/H1.S2.M5-listar-retiros.txt) |

### H1.S3 — Cierre
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Ejemplos de `packages/simulado` de las siete operaciones | cada JSON valida contra su esquema del contrato | `python3 -I scripts/verificar_simulado*.py` (o el validador del paquete) EXIT 0 | HECHO — los 7 validan contra su esquema (vitest `ejemplos-contra-esquema`); la suite del paquete da EXIT=1 por UN rojo preexistente y ajeno (publicidad/listarCatalogoDeAliados, sin cambios en esta rama), [evidencia](evidencia/H1.S3.M1-simulado.txt) |
| H1.S3.M2 | DoD de L2 completo: deriva, aplicar.sql, suites, gates, regla 91.6 | todas las salidas literales en `evidencia/` | comandos del bloque DoD de L2 | HECHO — cierre R4 sobre `origin/dev` (056be92bd), corregido en R5 (clase de mutantes renombrada a `CU148MutantesDeLaBilleteraTest`; `test` 145/0 fallos sin initializationError y `integrationTest` 123 clases/642 tests/0 fallos re-corridos, [R5-test](evidencia/R5-test.txt), [R5-integrationTest](evidencia/R5-integrationTest.txt)): deriva EXIT 0, `aplicar.sql` EXIT 0 (0 ERROR), `test` 145 / `webTest` 154 / `integrationTest` 642 / `contractTest` 12 / `testBarrido` 4, 0 fallos 0 omitidos; `verificar_pruebas_web`, `verificar_criterios` (EXIT 0 con #679 en dev), `verificar_boveda`, `verificar_seguridad` EXIT 0; 91.6 en el REPORTE. [evidencia](evidencia/R4-dod-completo.txt) · Re-ejecutado 2026-12-07 sobre `dev` (con #679): `python3 scripts/verificar_criterios.py` EXIT 0, «130 verificados · Sin divergencias entre la bóveda y el código» ([salida](../../../2026-12-07-conciliacion-planes/evidencia/h1s3m2-verificar-criterios.txt)) |

## H2 — Arreglos de la revisión R0 de #636 (veredicto FAIL, `veredictos/R0-636.md` en #651)
**CA:** Dado el veredicto R0 de #636, cuando se aplica cada arreglo, entonces cada hallazgo tiene una prueba que fallaba
antes y pasa después (o queda registrado como `DECISION_REQUIRED` con a quién), la rama no tiene conflicto con `dev` y la
CI del head está toda verde.
**DoD:** por microtarea su comando con salida en `evidencia/R0-*.txt`; al cierre `spotlessApply`, `testBarrido`,
`verificar_criterios`, suites de nucleo-financiero en PG 16 real, regla 91.6 en el REPORTE, `gh pr checks 636` verde.
**Arreglo 2026-12-05 (sesión arregladora):** merge de `origin/claude/marketplace-ola2-plan` (#620 tras su R0) y de
`origin/dev` sin conflictos (`c99d4920e`, `b00e03058`); `compileTestJava` EXIT 0.
**Estado:** EN CURSO

| ID | Hallazgo | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|---|
| H2.S1.M0 | H8 | Merge de la orquestadora y de `dev` (merge, no rebase) | `git merge-tree` contra `origin/dev` sin conflictos; compila | `git merge-tree --write-tree origin/dev HEAD` EXIT 0 + `compileTestJava` EXIT 0 | HECHO — [evidencia](evidencia/R0-M0-merge.txt) |
| H2.S1.M1 | H1 (ALTA) | Sacar `@Transactional` de los 5 métodos de `RetirosDeSocio`, `ConsultarBilleteraDeSocio`, `CuentaDelNegocioDeSocio`: controles remotos antes, escritura/lectura en `TransactionTemplate` | durante `consultarRepresentacion`, `datosDelSocio` y el step-up no hay transacción activa (sonda con el proxy real de Spring) | `integrationTest --tests '*SinTransaccionDuranteLlamadasTest'` verde (rojo antes) + `*CU148*` `*CU149*` verdes | HECHO — rojo antes 3/3, verde despues 40/40 (PG 16 real), [evidencia](evidencia/R0-H1-sin-transaccion.txt) |
| H2.S1.M2 | H2 (ALTA) | Prueba de base existente: índice de la Ola 1 (sin `NULLS NOT DISTINCT`) → re-aplicar el DDL de `30_indices` → misma cuenta en otro socio 409 `AP-CU11-04` y re-registro del mismo socio en PENDIENTE | dos socios no comparten cuenta tras la secuencia de R0-620; el `ON CONFLICT` infiere el índice | `integrationTest --tests '*CU149CuentaEnBaseExistenteTest'` verde | HECHO — sonda roja sin DDL (otro socio registra), verde con la secuencia de aplicar.sql; el DDL de #620 mantiene el indice compuesto, el ON CONFLICT no cambia, [evidencia](evidencia/R0-H2-indice-base-existente.txt) |
| H2.S1.M3 | H3 (ALTA) | Regla 91.6: cuadre libro↔mayor y reversa de un retiro pagado | el REPORTE declara qué cuadra contra qué; la reversa de un retiro pagado genera su contra-asiento o queda `DECISION_REQUIRED` | evidencia pegada `evidencia/R0-H3-dinero.txt` | HECHO — superado por R1 (mayor por evento) y R2 (cuenta real `2.3.02`, decisión de Pablo): cinco puntos de la 91.6 con asientos/idempotencia/cuadre desde el mayor/reversa (contra-asiento CU-14)/redondeo, [R2-mayor-cuenta-real.txt](evidencia/R2-mayor-cuenta-real.txt), re-corrida verde en R4 [R4-dod-completo.txt](evidencia/R4-dod-completo.txt). Declarado: consumo del mayor APAGADO por omisión en producción/staging hasta mapeo `SALDO_USUARIOS` real (decisión registrada) |
| H2.S1.M4 | H4 (MEDIA) | `monto <= 0` en `solicitarRetiroDeSocio` → 400 `AP-VAL-01` campo `monto` sin llegar al caso de uso | `0.00` → 400; `0.01` → 201 | `webTest --tests '*RetirosDeSocioWebTest'` verde (rojo antes: 500) | HECHO — rojo antes (500 / IllegalArgumentException), verde despues web 19/19 + integ 9/9, [evidencia](evidencia/R0-H4-retiro-cero.txt) |
| H2.S1.M5 | H5 (MEDIA) | Renombrar a `CU148ConsultarBilleteraDeSocio`, `CU149CuentaDelNegocioDeSocio`, `CU149RetirarSaldoDelSocio`; alinear `@DisplayName` con los gherkin | `verificar_criterios` no lista CU-148/149 en «pendientes» y no da fallas de CU-148/149 | `python3 scripts/verificar_criterios.py --servicio nucleo-financiero` (fallas de CU-14 por el glob del script: de la orquestadora) | HECHO — `git merge origin/claude/fix-verificar-criterios-cu` (PR #679, decisión A de Pablo, el script no se tocó): `python3 scripts/verificar_criterios.py` → `Sin divergencias entre la boveda y el codigo.` EXIT 0, con los 4 criterios nuevos de CU-148 incluidos ([evidencia](evidencia/R1-gates.txt)) |
| H2.S1.M6 | H6 (MEDIA) | Secretos con valor por omisión en `application.yml` | `SecretosSinDefaultBarridoTest` verde sin debilitarlo | `./gradlew :plataforma:comun-pruebas:testBarrido` | HECHO — `testBarrido` verde (SalidasSensibles y SecretosSinDefault), [evidencia](evidencia/R0-M5-M6-test-web-barrido.txt) |
| H2.S1.M7 | H7 (MEDIA) | `DatosDelSocioPorHttpTest` con servidor HTTP real en tres niveles | correcto (ruta por `QuienOpera` + token), límite (404 → `NoExiste`, acentos), inválido (500, >2 s, otro socio, sin nit, token vacío → `NoVerificable`) | `test --tests '*DatosDelSocioPorHttpTest'` verde | HECHO — unit 3/3 + caso 503 en integracion; TEST_BUG del servidor de un hilo corregido, [evidencia](evidencia/R0-H7-datos-del-socio.txt) · contra DOBLE |
| H2.S1.M8 | H9 (MEDIA) | `BaseDeRetiroDeSocio` borra en `@AfterEach` los límites que insertó | CU-11 corre verde después de una prueba de L2 en la misma JVM | `integrationTest --tests '*CU149RetiroRechazosTest' --tests '*CU11AprobacionIdempotenciaTest'` verde + sonda de orden | HECHO — prueba determinista roja antes (3 limites quedaban), verde despues; CU-11 6/6 en la misma JVM, [evidencia](evidencia/R0-H9-catalogo.txt) |
| H2.S1.M9 | H10 (MEDIA) | Matar M6 (representación de otra persona → 503) y M8 (misma clave, otro titular → 409 `AP-CU11-13`) | cada mutante aplicado hace fallar una prueba | `test --tests '*RepresentacionPorHttpTest'` + `integrationTest --tests '*CU149CuentaDelNegocioTest'` verdes; mutantes muertos pegados | HECHO — M6 muere («but was: ADMIN») y M8 muere (AP-CU11-13), [evidencia](evidencia/R0-H10-mutantes.txt) |
| H2.S1.M10 | R0-620 #7 | Step-up al registrar la cuenta del negocio cuando registra un usuario del socio (`evidenciaMfa`): sin ella 422 `AP-CU11-02`; inválida/ajena/usada 422 `AP-CU11-07`; fuera de la transacción | la cuenta no cambia sin step-up; el operador KYB no la envía | `integrationTest --tests '*CU149CuentaDelNegocioTest'` + `webTest` verdes | HECHO — integ 14/14 + web 12/12; el mutante «sin step-up» muere en 2 pruebas, [evidencia](evidencia/R0-M10-step-up-registro.txt) |
| H2.S1.M11 | B2–B6 (BAJA) | `motivo` al RECHAZAR queda registrado; 503 de configuración con mensaje propio; `solicitadoEn` = `solicitada_en`; casos de M4/M5/M14; M13 documentado | cada mutante B5 muere; respuestas coinciden | `test`/`webTest`/`integrationTest` dirigidos verdes | A MEDIAS — qué anda: `solicitadoEn`, mensaje del 503 sin pimienta, y ahora los mutantes M4 (moneda en `porLiberar`), M5 (cuenta CERRADA) y M14 (desempate por id) con `CU148MutantesDeLaBilleteraTest` 3/3 PASS en PG 16 real y los tres mutantes aplicados juntos dan 3/3 rojos ([R4-M11-mutantes.txt](evidencia/R4-M11-mutantes.txt)). Qué no anda: `motivo` al RECHAZAR una cuenta del negocio se sigue ignorando. Qué falta: columna nueva en `instrumento_fondeo` (no existe `motivo` en el modelo; DDL desde `docs/entidades`, fuera del carril) → `DECISION_REQUIRED` de la orquestadora/Pablo (regla 97.1); luego el caso de uso lo guarda y una prueba lo verifica. Dónde quedó: rama `claude/cierre-ola2-l2`, compila, suites verdes · Reverificado 2026-12-07: sigue A MEDIAS por la misma causa — `instrumento_fondeo` no tiene columna `motivo` en `sql/10_tablas` ni en `docs/Restricciones.md` en `dev`; es `DECISION_REQUIRED` de Pablo (regla 97.1), no se toca |
| H2.S1.M13 | CI (guarda nueva de dev) | `verificar_seguridad.py` «SQL concatenado (prohibición 2)» en 8 líneas de L2 (rojo de CI en `9d98ebe0`): text blocks | 0 patrones prohibidos | `python3 scripts/verificar_seguridad.py` EXIT 0 + `integrationTest *CU148* *CU149*` verde | HECHO — 0 patrones, integ 43/43, [evidencia](evidencia/R0-M13-sql-concatenado.txt) |
| H2.S1.M12 | Cierre | DoD completo + CI del head + comentario `## LISTO PARA R1` | CI toda verde, sin conflicto | `gh pr checks 636` verde | HECHO — CI del head 017ac7f2b del PR de cierre #703: 13 success, 6 skipped, 0 failure; revisión R2 PASS sobre ese head; mergeado en dev (09d5b7c7a). Evidencia: `evidencia/H2S1M12-ci-head-703.txt`. H2.S1.M11 sigue A MEDIAS por su cuenta (`motivo`, DECISION_REQUIRED). |

### H2.S2 — Mayor del socio por evento (R1, decisión B de Pablo 2026-12-06)
**CA:** Dado un pago al socio, un retiro pagado y su reversa (CU-14), cuando la línea de billetera los publica por outbox en la
misma transacción del libro, entonces el consumidor contable los asienta en `asiento_contable` + `movimiento_contable`
(Σdebe = Σhaber, una vez por `event_id` y una vez por transacción), la reversa deja un contra-asiento y nada del mayor se
actualiza ni se borra.
**DoD:** `integrationTest --tests '*CU148MayorDelSocio*'` en PG 16 real con los tres niveles del contrato (correcto, límite,
inválido) + los cinco puntos de la regla 91.6 pegados + suites completas de nucleo-financiero con conteos + `verificar_*` OK.
**Patrón seguido (regla 96.1):** `ConsumoDeAsientos` (marca `evento_consumido` + asiento en la misma transacción, reversa por
CU-24 `reversar`), `ConsumoDeAportes` (cuentas lógicas `SALDO_USUARIOS` → plan) y el outbox de `CU13PagarAlAliado` /
`ResolucionDeRetiro`. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S2.M1 | Traer el arreglo del script (decisión A) y `origin/dev` | merge sin conflictos, sin tocar `scripts/verificar_criterios.py` | `git merge origin/claude/fix-verificar-criterios-cu` + `git merge origin/dev` EXIT 0 | HECHO — `3dcc5c5b2`, `4b8e8a558`; `git diff origin/claude/fix-verificar-criterios-cu -- scripts/verificar_criterios.py` vacío |
| H2.S2.M2 | `transaccionId` aditivo en `pago_a_aliado_asentado` y `retiro_pagado`; `AsentarEnElMayorLoDelSocio` + `ConsumidorDeMayorDeSociosKafka` (apagado por omisión) | el evento sale de la bandeja con el id de la transacción; el consumidor asienta con CU-24 | `./gradlew :servicios:nucleo-financiero:check` EXIT 0 + esquemas de eventos regenerados | HECHO — `check` EXIT 0, [evidencia](evidencia/R1-gates.txt) |
| H2.S2.M3 | Pruebas de integración en tres niveles (regla 65: el dato de plan es un doble declarado) | correcto, límite (venta sin socio, importe impar), inválido (sin cuenta, sin lógica, inexistente, ajeno, reversa adelantada) | `integrationTest --tests '*CU148MayorDelSocio*'` verde | HECHO — 4 pruebas verdes dentro de 638 de integración, [evidencia](evidencia/R1-mayor-del-socio.txt) · contra cuentas del plan SINTÉTICAS |
| H2.S2.M4 | Evidencia 91.6: asientos, idempotencia, cuadre con consulta, reversa, redondeo | los cinco puntos pegados | `evidencia/R1-mayor-del-socio.txt` | HECHO — ver REPORTE, «Ronda R1» |
| H2.S2.M5 | Cuenta del plan de la obligación con aliados / `SOCIO_COMERCIAL` | **Decisión de Pablo (2026-12-06, registrada):** cuenta `2.3.02` «Cuentas por pagar — socios comerciales», PASIVO, ACREEDORA, hija de `2.3`, en la semilla `infra/seeders/minimos/01-plan-de-cuentas.json` (SQL regenerado); la billetera de sistema `OBLIGACION_ALIADOS` BOB (`…c7`, `22-cuentas-de-sistema.json`) la declara y CU-13 la hereda a cada `SOCIO_COMERCIAL` | segunda corrida de semillas sin inserciones + `integrationTest` de herencia + evidencia 91.6 con la cuenta real (`evidencia/R2-*.txt`) | HECHO — ver REPORTE, «Ronda R2» |
| H2.S2.M6 | Encender el consumo en dev/test y reemplazar `T148-OBL` por `2.3.02` | `consumo-de-socios.habilitado=true` en `application-local/test.yml`; prod/staging apagado (declarado); las pruebas de «sin cuenta del plan» siguen | `integrationTest` de nucleo-financiero en verde | HECHO — ver REPORTE, «Ronda R2» |
| H2.S2.M7 | CI de #636 en rojo: `generar_compose.py` no cubría `CONSUMO_DE_SOCIOS_HABILITADO`, `NUCLEO_FINANCIERO_SERVICIO_TELEFONO` ni `_TOTP_SEMILLA` (paso 6h) + merge de `origin/dev` (a11y de chat-socios, #680) | las tres variables (y `_CLAVE`) declaradas por el patrón del script: interruptor `${X:-false}` en el desplegado, credencial `${X:-}` sin valor literal (90.3.4); generados sin diff tras regenerar | `python3 scripts/generar_compose.py` + `--coolify` EXIT 0, `test_generar_compose.py` OK, `git diff --exit-code -- docker-compose.coolify.yml despliegue/coolify/` EXIT 0, `check` + `integrationTest` de nucleo-financiero verdes | HECHO — [evidencia](evidencia/R3-ci-compose.txt) |

Fuera de L2 (se registra, no se toca): B1 (`AP-CU148-03/04` en el contrato, archivo congelado de la orquestadora), el
glob de `verificar_criterios.py` (resuelto por la decisión A: PR #679), el compose (B-L2-3, despachadora).

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| L1 no implementó `consultarRepresentacion` ni el perfil/expediente | sin publicidad real no hay billetera | doble en tres niveles; en TEST falla cerrado (503) hasta que L1 esté |
| Sin cuenta de servicio en el compose | 503 en TEST | brecha B-L2-3 registrada para la despachadora |
| H8-01: nadie instruye una orden AUTORIZADA en producción | el retiro del socio queda AUTORIZADA | se prueba hasta AUTORIZADA y la confirmación con el doble del proveedor de CU-11; declarado en el REPORTE |
