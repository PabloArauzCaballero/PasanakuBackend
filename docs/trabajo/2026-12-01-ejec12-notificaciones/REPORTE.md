# Reporte — EJEC-12 · Notificaciones del ciclo central + traza y cola muerta de Kafka

> **AVANCE: __AVANCE__**

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec12-notificaciones` (base `dev` + merge de
  `claude/mvp-ejec9-grant-delete`, como pidió la orquestadora). Sin PR, sin merge.
- Peldaño de evidencia por área (regla 30):
  - B-28 traza en consumidores Kafka (plataforma): **TESTED** con broker real; **VERIFIED** dentro del proceso de
    notificaciones (log `traza=<trace_id>` y `metadatos.trace_id` del evento emitido). __PELDANO_STACK_TRAZA__
  - B-13 cola muerta: **TESTED** con broker real (mensaje en `<tópico>.DLT`, tope de reintentos contado).
  - B-41 `%n` literal: **TESTED** (rojo → verde con el patrón real del archivo).
  - B-42 avisos del ciclo: **VERIFIED** dentro del servicio (proceso real + Kafka real + Postgres real + rol
    `svc_notificaciones`, duplicado probado). __PELDANO_STACK_B42__
- **Alcance real de B-42:** solo `APORTE_ACREDITADO` produce avisos. Grupo iniciado/sorteo, cuota por vencer/vencida y
  entrega acreditada **no** se pueden avisar sin cambios en los productores (sus eventos no traen al usuario
  destinatario): quedan `BLOQUEADO (DECISION_REQUIRED)`, ver Pendiente y D-5.

## Completado

| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| H2.M1 | Causa de B-28 demostrada: Spring Boot 3.5 pide `ObjectProvider<RecordInterceptor<Object,Object>>` y el bean era `<String,String>`; dentro del listener el MDC llegaba `null\|null` | `./gradlew :plataforma:comun-mensajeria:test --tests "*TrazaKafkaTest*"` (antes del fix) + `javap -v` de `KafkaAnnotationDrivenConfiguration` | FAIL esperado → `evidencia/H2-b28-traza-kafka.txt` |
| H2.M2 | El `trace_id`/`correlation_id` del evento llega al MDC del hilo de todo `@KafkaListener` | `./gradlew :plataforma:comun-mensajeria:test --tests "*TrazaKafka*"` | PASS (3/3) → `evidencia/H2-b28-traza-kafka.txt` |
| H3.M1 | Un mensaje que falla siempre termina en `<tópico>.DLT` con su `trace_id` y la cabecera `kafka_dlt-original-topic`, tras exactamente 1 + `maximo` intentos | `./gradlew :plataforma:comun-mensajeria:test --tests "*ColaMuertaKafkaTest*"` | PASS; rojo con el manejador viejo (DLT vacía) → `evidencia/H3-b13-cola-muerta.txt` |
| H3.M2 | Lo ilegible (`IllegalArgumentException`) va a la DLT sin reintentos | mismo | PASS (1 intento) |
| H4.M1 | Las líneas de log terminan en salto de línea real; causa demostrada (logback imprime literal el primer `%palabra` pegado al `)` de un conversor compuesto) | `./gradlew :plataforma:comun-web:test --tests "*PatronDeLogTest*"` | rojo (`...APLICADO%n`) → verde → `evidencia/H4-b41-patron-log.txt` |
| H1.S1.M1 | CU-80 encuentra la plantilla real `es-BO` pidiendo `es` (antes no encontraba NINGUNA plantilla real) | `./gradlew :servicios:notificaciones:integrationTest --tests "*CU80AvisosDelCicloTest*"` | rojo sin el fix (`No hay plantilla aprobada ... APORTE_ACREDITADO_IN_APP`) → verde → `evidencia/H1-S1-S2-cu80-avisos-del-ciclo.txt` |
| H1.S1.M2 | CU-80 deja `envio_notificacion` (clave `(evento, pago, canal)`, proveedor, costo con moneda) + `cola_envio` (partición por categoría); bandeja solo en `IN_APP` | `--tests "*CU80*"` (CU80Test, CU80PuertasTest) | PASS (CU80Test 10/10, CU80PuertasTest 6/6) |
| H1.S1.M3 | `preparar` / `confirmar` / `cancelar`: preparar no envía; confirmar dos veces deja 1 envío; cancelar deja 0 | `CU80AvisosDelCicloTest` | PASS 4/4 con `SET LOCAL ROLE svc_notificaciones` |
| H1.S2.M1 | `AvisosDelCiclo` idempotente por `event_id` (`evento_consumido`); aplicado antes que cobrado ⇒ excepción reintentable sin marcar consumido | `CU80AvisosDelCicloTest` | PASS |
| H1.S2.M2 | Proceso REAL de notificaciones + Kafka real + Postgres real + rol `svc_notificaciones`: cobrado → aplicado (×2 mismo id) → re-emitido ⇒ UN envío en `cola_envio`; log con `traza=<trace_id>`; el evento emitido lleva `metadatos.trace_id` | `./gradlew :servicios:notificaciones:integrationTest --tests "*CU80AvisosDelCicloKafkaTest*"` | PASS → `evidencia/H1-S2-M2-kafka-real-proceso.txt` |
| H1.S2.M3 | Tres pactos de consumo (`aportes-notificaciones-aporte-cobrado.json`, `nucleo-financiero-notificaciones-aporte-aplicado.json`, `…-aporte-no-aplicado.json`) leídos por el test del borde; inválidos rechazados | `./gradlew :servicios:notificaciones:test --tests "*ConsumidorDeAvisosDelCicloKafkaTest*"` | PASS 13/13 → `evidencia/H1-S2-M3-pactos.txt` |
| H1.S2.M4 | Eventos sin destinatario registrados con los campos faltantes (no se escribió consumidor especulativo) | revisión de este REPORTE (Pendiente / D-5) | registrado |
| H5.M2 | Regresión `--rerun-tasks` de los tres módulos tocados (todos los corredores + piso de cobertura) y de los 7 servicios con `@KafkaListener` | ver `evidencia/H5-M2-regresion.txt` | PASS (0 fallos) |
__FILAS_EXTRA__

## A medias

__A_MEDIAS__

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| B-42 · `GRUPO_COMPLETO` (grupo iniciado) | BLOQUEADO (DECISION_REQUIRED, D-5) | `grupos.grupo_iniciado` trae `cupos[].participanteId` (= `grupos.participante.id`), no el usuario. Decisión de los dueños de grupos/notificaciones: agregar `cupos[].usuarioId` al evento (cambio en grupos) o consulta HTTP con credencial de servicio. La plantilla además pide `fecha_sorteo`, que el evento no trae. |
| B-42 · `SORTEO_REALIZADO` | BLOQUEADO (DECISION_REQUIRED, D-5) | `grupos.sorteo_revelado` trae `grupoId` y `semilla`; faltan usuario, turno, total y fecha de turno. |
| B-42 · cuota generada / `APORTE_POR_VENCER` / `APORTE_VENCIDO` | BLOQUEADO (DECISION_REQUIRED, D-5) | No existe evento notificable «cuota generada» en el catálogo (no se inventa). `aportes.obligaciones_generadas` no trae obligaciones ni usuarios. Los recordatorios son CU-81 (`notificaciones.recordatorio_debido` sí trae `usuarioId`), pero CU-81 no tiene llamador: necesita que aportes le entregue las obligaciones del periodo (monto, vencimiento, usuario). |
| B-42 · `ENTREGA_ACREDITADA` | BLOQUEADO (DECISION_REQUIRED, D-5) | `entregas.entrega_autorizada` y `entregas.desembolso_acreditado` traen `entregaId`/importe, no el beneficiario. La plantilla pide además `turno` y `saldo` (el saldo no se puede poner en un aviso sin leer el mayor). |
| D-1 | DECISION_REQUIRED | `grupo` y `periodo` de `APORTE_ACREDITADO_*` salen hoy como «(sin dato)». Se destraba con `grupoNombre`/`periodoNumero` en `aportes.aporte_cobrado` (dueño: aportes) — un cambio en `VariablesDelAviso`. |
| Plataforma | TODO (fuera de alcance) | `buildSrc/.../aportaya.servicio.gradle.kts` fija `commons-compress:1.26.0`, cuyo `TarArchiveOutputStream` necesita `commons-codec`; ningún servicio (salvo identidad) puede arrancar un `KafkaContainer` en sus pruebas. Subir la restricción a ≥ 1.26.1 o agregar `commons-codec`. Aquí se resolvió solo para notificaciones (test). |

## Evidencia

Índice de `evidencia/`:
- `H2-b28-traza-kafka.txt` — rojo (`null|null`), firma real de Boot por `javap`, verde.
- `H3-b13-cola-muerta.txt` — rojo con el manejador viejo (DLT vacía), `TEST_BUG` del arnés, verde.
- `H4-b41-patron-log.txt` — rojo, experimento de causa con variantes del patrón, verde.
- `H1-S1-S2-cu80-avisos-del-ciclo.txt` — rojo sin el fix de idioma, verde de los 21 de CU-80.
- `H1-S2-M2-kafka-real-proceso.txt` — proceso real con Kafka real; líneas del consumidor con la traza.
- `H1-S2-M3-pactos.txt` — pactos y casos inválidos.
- `H5-M2-regresion.txt` — regresión con conteos por módulo y corredor, y la clase de cada rojo de la 1.ª corrida.
__EVIDENCIA_EXTRA__

Fragmento (proceso real, Kafka real; identificadores sintéticos de la prueba):

```text
[kafka-1] INFO  b.a.n.c.ConsumidorDeAvisosDelCicloKafka [app=notificaciones traza=4260f4b8-… cu= usr=] - aporte cobrado 14dfee5c-… (pago 8132ef33-…) -> PREPARADO
[kafka-3] INFO  … [app=notificaciones traza=4260f4b8-…] - aporte aplicado 230ac4c9-… (pago 8132ef33-…) -> CONFIRMADO
[kafka-3] INFO  … [app=notificaciones traza=4260f4b8-…] - aporte aplicado 230ac4c9-… (pago 8132ef33-…) -> YA_PROCESADO
[kafka-3] INFO  … [app=notificaciones traza=4260f4b8-…] - aporte aplicado 0498b595-… (pago 8132ef33-…) -> CONFIRMADO   (re-emitido: sin envío nuevo)
```

## Saltos (regla 98.8.1)

1. aportes `CU21CobrarAporte` → outbox → `aportaya.aportes.aporte_cobrado` (ya existía; lo consumen nucleo-financiero y,
   ahora, notificaciones).
2. notificaciones `ConsumidorDeAvisosDelCicloKafka.alCobrarAporte` → `AvisosDelCiclo` → CU-80 `preparar`: 3
   `notificacion` `CREADA` (IN_APP, PUSH, CORREO) + `evento_consumido`, una transacción.
3. nucleo-financiero `ConsumoDeAportes` → `aportaya.nucleo_financiero.aporte_aplicado` (o `aporte_no_aplicado`).
4. notificaciones `alAplicarAporte` → CU-80 `confirmar`: puertas por canal; IN_APP → bandeja + `envio_notificacion` +
   `cola_envio` + `notificaciones.notificacion_encolada` en el outbox; PUSH/CORREO sin canal verificado →
   `SUPRIMIDA` + `notificaciones.notificacion_suprimida`. (`aporte_no_aplicado` → `CANCELADA`).
5. notificaciones `DespachoDeLaCola` (CU-83, encendido por despliegue) toma de `cola_envio`.

## No cubierto

- **Prueba de caída del dependido (98.8.4)** con el contenedor de aportes/nucleo apagado: no se ejercitó. Lo que sí:
  el aplicado sin cobro previo falla, no marca consumido y se reintenta (prueba con Postgres real); el agotamiento de
  reintentos termina en DLT (prueba de plataforma con broker real). No se probó el ciclo completo «aplicado llega,
  aportes caído 70 s, DLT, reproceso manual».
- **Reproceso desde la DLT**: no hay herramienta ni runbook; el mensaje queda visible en `<tópico>.DLT`, pero
  reprocesarlo es manual. No hay alerta sobre la DLT (B-13 pedía DLT + test; la alerta es de operaciones).
- **PUSH y CORREO reales**: nadie inserta `canal_vinculado` en `src/main` y los proveedores PUSH/CORREO están
  inactivos en la semilla; los avisos por esos canales salen `SUPRIMIDA` con motivo. Solo se probó con dobles en
  `CU80PuertasTest` (canal y proveedor de prueba).
- **Concurrencia real** de dos réplicas confirmando el mismo pago en paralelo: cubierto por `FOR UPDATE` +
  `pasar(... WHERE estado = 'CREADA')`, pero sin prueba con dos hilos.
- **Ventana de envío** para avisos no obligatorios preparados y confirmados de noche: el camino `PROGRAMADA` en
  `confirmar` no tiene prueba propia (APORTE_ACREDITADO es obligatorio y nunca espera).
__NO_CUBIERTO_EXTRA__

## Desvíos del plan

- `AvisosDelCicloTest`/`AvisosDelCicloKafkaTest` se llamaron `CU80AvisosDelCicloTest`/`CU80AvisosDelCicloKafkaTest`:
  el build solo da contenedor y 120 s a las clases `CU*Test` (corredor `integrationTest`); con el nombre original
  caían en el corredor de 5 s.
- CU-80 se partió en `CU80DespacharNotificacion` (organismo) + `DespachoDeAviso` (puertas y materialización) por la
  regla de las 300 líneas (`BarridoTest`), y se sumó `EncoladoDeEnvio`.
- `spotlessApply` reformateó (solo orden de imports y cortes de línea, sin cambio de código) archivos de CU-83 que
  llegaron con el merge de EJEC-9 (`CU83DespacharLote`, `EnvioRepositorio`, `DespachoDeLaCola` y tres pruebas de CU-83):
  sin eso `spotlessCheck` del módulo falla en la CI.
- `servicios/notificaciones/build.gradle.kts` + `gradle.lockfile`: `testRuntimeOnly("commons-codec:commons-codec")`
  (1.18.0 del BOM, solo `testRuntimeClasspath`) para poder arrancar `KafkaContainer` (ver Pendiente «Plataforma»).
- Se agregaron pruebas no previstas para recuperar el piso de cobertura de ramas (0,80 → ≥ 0,82, sin tocar el piso):
  `CU80PuertasTest` (6) y `ParticionYVariablesTest` (7).
__DESVIOS_EXTRA__

## Riesgos residuales y deuda

- **Cambio de comportamiento en los 14 servicios (B-13):** un consumidor que antes descartaba tras ~10 s ahora reintenta
  hasta ~61 s y publica en `<tópico>.DLT`. Los tópicos DLT se crean solos si el broker lo permite
  (`auto.create.topics.enable`); si en TEST/producción está apagado, publicar en la DLT falla y el contenedor vuelve a
  intentar el registro (no lo pierde, pero bloquea la partición). Verificar la configuración del broker de TEST.
- Las cabeceras `kafka_dlt-exception-message/stacktrace` llevan el mensaje de la excepción: los consumidores de la casa
  no ponen datos de personas en sus mensajes (regla 90.2), pero un consumidor futuro podría.
- **B-28 cambia la traza de todos los consumidores**: ahora el MDC tiene `trazaId` del evento, y `Outbox.emitir`
  guarda ese `trace_id` en los eventos que emiten los consumidores (antes, el `correlation_id`). Es lo buscado; afecta
  a cualquier tablero que agrupara por el valor viejo.
- Un aviso preparado cuyo `aporte_aplicado` nunca llega queda en `CREADA` para siempre (no sale; no molesta), sin
  barrido que lo cierre.
- D-4: el costo del envío se registra en `BOB` porque `proveedor_mensajeria` no modela moneda.

## Decisiones y ambigüedades

| # | Decisión tomada (supuesto) | Confirmar con |
|---|---|---|
| D-1 | Variables que el evento no trae (`grupo`, `periodo`) → «(sin dato)», en un solo lugar (`VariablesDelAviso`); `comprobante` = `pagoId`; `monto` = importe + moneda | Pablo / dueño de aportes |
| D-2 | Partición de `cola_envio` por categoría: SEGURIDAD/REGULATORIA → OBLIGATORIO; TRANSACCIONAL/COBRANZA → TRANSACCIONAL; resto → COMERCIAL | dueño de CU-83 |
| D-3 | `IN_APP` se encola con el proveedor `BANDEJA_INTERNA` y no exige `canal_vinculado` (la bandeja es la cuenta); la baja se mira sobre todos los canales del usuario, como el trigger | dueño de CU-80 |
| D-4 | `envio_notificacion.moneda = 'BOB'` para el costo del proveedor (el modelo no tiene la moneda del costo) | dueño del modelo 05 |
| D-5 | No se avisan eventos cuyo productor no publica al usuario destinatario; no se lee ninguna base ajena ni se consulta otro servicio | Pablo / dueños de grupos, entregas, aportes |
| D-6 | El aviso «acreditado» se dispara con `nucleo_financiero.aporte_aplicado` (el mayor ya movió el dinero) y no con `aportes.aporte_cobrado` (regla 91.3) | dueño de CU-80 |
| D-7 | `aportaya.envios.max-intentos: 5` (intentos de CU-83 por envío) — política operativa, no regulatoria | dueño de CU-83 |
| D-8 | Backoff de Kafka: 6 reintentos, 1 s inicial, ×2, techo 30 s (≈ 61 s) — configurable por `aportaya.kafka.reintentos.*` | operaciones |

## Gate de seguridad y datos (regla 90.6)

- **Amenaza:** un aviso «acreditado» de un pago que el mayor rechazó (promesa sin cobro); duplicados por reentrega;
  datos personales en logs/payload; avisos a un canal no verificado.
- **Controles:** confirmación con `aporte_aplicado` (`AvisosDelCiclo.java`); `evento_consumido` + `uq_notificacion_clave_deduplicacion` + `uq_envio_idempotencia`; logs con identificadores solamente (`ConsumidorDeAvisosDelCicloKafka.java`); puerta de canal verificado salvo IN_APP (`DespachoDeAviso.java`); rol real `svc_notificaciones` en las pruebas.
- **Pruebas:** `CU80AvisosDelCicloTest#unAporteNoAplicadoNoAvisaAcreditado`, `#elMismoEventoDosVecesDejaUnSoloAviso`, `CU80AvisosDelCicloKafkaTest`, `CU80PuertasTest#sinProveedorNoSale`.
- **Riesgo residual:** el cuerpo del aviso lleva el importe (lo pide la plantilla aprobada); el destinatario del envío
  PUSH/CORREO es el identificador del canal (diseño del modelo).
