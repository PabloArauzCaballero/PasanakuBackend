# Reporte — dec5: filas abiertas de tanda2

> **AVANCE: 2 / 6 — 33,3 %.** Cerré 2 de las 6 microtareas de este plan (alias homónimo y sello automático del periodo recaudado); las otras 4 siguen abiertas (1 BLOQUEADA por decisión de negocio, 3 TODO por tamaño o entorno). Peldaño `TESTED`, no `VERIFIED`.

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec5-tanda2-20261210` (desde `origin/pablo/tren-20261209`; `origin/claude/dec4-recarga-tanda2-20261209` y `origin/dev` mergeados sin conflictos)
- Peldaño de evidencia alcanzado: **`TESTED`** (tests dirigidos contra PostgreSQL 16 real y servidores HTTP reales; ningún proceso de servicio real ni Kafka real). Sin cambio visual.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 (= l3l5 H1.S1.M5) | Un alias homónimo no resuelve cuenta: `ResolverDestino` no adivina y la transferencia responde 422 AP-CU12-02 (D1: `grupos` solo resuelve con UN usuario) | `:servicios:nucleo-financiero:test --tests '*ResolverDestinoTest'` y `:servicios:grupos:integrationTest --tests '*AliasDeTransferenciaRepositorioTest'` | 3/0 y 11/0 · `evidencia/H1S1M1-alias-homonimo.txt` |
| H1.S1.M2 (= l3l5 H1.S2.M13, parte periodo) | Al recaudarse un periodo (`aportes.periodo_recaudado`) transparencia sella sola con los hechos del mayor, una vez por periodo | `:servicios:transparencia:integrationTest --tests '*SelloAlRecaudarseElPeriodoResilienciaTest'` · `test --tests '*PactoPeriodoRecaudadoTest'` | 3/0 y 2/0; transparencia test 34/0, webTest 70/0, integrationTest 187/0, testBarrido ok · `evidencia/H1S1M2-sello-por-periodo.txt` |

Sobre M1: el CA «homónimos → 422» ya lo cumplía el código (`grupos` devuelve vacío con dos dueños; `MovimientosDeLaBilletera.transferir` lanza `ErrorDeNegocio` 12.2 → 422). Lo que faltaba era la prueba de los tres niveles de `ResolverDestino`; el rediseño «destino por identificador único» (cambiar el contrato de transferencia) no se hizo.

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M3 (= l1 H1.S1.M16) | TODO | Decidir a qué apunta la FK `pago_webhook.webhook_id` (sql/20_claves/03_aportes_pagos_qr.sql:130) cuando `webhook_pasarela` pase a PK `(id, recibido_en)`; luego `PARTICIONADAS`, `webhook_clave`, repos y trabajo de purga con ShedLock. Sin pasarela (P-15) no hay plazo. |
| H1.S1.M4 (= l1 H2.S1.M3, l2 H1.S2.M7, dec3 H1.S1.M4, l3l5 H1.S2.M12) | BLOQUEADO · DECISION_REQUIRED | Contabilidad/Pablo: cuatro cifras y prelación de la disolución; quién actúa por un anunciante; códigos que reemplazan a las cuentas 9.x. SIMULACION-65 ya corrida (DisolucionConCifrasDeDuenosResilienciaTest 3/0). |
| H1.S1.M5 | TODO | D25 (organizador profesional) ya decidida; falta ejecutarla: cruza grupos, organizador, identidad, backoffice y apps/movil (l3l5 H2.S1.M1/M2, l4l6 H2.S1.M1/M2/M3/M13). |
| H1.S1.M6 | TODO | Resto: l3l5 H1.S1.M7/M8, H1.S2.M1/M7/M9/M11, H3.S1.M4; l4l6 H1.S3.M2/M8/M9, H1.S4.M4; l2 H1.S2.M8. Cada una exige contrato versionado o un lote por servicio; las de Flutter no tienen runner aquí. |
| l3l5 H1.S2.M14 (nueva) | TODO | Motivos ENTREGA y DISOLUCION del sello: `entregas.desembolso_acreditado` no lleva `grupoId` (ampliar el pacto) y no existe evento de disolución. |

## Evidencia
```text
$ ./gradlew :servicios:transparencia:integrationTest --tests '*SelloAlRecaudarseElPeriodoResilienciaTest' -> BUILD SUCCESSFUL (3/0), repetido tras merge de origin/dev
$ ./gradlew :servicios:transparencia:test :servicios:transparencia:webTest :servicios:transparencia:integrationTest :servicios:transparencia:testBarrido :servicios:transparencia:spotlessCheck -> test 34/0 · webTest 70/0 · integrationTest 187/0
$ ./gradlew :servicios:nucleo-financiero:testBarrido :servicios:nucleo-financiero:spotlessCheck -> BUILD SUCCESSFUL
$ python3 scripts/verificar_criterios.py -> Sin divergencias entre la boveda y el codigo.
$ python3 scripts/verificar_matriz_negativa.py -> exit 0 (informe: TOTAL con=191 huecos=104)
$ catalogo_de_datos.py --escribir · generar_catalogo_operaciones/postman -> sin diff; generar_compose (+--coolify) -> tras agregar SELLO_POR_PERIODO_CONSUMO_HABILITADO, test_generar_compose 9/0 (la primera version fallaba: lo habia silenciado)
```
Base de pruebas: PostgreSQL 16 en Docker (imagen de mirror.gcr.io), esquema aplicado con `sql/aplicar.sql` (exit 0). Verificación de deriva (97.2): no aplica, no cambió el esquema ni las entidades.

**Evidencia 98.8 (M2, cruce de servicios):** 1) saltos: aportes → (Kafka, outbox existente) → transparencia → nucleo-financiero y aportes (lecturas del sello, ya existentes). 2) contrato: consumidor `PactoPeriodoRecaudadoTest` 2/0 contra el MISMO archivo del pacto; el productor `PeriodoRecaudadoPactoContratoTest` de aportes **no lo recoge ninguna tarea Gradle** (ni test, ni webTest, ni integrationTest por patrón de nombre): no corrí ese lado. 3) duplicado: mismo periodo con otro `event_id` → DUPLICADO, un bloque. 4) dueño caído: servidor HTTP real apagado → 503 `ServicioNoDisponible`, sin bloque ni marca, y el reintento sella (no se apagó un contenedor). 5) traza con `correlationId`: no ejercitada. 6) inconsistente si falla en el medio: nada, marca y bloque van en la misma transacción.

**Regla 91.6:** no calcula, mueve ni deduce importes; el bloque sella hechos del mayor. Asientos/idempotencia de dinero/reversa/redondeo: no aplican. **Seguridad (90.6):** amenaza: que un mensaje forjado en el tópico haga sellar a destiempo; control: el consumidor lee solo ids y fecha, los hechos se piden al mayor con credencial de servicio y falla cerrado; riesgo residual: cualquiera con acceso al tópico puede adelantar el sello de un periodo (no alterar su contenido).

## No cubierto
- Kafka real (el consumidor se probó entregando el evento al caso de uso y leyendo el sobre por separado) y los tres procesos arriba a la vez; traza con `correlationId`.
- Lado productor del pacto de `periodo_recaudado` (ver arriba).
- `pubspec.lock` y flutter: no hay Flutter en el entorno; no se tocó apps/movil.
- Goldens, Docker de los demás servicios, regresión de los 14 servicios.

## Desvíos del plan
- La rama arrancó mal una vez: el primer `git checkout` falló por `gradlew.bat` (solo fin de línea), el merge de dec4 cayó sobre `main` en HEAD suelto; se descartó y se rehízo sobre `origin/pablo/tren-20261209` (forzando el cambio de rama; el contenido de `gradlew.bat` quedó en un stash local, solo EOL).

## Riesgos residuales y deuda
- La ventana del sello es `[fin del último bloque, ocurridoEn)`: un asiento posterior a `ocurridoEn` cae en el bloque siguiente (nunca se pierde, pero se atribuye al siguiente periodo).
- Un periodo recaudado sin hechos en el mayor, o con excepciones de conciliación abiertas, no se sella y el evento se reintenta según el contenedor de Kafka (puede quedar reintentando).
- Interruptor `aportaya.sello-por-periodo.consumo-habilitado` (por omisión encendido, variable `SELLO_POR_PERIODO_CONSUMO_HABILITADO`): no está en `generar_compose.py`.

## Decisiones y ambigüedades
- Idempotencia por `periodoId` y no por `event_id` (un reenvío o `GRACIA_VENCIDA` tras `COMPLETO` no abre otro bloque): decisión técnica mía, coherente con «una sola vez por periodo» del CA. Confirmar con Pablo.
- Sellar al recaudarse el periodo (y no al «cerrarlo»): en grupos no existe un caso de uso que cierre periodos; `aportes.periodo_recaudado` es el hecho que existe. Confirmar con Pablo.
