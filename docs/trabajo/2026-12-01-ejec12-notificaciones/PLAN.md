# Plan — EJEC-12 · Notificaciones del ciclo central + traza y cola muerta de Kafka

- Fecha: 2026-12-02 · Repo: PasanakuBackend · Rama: `claude/mvp-ejec12-notificaciones` (base `dev` + merge de
  `claude/mvp-ejec9-grant-delete`) · Orquestadora: `session_01979NUjuGtxGjtpR6w8PLXu`
- Brechas: **B-42** (S1, nada encola notificaciones) · **B-28/B5** (S2, `correlationId` no cruza Kafka) ·
  **B-13** (S2, `DefaultErrorHandler` descarta sin cola muerta) · **B-41** (S3, `%n` literal en logs).
- Resultado observable: un aporte que el mayor aplica (`nucleo_financiero.aporte_aplicado`) deja **exactamente un**
  aviso por canal en `notificaciones.notificacion` y su envío en `cola_envio` (bandeja `IN_APP`), aunque el evento
  llegue dos veces; el consumidor de Kafka registra la `traza` del evento; un mensaje que falla siempre termina en
  el tópico `<tópico>.DLT` en vez de perderse; las líneas de log no llevan `%n` literal.
- Kill-test: publicar dos veces el mismo `aporte_aplicado` (mismo `event_id`) y contar filas de `cola_envio` del
  pago: distinto de 1 ⇒ no está hecho. Para la traza: el log del listener dice `traza=sin-traza` ⇒ no está hecho.

## Hallazgos (descubrimiento, fase 1)

Hechos (con ruta):
1. `EnvioRepositorio.ponerEnCola` (`servicios/notificaciones/.../infraestructura/EnvioRepositorio.java:71`) y
   `EnvioRepositorio.encolar` no tienen llamador en `src/main`. CU-80 (`aplicacion/CU80DespacharNotificacion.java`)
   registra `notificacion` + `bandeja_entrada` + evento outbox, pero **no crea `envio_notificacion` ni `cola_envio`**
   (contradice el paso 5 de `docs/CasosDeUso/CU-80 Despachar una notificación.md`). CU-80 no tiene llamador en `src/main`.
2. CU-80 busca la versión de plantilla con idioma `"es"`; las semillas reales (`sql/60_semillas/15-eventos-y-plantillas.sql`)
   la guardan en `'es-BO'` ⇒ contra la base real **nunca** encuentra plantilla. Las pruebas no lo ven porque la fixtura
   siembra `'es'` (`FixturaDeNotificaciones.java:89`). `PRODUCT_BUG`.
3. CU-80 escribe en `bandeja_entrada` en cada llamada, sea cual sea el canal: un aviso por tres canales dejaría tres
   filas de bandeja. La skill `notificaciones-consentimiento` fija que la bandeja es el canal `IN_APP`.
4. Nadie inserta `canal_vinculado` en `src/main` ⇒ PUSH/CORREO quedan «no verificado» (comportamiento correcto de
   CU-80: no se envía a un canal no verificado). El único proveedor activo sembrado es `BANDEJA_INTERNA` (IN_APP,
   `sql/60_semillas/14-proveedores-externos.sql:15`).
5. Eventos del ciclo que se publican hoy y si traen a QUIÉN avisar (usuario):
   | Evento (tópico `aportaya.<tipo>`) | Destinatario en el payload | Evento notificable |
   |---|---|---|
   | `aportes.aporte_cobrado` | `usuarioId` ✔ | (preparación de `APORTE_ACREDITADO`) |
   | `nucleo_financiero.aporte_aplicado` | ✘ (solo `pagoId`) | `APORTE_ACREDITADO` |
   | `nucleo_financiero.aporte_no_aplicado` | ✘ (`pagoId`) | (cancela la preparación) |
   | `grupos.grupo_iniciado` | ✘ (`cupos[].participanteId` es `grupos.participante.id`, no un usuario) | `GRUPO_COMPLETO` |
   | `grupos.sorteo_revelado` | ✘ | `SORTEO_REALIZADO` |
   | `aportes.obligaciones_generadas` | ✘ (sin obligaciones ni usuarios) | — (no hay `CUOTA_GENERADA`) |
   | `notificaciones.recordatorio_debido` (CU-81) | `usuarioId` ✔, pero sin monto/grupo/fecha; CU-81 no tiene llamador | `APORTE_POR_VENCER`/`APORTE_VENCIDO` |
   | `entregas.entrega_autorizada` / `desembolso_acreditado` | ✘ (`entregaId`) | `ENTREGA_ACREDITADA` |
6. `aportes.aporte_cobrado` se emite cuando aportes marca la obligación `PAGADA`, ANTES de que nucleo-financiero mueva
   el dinero; si falta saldo, nucleo emite `aporte_no_aplicado` y aportes compensa
   (`servicios/aportes/.../ConsumidorDeAportesNoAplicadosKafka.java`). Avisar «acreditado» con `aporte_cobrado` sería
   prometer antes de cobrar (regla 91.3).
7. Las plantillas aprobadas del ciclo piden variables que ningún evento trae: `APORTE_ACREDITADO_*` pide
   `monto, grupo, periodo, comprobante`; el evento trae `monto, moneda, grupoId, pagoId` (sin nombre de grupo ni periodo).
8. B-28: `ConfiguracionMensajeria` declara `InterceptorDeTrazaKafka` (un `RecordInterceptor<String,String>`) pero la
   fábrica de listeners de Spring Boot lo pide como `RecordInterceptor<Object,Object>` (hipótesis a demostrar con test).
9. B-13: `ConfiguracionMensajeria.java:62-64` — `ExponentialBackOff(1000, 2.0)` con `maxElapsedTime=10000` y
   `DefaultErrorHandler` sin recuperador ⇒ tras ~10 s el mensaje se **descarta** (solo log).
10. B-41: `plataforma/comun-web/src/main/resources/logback-spring.xml:11` — patrón `... - %maskPii(%msg)%n`.
    Hallazgo de REV-8 (R8-09): 89 líneas con `%n` literal en un arranque.

Desconocidos: el mecanismo exacto del `%n` literal (se reproduce con test antes de corregir).

## Alcance
- IN: `servicios/notificaciones/**` (CU-80, consumidores nuevos, repos, config, tests); configuración de mensajería y
  traza en `plataforma/comun-mensajeria/**` y el patrón de `plataforma/comun-web/src/main/resources/logback-spring.xml`;
  pactos de consumo de notificaciones en `contratos/pactos/`; este directorio de trabajo.
- OUT: lógica de otros servicios (grupos, aportes, entregas, nucleo-financiero) aunque falten campos en sus eventos;
  `apps/**`; el modelo/DDL (`sql/`, `docs/Modelos/`) — no se crean tablas; las semillas de plantillas no se
  modifican (no se inventan textos).
- Ambigüedades registradas (supuesto tomado · a quién confirmar):
  - **D-1 (DECISION_REQUIRED, Pablo / dueños de grupos-aportes)**: variables de plantilla que el productor no manda
    (`grupo` = nombre del grupo, `periodo`). Supuesto: se renderizan con el valor fijo `(sin dato)`, en UN solo lugar
    (`VariablesDelAviso`), y `comprobante` = `pagoId`. No se inventa texto ni dato. Destraba: que aportes agregue
    `grupoNombre`/`periodoNumero` al evento (o decisión de consulta HTTP).
  - **D-2**: partición de `cola_envio` por categoría del evento: `SEGURIDAD`/`REGULATORIA` → `OBLIGATORIO`;
    `TRANSACCIONAL`/`COBRANZA` → `TRANSACCIONAL`; resto → `COMERCIAL`. Confirmar con dueño de CU-83.
  - **D-3**: `IN_APP` se encola en `cola_envio` con el proveedor `BANDEJA_INTERNA` (sembrado y activo), además de la
    fila de bandeja; no exige `canal_vinculado` (la bandeja es la cuenta misma). PUSH/CORREO sí lo exigen.
  - **D-4**: `costo` del envío = `costo_por_mensaje` del proveedor y `moneda` = `BOB`: `proveedor_mensajeria` no
    modela moneda (brecha del modelo, a registrar). Confirmar con dueño del modelo 05.
  - **D-5 (DECISION_REQUIRED, dueños de grupos/entregas)**: `GRUPO_COMPLETO`, `SORTEO_REALIZADO`,
    `ENTREGA_ACREDITADA`, `APORTE_POR_VENCER/VENCIDO` no se pueden avisar: los eventos no traen el usuario
    destinatario y notificaciones no puede leer bases ajenas (98.1). Decisión: campo `usuarioId` en el evento del
    productor o consulta HTTP con credencial de servicio.

## H1 — Los eventos del ciclo producen notificaciones reales (B-42)
**CA:** Dado un aporte cobrado (`aportes.aporte_cobrado`) y luego aplicado al mayor (`nucleo_financiero.aporte_aplicado`),
cuando notificaciones consume ambos (en cualquier orden y aunque lleguen dos veces), entonces existe exactamente una
`notificacion` `APORTE_ACREDITADO` por canal encendido, una sola fila de bandeja, y exactamente un envío `IN_APP` en
`cola_envio`; si en cambio llega `aporte_no_aplicado`, no sale ningún aviso «acreditado».
**DoD:** tests con Postgres real (Testcontainers) y rol `svc_notificaciones` en verde; prueba de duplicado; recorrido
en stack local o `BLOQUEADO` con evidencia; regresión `:servicios:notificaciones:test --rerun-tasks`.
**Estado:** A MEDIAS — `APORTE_ACREDITADO` HECHO de punta a punta; los demás avisos del ciclo, BLOQUEADO (DECISION_REQUIRED) en H1.S4.

### H1.S1 — CU-80 completa el despacho (envío + cola) · **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Plantilla por idioma base: `es` encuentra `es-BO` (prefiere exacto) | con la semilla real `es-BO`, CU-80 encuentra `APORTE_ACREDITADO_IN_APP` | `CU80AvisosDelCicloTest#unAporteAplicado…` verde (rojo sin el fix) | HECHO (`evidencia/H1-S1-S2-cu80-avisos-del-ciclo.txt`) |
| H1.S1.M2 | CU-80 crea `envio_notificacion` + `cola_envio` (clave = `(evento, destinatario, canal)`, partición D-2, proveedor por canal) y bandeja solo en IN_APP | un despacho IN_APP deja 1 envío PENDIENTE en `cola_envio` y 1 bandeja; uno PUSH no verificado deja 0 | `CU80AvisosDelCicloTest` + `CU80Test` verdes | HECHO (`evidencia/H1-S1-S2-cu80-avisos-del-ciclo.txt`) |
| H1.S1.M3 | CU-80 `preparar` / `confirmar` / `cancelar` (notificación `CREADA` → `EN_COLA` o `CANCELADA`) | confirmar dos veces deja 1 envío; cancelar deja 0 envíos | `CU80AvisosDelCicloTest` verde | HECHO (`evidencia/H1-S1-S2-cu80-avisos-del-ciclo.txt`) |

### H1.S2 — Consumidor del ciclo · **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | `AvisosDelCiclo` (idempotente por `event_id` con `evento_consumido`) + `ConsumidorDeAvisosDelCicloKafka` (cobrado/aplicado/no_aplicado) | mismo evento dos veces ⇒ un efecto; aplicado antes que cobrado ⇒ excepción reintentable sin marcar consumido; mal formado ⇒ rechazo | `CU80AvisosDelCicloTest` (Postgres real, rol `svc_notificaciones`) verde | HECHO (`evidencia/H1-S1-S2-cu80-avisos-del-ciclo.txt`) |
| H1.S2.M2 | Recorrido Kafka real: producir los dos eventos a un Kafka de Testcontainers con la app de notificaciones levantada ⇒ 1 fila en `cola_envio`, consumidor con rol `svc_notificaciones` | 1 envío; duplicado no suma | `CU80AvisosDelCicloKafkaTest` verde | HECHO (`evidencia/H1-S2-M2-kafka-real-proceso.txt`) |
| H1.S2.M3 | Pacto de consumo `aportes-notificaciones-aporte-cobrado.json` y `nucleo-financiero-notificaciones-aporte-aplicado.json` leídos por el test del consumidor | el ejemplo del pacto se consume | `ConsumidorDeAvisosDelCicloKafkaTest` (13) verde | HECHO (`evidencia/H1-S2-M3-pactos.txt`) |
| H1.S2.M4 | Eventos sin destinatario (D-5) registrados, sin consumidor especulativo | registro en REPORTE con campos faltantes | revisión del REPORTE | HECHO (REPORTE · Pendiente) |

### H1.S4 — Los demás avisos del ciclo (agregada al cerrar el descubrimiento: no se omite lo pedido)
**CA:** cada hecho del ciclo pedido por la orquestadora produce su aviso con plantilla del catálogo.
**DoD:** igual que H1.S2. **Estado:** HECHO contra dobles (relevo g, ver H12; productores reales pendientes de sus endpoints). Antes: BLOQUEADO (DECISION_REQUIRED) — los eventos no traen al usuario destinatario y
notificaciones no puede leer bases ajenas (98.1); no hay contrato que simular hasta que se decida de dónde sale el
destinatario (campo en el evento del productor o consulta HTTP con credencial de servicio). Ver REPORTE · Pendiente.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S4.M1 | `GRUPO_COMPLETO` desde `grupos.grupo_iniciado`, titular y fecha de sorteo consultados a grupos (H12) | un aviso por titular de cupo; duplicado no suma; sin fecha de sorteo no sale; grupos caído ⇒ reintentable | `--tests '*CU80AvisosConsultadosTest'` (Postgres real, doble del puerto en 3 niveles) | HECHO contra DOBLE del dueño (`evidencia/H1-S4-avisos-consultados.txt`: CU80AvisosConsultadosTest 8/8: correcto, límite sin fecha/404, grupos caído reintentable, grupos que contradice al evento; productor real NO cubierto) |
| H1.S4.M2 | `SORTEO_REALIZADO` desde `grupos.sorteo_revelado`, turnos consultados a grupos (H12) | un aviso por titular con su turno, total y fecha | idem | HECHO contra DOBLE del dueño (`evidencia/H1-S4-avisos-consultados.txt`: CU80AvisosConsultadosTest: turno propio, total y fecha; titular sin turno rechazado; productor real NO cubierto) |
| H1.S4.M3 | `APORTE_POR_VENCER` / `APORTE_VENCIDO` por trabajo `RecordatoriosDeAportes` (no hay evento «cuota generada»): obligaciones abiertas consultadas a aportes + escalera de `programacion_recordatorio` (H12) | dos corridas el mismo día ⇒ un aviso por obligación y escalón; sin escalera ⇒ ninguno; aportes caído ⇒ nada | `--tests '*CU81RecordatoriosDeAportesTest'` | HECHO contra DOBLE del dueño (`evidencia/H1-S4-avisos-consultados.txt`: CU81RecordatoriosDeAportesTest 3/3: escalera -3/0/+2, dos corridas = un aviso, sin escalera nada, paginación 130/60, aportes caído corta, grupos caído difiere, sin titular; productor real NO cubierto) |
| H1.S4.M4 | `ENTREGA_ACREDITADA` desde `entregas.desembolso_acreditado`: beneficiario y neto consultados a entregas, saldo a nucleo-financiero (H12) | un aviso al beneficiario; neto ≠ monto del evento ⇒ rechazo | `--tests '*CU80AvisosConsultadosTest'` | HECHO contra DOBLE del dueño (`evidencia/H1-S4-avisos-consultados.txt`: CU80AvisosConsultadosTest: aviso único con neto y saldo; sin saldo/sin entrega no sale; neto≠monto u otra moneda rechazado; entregas caído reintentable; productor real NO cubierto) |

### H1.S3 — Recorrido en el stack local · **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Recorrido con `ciclo_central_stack.sh` / `ciclo_central_recorrido.py` (rama ejec5): un aporte acreditado ⇒ 1 fila en `cola_envio`, traza en aportes y en notificaciones | consulta SQL = 1; log con la misma traza en dos servicios | salida pegada en `evidencia/` | HECHO (`evidencia/H1-S3-stack-local.txt`) |

## H2 — La traza cruza Kafka (B-28 / B5)
**CA:** Dado un evento con cabecera `trace_id`, cuando un `@KafkaListener` de cualquier servicio lo procesa, entonces
su log lleva `traza=<trace_id>` (no `sin-traza`). **DoD:** test con Kafka real en `comun-mensajeria`. **Estado:** HECHO
### H2.S1 — Interceptor conectado a la fábrica de listeners · **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Demostrar la causa (test que falla antes del fix) | test rojo con MDC vacío dentro del listener | salida roja pegada | HECHO (`evidencia/H2-b28-traza-kafka.txt`) |
| H2.S1.M2 | Conectar el interceptor a la fábrica de listeners | mismo test verde | `:plataforma:comun-mensajeria:test` verde | HECHO (`evidencia/H2-b28-traza-kafka.txt`) |

## H3 — Cola muerta con backoff y tope (B-13)
**CA:** Dado un listener que falla siempre, cuando se agotan los reintentos (backoff exponencial con tope), entonces el
mensaje se publica en `<tópico>.DLT` con sus cabeceras (incluida `trace_id`) y no se pierde. **DoD:** test con Kafka
real. **Estado:** HECHO
### H3.S1 — Manejador de errores con DLT · **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | `DeadLetterPublishingRecoverer` + backoff configurable (`aportaya.kafka.reintentos.*`) | el mensaje fallido aparece en `.DLT` | `ColaMuertaKafkaTest` verde | HECHO (`evidencia/H3-b13-cola-muerta.txt`) |
| H3.S1.M2 | Excepción de lectura (`IllegalArgumentException`) no reintentable: va directo a la DLT | sin reintentos para el mal formado | mismo test | HECHO (`evidencia/H3-b13-cola-muerta.txt`) |

## H4 — Logs sin `%n` literal (B-41)
### H4.S1 — Patrón de consola · **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Reproducir el `%n` literal con logback real y corregir el patrón | la línea formateada termina en salto de línea, sin `%n` | `PatronDeLogTest` verde (rojo antes) | HECHO (`evidencia/H4-b41-patron-log.txt`) |

## H5 — Cierre
### H5.S1 — Gates, regresión y entrega · **Estado:** HECHO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | `ci_pasos.sh` de ejec7 | «FALLOS: ninguno» | salida pegada | HECHO (`evidencia/H5-M1-ci-pasos.txt`) |
| H5.S1.M2 | Regresión con `--rerun-tasks` de los módulos tocados | verde | salida pegada | HECHO (`evidencia/H5-M2-regresion.txt`) |
| H5.S1.M3 | REPORTE.md, push, aviso a la orquestadora | push hecho | `git log origin/...` | HECHO (push + send_message) |

## H6 — Pedidos agregados por la orquestadora (2026-12-02, durante el trabajo)
Origen: dos mensajes de la orquestadora (REV-5 R5-12/R5-16 y REV-8 sobre B-13). R5-16 es B-41 (ya H4, HECHO).

### H6.S1 — R5-12: un `X-Request-Id` que no es UUID no provoca 500 · **Estado:** HECHO
**CA:** Dado un `X-Request-Id` de cliente que no es UUID (ni los 32 hex de NGINX), cuando llega a cualquier servicio,
entonces se genera una traza nueva (UUID), no se propaga la del cliente, y la respuesta es la de negocio (nunca 500).
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H6.S1.M1 | `Traza.normalizar` acepta solo UUID canónico o 32 hex; lo demás → UUID nuevo | ruta de ensayo que hace `UUID.fromString(traza)`: 500 antes, 200 después, traza nueva | `TrazaWebTest` (rojo antes / verde) | HECHO (`evidencia/H6-S1-r512-traza-no-uuid.txt`) |

### H6.S2 — B-13 ampliado: la cola muerta es reprocesable y se ve · **Estado:** A MEDIAS (métrica, reproceso y escenario real HECHO; la alerta, BLOQUEADO por decisión de operaciones)
**CA:** Dado un consumidor que falla por permiso de base y después se recupera, cuando se agotan los reintentos el
evento queda en `<tópico>.DLT` (no se pierde), se cuenta en una métrica, y al reprocesar la DLT el efecto ocurre una
sola vez.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H6.S2.M1 | Métrica `aportaya_kafka_cola_muerta_total{topico}` + log WARN sin contenido al mandar a la DLT | el contador sube 1 por mensaje muerto | `ColaMuertaKafkaTest` verde | HECHO (`evidencia/H6-S2-cola-muerta-reprocesable.txt`) |
| H6.S2.M2 | `ReprocesoDeColaMuerta`: lee `<tópico>.DLT` y republica al tópico original con las cabeceras | el mensaje reprocesado llega al consumidor | `ColaMuertaKafkaTest` verde | HECHO (`evidencia/H6-S2-cola-muerta-reprocesable.txt`) |
| H6.S2.M3 | Escenario real en notificaciones: `REVOKE` del permiso de `svc_notificaciones` → DLT → `GRANT` → reproceso → UN aviso | tres avisos preparados tras el reproceso, ninguno antes | `CU80ColaMuertaKafkaTest` verde | HECHO (`evidencia/H6-S2-cola-muerta-reprocesable.txt`) |
| H6.S2.M4 | Regla de alerta sobre la métrica (si `despliegue/alertas/reglas.yml` la admite) | regla presente y válida | `python3 -c yaml.safe_load` + verificador si existe | DESCARTADO (relevo g, por instrucción de la orquestadora: `reglas.yml:3` «Cada regla es DATO: un detector (SQL de solo lectura)»; `evaluar_alarmas.py:78-84` `sql_de` solo acepta SQL o `@outbox_detenido*`; `AlarmasContratoTest.java:141-147` exige `SELECT`; `prometheus.yml` sin `rule_files` (grep = 0). La métrica es de Prometheus: no hay detector que la lea. Evidencia `evidencia/H12-H6-S2-M4-descartado.txt`) |

## H7 — Correcciones de REV-12 (FAIL, rama `claude/mvp-rev12-notificaciones` @ b1c504095, pedido de la orquestadora)
**CA:** los hallazgos R12-01..13 quedan corregidos o registrados con su decisión; prueba con broker real SIN auto-create.
**DoD:** pruebas dirigidas verdes; `ci_pasos.sh` «FALLOS: ninguno»; regresión `--rerun-tasks`. **Estado:** HECHO (R12-10 registrado como pendiente; ver REPORTE)

### H7.S1 — Bloqueante y altas
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H7.S1.M1 | R12-01: `listar_topicos.py` agrega `<tópico>.DLT` por cada tópico consumido (y `crear-topicos.sh` los crea); verificador que falla si falta | la lista incluye la DLT de cada `@KafkaListener` | `python3 scripts/test_listar_topicos.py` | HECHO (`H7-S1-M1-dlt-en-crear-topicos.txt`) |
| H7.S1.M2 | R12-01: publicar en la DLT falla → métrica `cola_muerta.fallo_publicacion` + ERROR visibles (no silencio); al arrancar, aviso + métrica si falta la DLT de un tópico escuchado | broker real SIN auto-create: sin DLT el fallo se cuenta; con las DLT creadas, el mensaje de atrás se procesa | `ColaMuertaSinAutoCreateKafkaTest` | HECHO (`H7-S1-plataforma-rev12.txt`) |
| H7.S1.M3 | R12-12: reproceso acotado al offset final de la DLT al empezar + cabecera contador; al tope, «estacionado» sin republicar | un mensaje que sigue fallando no entra en bucle y se estaciona | `ColaMuertaKafkaTest` | HECHO (`H7-S1-plataforma-rev12.txt`) |
| H7.S1.M4 | R12-03 + R12-13: `trace_id`/`correlation_id`/`event_id` de Kafka validados con la regla de `Traza.normalizar` en el interceptor, el outbox, el sobre y el WARN | cabecera con salto de línea → no entra al MDC ni al log ni al outbox | `InterceptorDeTrazaKafkaTest` + `TrazaKafkaTest` | HECHO (`H7-S1-plataforma-rev12.txt`) |
| H7.S1.M5 | R12-04 + R12-06: `tipo` del cobro; solo `APORTE_PERIODICO` (o sin tipo) avisa; el resto se registra sin aviso; el aplicado decide por «se vio el cobro de este pago» | RECARGO_MORA → 0 avisos y el aplicado no reintenta | `CU80AvisosDelCicloTest` | HECHO (`H7-notificaciones-rev12.txt`) |

### H7.S2 — Medias y bajas
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H7.S2.M1 | R12-02: punto de invocación del reproceso (proceso de una vez por propiedad) + runbook en `docs/operacion/` | el runbook describe el comando y el runner lo ejecuta | prueba del runner | HECHO (`H7-S2-M1-r1202-reproceso.txt`) |
| H7.S2.M2 | R12-05: un canal sin plantilla o con variable faltante queda `SUPRIMIDA` con motivo sin tumbar IN_APP | IN_APP sale aunque CORREO no tenga plantilla | `CU80PuertasTest` | HECHO (`H7-notificaciones-rev12.txt`) |
| H7.S2.M3 | R12-08: `canales_permitidos` ∩ encendidos y `cadena_respaldo` (un solo canal externo, el primero viable) | con PUSH y CORREO viables sale solo PUSH (+ bandeja) | `CU80PuertasTest` | HECHO (`H7-notificaciones-rev12.txt`) |
| H7.S2.M4 | R12-09: no mostrar «(sin dato)»: el consumidor de avisos queda APAGADO por omisión hasta D-1 | sin propiedad, no hay listener; con ella, sí | prueba de arranque/condición | HECHO (`H7-notificaciones-rev12.txt`) |
| H7.S2.M5 | R12-07: la excepción pasa por `%maskPii`; documento de identidad enmascarado; JSON del appender ESTRUCTURADO válido | correo/token/cuenta/CI de la excepción enmascarados; el JSON parsea | `PatronDeLogTest` | HECHO (`H7-S2-M5-r1207-logs.txt`) |
| H7.S2.M6 | R12-11: REPORTE con peldaños según la evidencia; R12-10 registrado | revisión | REPORTE | HECHO (`REPORTE.md`) |

## H8 — REV-12 2.ª pasada (`origin/claude/mvp-rev12-notificaciones` @ 333c072d9) y avisos con el rótulo de B-58 (EJEC-12 retomado el 2026-12-02)
**CA:** R12-14..17 corregidos o registrados con su decisión; el aviso del cobro usa `grupoNombre`/`periodoNumero` del
pacto v2 de aportes (B-58, rama `origin/claude/mvp-ejec8-apertura-periodo`); la regresión de notificaciones y la
réplica de CI quedan sin rojos.
**DoD:** pruebas dirigidas verdes (salida pegada); regresión `--rerun-tasks` de plataforma mensajería + notificaciones;
`ci_pasos.sh` «FALLOS: ninguno». **Estado:** HECHO a nivel de microtareas (8/8, retomado y cerrado en la nube el 2026-12-02). B-58 quedó probado contra el DOBLE del pacto v2 (EJEC-8 no está en esta rama ni en dev): falta la verificación contra el productor real cuando EJEC-8 llegue a dev. Peldaño: TESTED.

### H8.S1 — R12-17: el rojo de regresión (TEST_BUG)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H8.S1.M1 | `ColaMuertaSinAutoCreateKafkaTest`: el arranque del broker (`@BeforeAll`) con su propio tope, sin tocar el tope de 5 s del corredor ni las aserciones | la clase pasa en frío (imagen sin caché) y en tibio; las 3 aserciones intactas | `./gradlew :plataforma:comun-mensajeria:test --tests "*ColaMuertaSinAutoCreateKafkaTest*" --rerun-tasks` rojo antes / verde después | HECHO (`evidencia/H8-S1-M1-r1217-beforeall.txt`; re-verificado en la nube: control sin el tope rojo `arrancar() timed out after 5 seconds`, con el tope verde en tibio y en frío) |

### H8.S2 — R12-16 (Baja): tópicos espurios en `listar_topicos.py`
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H8.S2.M1 | `listar_topicos.py` no saca tópicos de nombres de consumidor ni de marcas (`notificaciones.aporte_cobrado`, `…pago_cobrado_visto`) | `python3 scripts/listar_topicos.py \| grep '^aportaya.notificaciones.'` no lista esos cuatro; los tópicos reales y sus DLT siguen | `python3 -I scripts/test_listar_topicos.py` verde + grep | HECHO (`evidencia/H8-S2-M1-r1216-topicos-espurios.txt`: control rojo 4 FALLAS, con filtro OK; 280→276 tópicos, solo los 4 espurios) |

### H8.S3 — R12-14 (Media): encender el consumidor no pierde avisos
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H8.S3.M1 | `auto-offset-reset: earliest` en `application.yml` de notificaciones y prueba Kafka SIN forzarlo (el valor efectivo es el del archivo) | con el grupo sin offsets, un cobro+aplicado publicado ANTES de encender produce su aviso | `./gradlew :servicios:notificaciones:integrationTest --tests "*CU80EncendidoSinOffsetsKafkaTest*"` (prueba nueva) + las otras dos clases Kafka | HECHO (`evidencia/H8-S3-M1-r1214-offset.txt`: rojo con `latest`, verde con `earliest` del archivo; 3 clases Kafka verdes) |

### H8.S4 — Avisos del ciclo contra el contrato de B-58
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H8.S4.M1 | Pacto `aportes-notificaciones-aporte-cobrado.json` v2 (`grupoNombre`, `periodoNumero` opcionales, como el v2 de aportes→núcleo) y el borde los lee; mal formados se rechazan | el ejemplo v2 se consume con rótulo; v1 sin rótulo sigue leyéndose; `periodoNumero` 0/negativo/no entero → rechazo | `./gradlew :servicios:notificaciones:test --tests "*ConsumidorDeAvisosDelCicloKafkaTest*"` | HECHO contra el doble del pacto v2 (`evidencia/H8-S4-M1-pacto-v2.txt`: 26/26; correcto, límite e inválido) |
| H8.S4.M2 | `VariablesDelAviso` usa el rótulo; sin rótulo NO se avisa «(sin dato)» (se registra `SIN_AVISO_SIN_ROTULO`) y el consumidor se enciende por omisión | con rótulo: el cuerpo renderizado lleva el nombre y el periodo; sin rótulo: 0 avisos y el aplicado no reintenta | `./gradlew :servicios:notificaciones:integrationTest --tests "*CU80AvisosDelCiclo*"` | HECHO contra el doble del pacto v2 (`evidencia/H8-S4-M2-avisos-con-rotulo.txt`; unit 60/60, CU80* 36/36) |

### H8.S5 — R12-15 (Media): el respaldo se decide al entregar, no al encolar
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H8.S5.M1 | CU-80 deja el canal de respaldo en espera (`CREADA`) mientras el externo elegido está en curso; CU-83: si el externo se envía, el respaldo queda `SUPRIMIDA` «Respaldo no necesario»; si termina en cola muerta, se confirma el siguiente de la cadena | PUSH a cola muerta ⇒ CORREO entra a `cola_envio`; PUSH enviado ⇒ CORREO `SUPRIMIDA` y 0 envíos | `./gradlew :servicios:notificaciones:integrationTest --tests "*CU80Canales*"` | HECHO (`evidencia/H8-S5-M1-r1215-respaldo-al-entregar.txt`: CU80CanalesTest 5/5; CU80*+CU83* verdes) |

### H8.S6 — Cierre
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H8.S6.M1 | Regresión `--rerun-tasks` de `comun-mensajeria` + `notificaciones` (todos sus corredores) | 0 fallos | salida pegada | HECHO (`evidencia/H8-S6-M1-regresion.txt`: 1.ª roja por `BarridoTest` 308 líneas → partida; 2.ª 269 pruebas, 0 fallos) |
| H8.S6.M2 | Réplica de CI (`ci_pasos.sh`) | «FALLOS: ninguno» | salida pegada | HECHO (`evidencia/H8-S6-M2-ci-pasos.txt`: 15 pasos exit=0, «FALLOS: ninguno», sin diff) |

## H9 — REV-12 3.ª pasada (`origin/claude/mvp-rev12-notificaciones`, INFORME 2026-12-02 @ 5c8a01621: FAIL 0 A · 1 M · 3 B) — EJEC-12 relevo c, nube
**CA:** Dado el informe de la 3.ª pasada, cuando se corre `ColaMuertaSinAutoCreateKafkaTest` diez veces seguidas con
`--rerun-tasks` y la regresión entera, entonces todas en verde sin subir timeouts, sin reintentos y sin debilitar
aserciones; R12-20 y R12-21 corregidos o registrados; R12-19 registrado (su prueba vive en aportes, fuera del lote).
**DoD:** 10 corridas pegadas; regresión `--rerun-tasks` de `comun-mensajeria` + `notificaciones`; `ci_pasos.sh`
«FALLOS: ninguno». **Estado:** HECHO (8/8, nube 2026-12-02). Peldaño: TESTED (Testcontainers + Postgres real; sin stack)

Causa de R12-18 (demostrada por REV-12, INFORME §3): los dos tópicos de la prueba comparten UN `@KafkaListener` (un
consumidor). Cada fallo al publicar en la DLT inexistente hace que `DefaultErrorHandler` re-busque TODAS las particiones
del lote; si el lote trae primero al tópico SIN DLT, `bueno-1` del tópico CON DLT no se procesa nunca. Corrección de raíz:
un oyente (un `groupId`, un contenedor) por tópico, que es lo que la prueba quería afirmar (lo que pasa en UNA cola).

### H9.S1 — R12-18 (Media): prueba determinista
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H9.S1.M1 | `ColaMuertaSinAutoCreateKafkaTest`: un `@KafkaListener` con su `groupId` por tópico; las aserciones y los topes, intactos | el tópico CON DLT avanza aunque el SIN DLT esté trabado, en cualquier orden de lote | `./gradlew :plataforma:comun-mensajeria:test --tests "*ColaMuertaSinAutoCreateKafkaTest*" --rerun-tasks` verde | HECHO (`fb9a3ae79`; verde 1/1, y las 10 de M2) |
| H9.S1.M2 | Diez corridas seguidas | 10/10 verdes | bucle de 10 × el comando de M1, salida pegada | HECHO (`evidencia/H9-S1-M2-r1218-diez-corridas.txt`: 10/10, 0 re-búsquedas de CON DLT emparejadas con el SIN DLT) |

### H9.S2 — R12-20 (Baja): la frase del producto
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H9.S2.M1 | Javadoc de `ConfiguracionMensajeria`/`VerificadorDeColasMuertas`/la prueba y REPORTE dicen lo que pasa: sin la DLT de un tópico puede detenerse TODO el oyente (todos sus tópicos), no solo esa partición | `grep` sin la frase vieja; compila | `./gradlew :plataforma:comun-mensajeria:compileJava` + grep | HECHO (`evidencia/H9-S2-M1-r1220-frase.txt`) |

### H9.S3 — R12-21 (Baja): respaldo de canales
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H9.S3.M1 | (a) un envío externo que va a la cola muerta deja su notificación `FALLIDA` aunque no haya respaldo pendiente | sin respaldo: notificación `FALLIDA`, no `EN_COLA` | `./gradlew :servicios:notificaciones:integrationTest --tests "*CU80Canales*"` (caso nuevo, rojo antes) | HECHO (`evidencia/H9-S3-r1221-respaldo.txt`: rojo `EN_COLA` → verde 7/7) |
| H9.S3.M2 | (b) los eventos de outbox del respaldo resuelto desde CU-83 llevan el `correlation_id` de la notificación original, no la traza del lote | el evento `notificacion_encolada` del respaldo tiene el `correlation_id` del cobro | mismo comando (caso nuevo, rojo antes) | HECHO (`evidencia/H9-S3-r1221-respaldo.txt`: rojo traza del lote → verde 7/7) |

### H9.S4 — R12-19 (Baja): prueba de contrato del lado productor
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H9.S4.M1 | Registrar en el REPORTE que la prueba productora del pacto v2 va en aportes (EJEC-8), fuera de este lote | figura en Pendiente con dueño | `grep -n R12-19 REPORTE.md` | HECHO (fila en Pendiente del REPORTE) |

### H9.S5 — Cierre
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H9.S5.M1 | Regresión `--rerun-tasks` de `comun-mensajeria` + `notificaciones` | 0 fallos | salida pegada | HECHO (`evidencia/H9-S5-M1-regresion.txt`: 271/0, tres corridas) |
| H9.S5.M2 | Réplica de CI (`ci_pasos.sh`) | «FALLOS: ninguno» | salida pegada | HECHO (`evidencia/H9-S5-M2-ci-pasos.txt`: 1.ª roja por nombres → 2.ª «FALLOS: ninguno») |

## H10 — Fusión de `origin/claude/nice-mayer-29szbv` en esta rama (integración 17 FAIL por 6 conflictos) — EJEC-12 relevo e, nube 2026-12-02
**CA:** Dado que `git merge --no-ff` de esta rama sobre nice-mayer da CONFLICT en 6 archivos de notificaciones, cuando se
fusiona nice-mayer DENTRO de esta rama (sin rebase) y se resuelve cada conflicto conservando el comportamiento de ambos
lados (EJEC-9 R9-07/R9-09 y lo integrado por EJEC-13/14/16/17; y R12-18/20/21 y B-42/B-58 de esta rama), entonces el
merge inverso (esta rama sobre nice-mayer) no tiene conflictos y la regresión queda en verde.
**DoD:** merge commit empujado sin force; regresión `--rerun-tasks` de `notificaciones` + `comun-mensajeria` 0 fallos;
`ColaMuertaSinAutoCreateKafkaTest` 5/5 con `--rerun-tasks`; `ci_pasos.sh` sin fallos; esquema ×2 sin deriva;
`git merge-tree` simulado de esta rama sobre nice-mayer sin conflictos. **Estado:** HECHO (8/8; D-15 decidida e implementada en H13)

### H10.S1 — Resolución
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H10.S1.M1 | `git merge --no-ff origin/claude/nice-mayer-29szbv`; resolver cada archivo en conflicto conservando ambos lados; `docs/trabajo/2026-12-01-mvp-ciclo-central/*` gana nice-mayer | 0 marcadores de conflicto; compila | `git diff --check` + `./gradlew :servicios:notificaciones:compileJava :servicios:notificaciones:compileTestJava :servicios:notificaciones:compileIntegrationTestJava` exit 0 | HECHO (`evidencia/H10-S1-M1-merge-y-compilacion.txt`: 0 marcadores, BUILD SUCCESSFUL) |
| H10.S1.M2 | Merge inverso simulado: esta rama sobre nice-mayer | 0 conflictos | `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` exit 0 | HECHO (`evidencia/H10-S1-M2-merge-inverso.txt`: merge-tree exit 0; nice-mayer es ancestro) |
| H10.S1.M3 | (agregada al correr la regresión) `BarridoTest` tamaño: `CU83DespacharLote` (335 en nice-mayer → 372) y `CU83VenenoRolRealTest` (381 → 392) superan 300 líneas. Extraer sin cambiar comportamiento: `marcar`/`aColaMuerta` a `ResultadoDelEnvio`, la llamada con tiempo máximo a `LlamadaAlProveedor`; la prueba partida en dos clases sin quitar casos | ambos < 300; mismas pruebas | `./gradlew :servicios:notificaciones:testBarrido --rerun-tasks` verde + regresión H10.S2.M1 | HECHO (`evidencia/H10-S1-M3-barrido.txt`: 280/191/134/106 líneas, testBarrido BUILD SUCCESSFUL, 6/6 pruebas) |
| H10.S1.M4 | (agregada) Choque de comportamiento B-06 × B-42 en CU-80: la prueba de B-06 espera fila de bandeja para un aviso SOLO por CORREO; `CU80PuertasTest` (B-42) exige que un aviso solo PUSH NO deje bandeja (skill `notificaciones-consentimiento`: bandeja = IN_APP). Mismo caso, aserciones opuestas: no se resuelve por fusión sin debilitar una | registrado con dueño | `grep -n D-15 REPORTE.md` | HECHO (D-15 DECIDIDA por Pablo 2026-12-03 «siempre en bandeja» e implementada en H13: gana B-06; `CU80PuertasTest` ajustada al requisito decidido — `evidencia/H13-S2-M1-regresion.txt`) |

### H10.S2 — Verificación
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H10.S2.M1 | Regresión `notificaciones` + `comun-mensajeria` | 0 fallos | `./gradlew :plataforma:comun-mensajeria:test :servicios:notificaciones:test :servicios:notificaciones:integrationTest --rerun-tasks` | HECHO (re-corrida en H13 sobre el árbol actual: 0 fallos, la única roja era D-15 — `evidencia/H13-S2-M1-regresion.txt`; la corrida original 283/1 queda en `evidencia/H10-S2-M1-regresion.txt`) |
| H10.S2.M2 | `ColaMuertaSinAutoCreateKafkaTest` cinco veces | 5/5 verdes | bucle de 5 × `--rerun-tasks` | HECHO (`evidencia/H10-S2-M2-colamuerta-cinco.txt`: 5/5 BUILD SUCCESSFUL) |
| H10.S2.M3 | Réplica de CI | «FALLOS: ninguno» | `scripts/ci_pasos.sh` | HECHO (`evidencia/H10-S2-M3-ci-pasos.txt`: 15/15 exit 0, «FALLOS: ninguno») |
| H10.S2.M4 | Esquema ×2 sin deriva | 2.ª corrida sin cambios, deriva 0 | `psql -f sql/aplicar.sql` dos veces | HECHO (`evidencia/H10-S2-M4-esquema-x2.txt`: exit 0 ×2, 463 tablas) |

## H11 — 2.º merge de `origin/claude/nice-mayer-29szbv` (EJEC-8 aportes + CIERRE-T1) y B-58 contra el productor real — EJEC-12 relevo f, nube 2026-12-03
**CA:** Dado que nice-mayer avanzó (EJEC-8 apertura de periodos/aportes, partición de barrido `5109a2b59`, CIERRE-T1), cuando
se fusiona otra vez DENTRO de esta rama (sin rebase) conservando ambos lados (en `docs/trabajo/2026-12-01-mvp-ciclo-central/*`
gana nice-mayer), entonces compila, el merge inverso entra limpio en nice-mayer, y el consumidor de notificaciones acepta el
payload REAL que emite aportes (no el doble). **DoD:** merge empujado sin force; prueba de contrato contra el emisor real con
salida pegada; regresión `--rerun-tasks` de notificaciones + comun-mensajeria; ColaMuerta ×5; `ci_pasos.sh` 15/15; esquema ×2;
`git merge-tree` exit 0. **Estado:** HECHO (7/7; la roja D-15 se cerró en H13)

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H11.S1.M1 | `git merge --no-ff origin/claude/nice-mayer-29szbv`; 4 conflictos de CU-83 (dos particiones paralelas del barrido: la mía de H10.S1.M3 y la de nice-mayer `5109a2b59`). Se adopta la estructura de nice-mayer (`LlamadaAlProveedor.enviarConTiempoMaximo`, `MarcadoDelEnvio`, `BaseDeDespachoConRolReal`, `CU83ReservaRolRealTest`) y se re-aplica R12-15 (`RespaldoAlResolver`); se borran mis duplicados (`ResultadoDelEnvio`, `BaseDeVenenoRolReal`, `CU83ReplicasRolRealTest`) tras comprobar que los 6 casos son los mismos | 0 marcadores; compila; spotless | `grep` marcadores + `./gradlew :servicios:notificaciones:spotlessCheck compileJava compileTestJava` exit 0 | HECHO (`evidencia/H11-S1-M1-merge-y-compilacion.txt`: 0 marcadores, BUILD SUCCESSFUL) |
| H11.S1.M2 | Merge inverso simulado sobre la punta actual de nice-mayer | 0 conflictos | `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` exit 0 | HECHO (`evidencia/H11-S1-M2-merge-inverso.txt`: exit 0; se re-corre al cierre) |
| H11.S2.M1 | B-58: el consumidor de notificaciones lee el `aportes.aporte_cobrado` que construye el código REAL de aportes (EJEC-8), no el ejemplo del pacto | el payload real (con `grupoNombre`/`periodoNumero`) se acepta y produce el rótulo; un real v1 sin rótulo no se avisa | prueba dirigida, salida pegada | HECHO (`evidencia/H11-S2-M1-b58-productor-real.txt`: aportes real 7/7, 7 payloads capturados, consumidor 4/4 + 26/26, control rojo) |
| H11.S3.M1 | Regresión notificaciones + comun-mensajeria (10 corredores, `--rerun-tasks`) | 0 fallos salvo D-15 (DECISION_REQUIRED, sin debilitar) | `./gradlew {…}:{spotlessCheck,check,test,webTest,integrationTest,contractTest,sagaTest,e2eTest,testBarrido,jacocoTestCoverageVerification} --rerun-tasks --continue` | HECHO (re-corrida en H13: 0 fallos — `evidencia/H13-S2-M1-regresion.txt`; más el DoD completo de 10 corredores de comun-mensajeria + check/e2eTest/cobertura de notificaciones: BUILD SUCCESSFUL, misma evidencia) |
| H11.S3.M2 | `ColaMuertaSinAutoCreateKafkaTest` ×5 `--rerun-tasks` | 5/5 | bucle | HECHO (`evidencia/H11-S3-M2-colamuerta-cinco.txt`: 5/5, ~15 s cada una) |
| H11.S3.M3 | `ci_pasos.sh` | 15/15 «FALLOS: ninguno» | `bash ci_pasos.sh` | HECHO (`evidencia/H11-S3-M3-ci-pasos.txt`: 15/15 exit 0, «FALLOS: ninguno») |
| H11.S3.M4 | Esquema ×2 | exit 0 ×2 | `psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql` ×2 | HECHO (`evidencia/H11-S3-M4-esquema-x2.txt`: exit 0 ×2, 463 tablas) |

## H12 — Los avisos sin destinatario se resuelven consultando al servicio dueño (decisión técnica de la orquestadora) — EJEC-12 relevo g, nube 2026-12-03
**Decisión (orquestadora, técnica; CONFIRMADA por Pablo el 2026-12-03 según el REPORTE del ciclo central de nice-mayer 85c3d8e1f: «notificaciones consulta por API al servicio dueño… no se cambian eventos ajenos (EJEC-12g)»):** NO se cambian los eventos de otros servicios. El consumidor de
notificaciones RESUELVE destinatarios y datos faltantes preguntándole a la API del servicio dueño (grupos: cupo → usuario
titular, nombre, turnos; aportes: obligaciones abiertas y vencimientos; entregas: beneficiario y neto; nucleo-financiero:
saldo del mayor), con tiempo máximo, reintento solo en GET (idempotente), circuit breaker y degradación declarada
(98.2). Si la API no existe con credencial de servicio, se construye el doble del contrato y se ejercita en 3 niveles
(regla 65), y se anota el endpoint faltante del lado productor.
**Hallazgo (descubrimiento):** ninguna de las cuatro consultas existe hoy para una credencial de servicio:
`grupos GET /grupos/{grupoId}/detalle` es `@Permiso("PARTICIPANTE")` y solo para integrantes
(`servicios/grupos/.../web/RutasDelGrupo.java:75`); `aportes GET /aportes/participantes/{p}/obligaciones-abiertas` es
`BILLETERA_VER` y solo de la persona de la sesión (`aportes.yaml:427`); entregas no tiene GET de una entrega
(`entregas.yaml`); nucleo-financiero da el saldo por `cuentaId` al titular (`nucleo-financiero.yaml:89`). ⇒ los cuatro
clientes HTTP se escriben contra el contrato PROPUESTO (pactos `contratos/pactos/*-notificaciones-*-consulta.json`) y se
verifican contra dobles; quedan APAGADOS por omisión hasta que el productor publique el endpoint.
**CA:** Dado cada hecho del ciclo (grupo iniciado, sorteo revelado, desembolso acreditado, obligación en su escalón de
recordatorio), cuando notificaciones lo procesa, entonces consulta al dueño fuera de la transacción y deja exactamente un
aviso por destinatario y canal (idempotente por clave), y si el dueño no responde no inventa nada: el mensaje se
reintenta y termina en la cola muerta reprocesable (o el trabajo lo deja para la próxima vuelta).
**Los cuatro avisos son las microtareas H1.S4.M1–M4** (no se duplican acá; su fila se actualiza en H1.S4).
**DoD:** pruebas del cliente contra servidor HTTP doble (correcto/límite/inválido) + pruebas de los casos de uso con
Postgres real y rol `svc_notificaciones` contra el doble del puerto (3 niveles) + regresión. **Estado:** HECHO (8/8; la regresión quedó en 0 rojas con D-15 en H13). Los cuatro avisos (H1.S4) HECHO contra DOBLE; contra los productores reales, pendiente de que publiquen sus endpoints (ver REPORTE · Pendiente)

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H12.S1.M1 | Cliente HTTP de servicio de notificaciones (`ClienteDelDueno`): credencial de servicio, tiempo máximo explícito, reintento SOLO GET con backoff+jitter+tope, circuit breaker; 4xx de negocio ⇒ vacío, red/5xx/circuito ⇒ `DuenoNoDisponible` | correcto 200 ⇒ cuerpo; 500 dos veces y 200 ⇒ cuerpo (reintento); timeout ⇒ excepción; 404 ⇒ vacío; sin credencial ⇒ excepción sin pedido | `./gradlew :servicios:notificaciones:test --tests '*ClienteDelDuenoTest'` | HECHO (`evidencia/H12-S1-M1-cliente-del-dueno.txt`: 9/9 — correcto, límite 404 y 503→200, inválido sin credencial/500/tiempo máximo/403/400/ilegible/circuito) |
| H12.S1.M2 | 4 adaptadores (`GruposParaAvisosPorHttp`, `AportesParaAvisosPorHttp`, `EntregasParaAvisosPorHttp`, `SaldoDelMayorPorHttp`) + 4 pactos de consumo propuestos | cada adaptador traduce el ejemplo del pacto (correcto), el borde (listas vacías, nulos permitidos) y rechaza el cuerpo que viola el pacto (inválido) | `--tests '*ParaAvisosPorHttpTest'` (`GruposYAportes…` + `EntregasYSaldo…`) | HECHO (`evidencia/H12-S1-M2-adaptadores.txt`: 9/9 contra el doble; productor real NO cubierto) |
| H12.S2.M1 | Bordes de Kafka de los tres hechos (`ConsumidorDeHechosConsultadosKafka`, apagado por omisión) | evento mal formado ⇒ `IllegalArgumentException` (cola muerta sin reintento) | `--tests '*ConsumidorDeHechosConsultadosKafkaTest'` | HECHO (`evidencia/H12-S2-M1-borde-kafka.txt`: 3/3 con el ejemplo del pacto real de grupo_iniciado y las cargas de CU-60/CU-28; las 3 `.DLT` salen de `listar_topicos.py`) |
| H12.S3.M1 | `git merge --no-ff origin/claude/nice-mayer-29szbv` (en `docs/trabajo/2026-12-01-mvp-ciclo-central/*` gana nice-mayer) | 0 marcadores, compila | `grep` + `compileJava compileTestJava` | HECHO (`evidencia/H12-S3-M1-merge.txt`: punta 85c3d8e1f, sin conflictos, docs del ciclo central = nice-mayer, compila) |
| H12.S3.M2 | Regresión notificaciones + comun-mensajeria `--rerun-tasks` | 0 rojas salvo D-15 | gradle | HECHO (re-corrida en H13: 0 rojas, D-15 implementada — `evidencia/H13-S2-M1-regresion.txt`) |
| H12.S3.M3 | `ColaMuertaSinAutoCreateKafkaTest` ×5 | 5/5 | bucle | HECHO (`evidencia/H12-S3-M3-colamuerta-cinco.txt`: 5/5 exit 0, ~25 s cada una) |
| H12.S3.M4 | `ci_pasos.sh` | 15/15 | script | HECHO (`evidencia/H12-S3-M4-ci-pasos.txt`: 15/15 «FALLOS: ninguno» sobre el árbol commiteado; 1.ª corrida 12/15 por 6b/6d/6h de este relevo, corregidas y re-verificadas en `evidencia/H12-S3-M4-reverificacion.txt`) |
| H12.S3.M5 | `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` | exit 0 | git | HECHO (`evidencia/H12-S3-M5-merge-tree.txt`: exit 0 contra nice-mayer 85c3d8e1f; nice-mayer es ancestro) |

## H13 — D-15: todo aviso deja SIEMPRE fila en la bandeja de la app (relevo h, nube 2026-12-03)

**Decisión D-15 (Pablo, 2026-12-03, «Sí, siempre en bandeja»):** todo aviso que sale —por correo, push o ambos— deja
también su fila en `bandeja_entrada` (la bandeja es el historial completo). Reemplaza la regla anterior de B-42 «la
bandeja es solo del canal IN_APP» (`CU80PuertasTest:69-71`), que pasa a afirmar lo decidido. Lote: `servicios/notificaciones`
(sin cambio de contrato ni de esquema: `uq_bandeja_entrada_notificacion_id` ya existe; el front lee la misma tabla).
**CA:** Dado un aviso que pasa las puertas por cualquier canal, cuando se materializa, entonces el destinatario tiene
UNA fila en su bandeja por hecho (aunque el hecho salga por IN_APP y un externo, o por un respaldo), y reprocesar el
mismo aviso no agrega otra.
**DoD:** pruebas dirigidas con PostgreSQL real y rol `svc_notificaciones` + regresión completa de notificaciones 0 fallos
+ `testBarrido` + `ci_pasos.sh` 15/15 + `git merge-tree` exit 0. **Estado:** HECHO (5/5)

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H13.S1.M1 | `DespachoDeAviso.materializar` deja fila de bandeja para todo canal; en un hecho multicanal, una sola por hecho y usuario (R12-24, frase corregida: NO hay candado propio ni restricción en la base; la invariante se sostiene porque los avisos de un hecho se materializan en UNA transacción, `confirmarEn` bloquea las `CREADA` del hecho con `FOR UPDATE` —desde H14 también en los caminos D-16— y la clave de deduplicación es única; el chequeo es un `SELECT` previo (`hayBandejaDelHecho`). Riesgo residual declarado en el REPORTE, ligado a D-20) | `CU80AvisoDeAccesoTest#avisoConCorreoVerificado` verde sin tocar sus aserciones | `./gradlew :servicios:notificaciones:integrationTest --tests '*CU80AvisoDeAccesoTest*' --rerun-tasks` | HECHO (`evidencia/H13-S1-M1-bandeja-siempre.txt`: 4/4, la roja de D-15 en verde sin tocar la prueba) |
| H13.S1.M2 | `CU80PuertasTest#pushVerificadoConProveedor` ajustado a D-15 (PUSH deja 1 fila, con esa notificación) + prueba nueva: hecho IN_APP+CORREO ⇒ 1 fila; respaldo tras cola muerta ⇒ sigue 1; reintento ⇒ sigue 1 | las tres verdes; control rojo con el código anterior | `--tests '*CU80PuertasTest*' --tests '*CU80BandejaSiempreTest*'` | HECHO (`evidencia/H13-S1-M2-pruebas-d15.txt`: 6/6 + 5/5; control rojo con el código anterior y 2 mutantes muertos) |
| H13.S2.M1 | Regresión completa de notificaciones (test, webTest, integrationTest, contractTest, sagaTest) + `testBarrido` | 0 fallos | `./gradlew :servicios:notificaciones:{test,webTest,integrationTest,contractTest,sagaTest,testBarrido} --rerun-tasks --continue` | HECHO (`evidencia/H13-S2-M1-regresion.txt`: notificaciones 273/0 —test 89, webTest 47, integrationTest 135, testBarrido 2; contractTest y sagaTest NO-SOURCE— + comun-mensajeria 32/0; spotless y criterios en verde) |
| H13.S2.M2 | `ci_pasos.sh` sobre el árbol commiteado | 15/15 «FALLOS: ninguno» | script | HECHO (`evidencia/H13-S2-M2-ci-pasos.txt`: 15/15 «FALLOS: ninguno» sobre ab6a4f40f) |
| H13.S2.M3 | `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` | exit 0 | git | HECHO (`evidencia/H13-S2-M3-merge-tree.txt`: exit 0; nice-mayer 85c3d8e1f es ancestro) |

## H14 — REV-12 final (`origin/claude/mvp-rev12-final` @ e0e946d0f, FAIL 0 A · 1 M · 3 B): R12-22 y Bajas (relevo i, nube 2026-12-03)

**R12-22 (Media):** `AvisosConsultados` y `RecordatoriosDeAportes` despachan con `cu80.despacharEn` CADA canal encendido
y permitido ⇒ con PUSH y CORREO viables, el mismo hecho sale por los dos, ignorando `cadena_respaldo` (`PUSH>CORREO`,
`sql/60_semillas/15-eventos-y-plantillas.sql:54`). Corrección: el mismo camino que `AvisosDelCiclo` (`prepararEn` por
canal + `confirmarEn` del hecho, en la MISMA transacción): IN_APP primero (cierra **R12-23**), luego el primer externo
de la cadena; los demás quedan en `CREADA` como respaldo que CU-83 (`RespaldoDeCanales`) suprime o confirma. La bandeja
(D-15) sigue siempre. Lote: `servicios/notificaciones` (sin cambio de contrato ni de esquema).
**CA:** Dado un destinatario con PUSH y CORREO verificados y proveedores activos, cuando llega `GRUPO_COMPLETO` (o un
recordatorio de aporte), entonces sale **un** envío externo (PUSH, primero de la cadena) + IN_APP, la fila de bandeja es
la del IN_APP, y la entrega doble o la re-publicación no agregan envíos ni filas.
**DoD:** prueba dirigida roja antes / verde después (PostgreSQL real, rol `svc_notificaciones`) + regresión notificaciones
`--rerun-tasks` 0 fallos + `testBarrido` + `ci_pasos.sh` 15/15 + `git merge-tree` exit 0. **Estado:** HECHO (6/6)

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H14.S1.M1 | Prueba `CU80CadenaDeRespaldoD16Test` (de la prueba temporal de la revisora, m4): GRUPO_COMPLETO y recordatorio con PUSH+CORREO viables ⇒ 1 externo, bandeja = IN_APP; entrega doble/re-publicación no duplican; límite: sin PUSH verificado ⇒ sale CORREO; inválido: sin externos ⇒ solo IN_APP | roja con el código actual (externos=2) | `./gradlew :servicios:notificaciones:integrationTest --tests '*CU80CadenaDeRespaldoD16Test*' --rerun-tasks` | HECHO (`evidencia/H14-S1-M1-rojo-r1222.txt`: 3 rojas de 5 con el código previo — externos `[CORREO, PUSH]`, bandeja en CORREO) |
| H14.S1.M2 | `AvisosConsultados.avisar` y `RecordatoriosDeAportes.avisar` usan `prepararEn` + `confirmarEn` por hecho | H14.S1.M1 verde sin tocar la prueba | mismo comando | HECHO (`evidencia/H14-S1-M2-verde-r1222.txt`: 5/5 sin debilitar aserciones; 1 TEST_BUG propio de partición corregido y declarado) |
| H14.S2.M1 | R12-24 (frase del PLAN H13.S1.M1 «candado de transacción por hecho») y R12-25 (comentario vencido en `application.yml:43`) | texto corregido | `grep -n "a confirmar por Pablo" application.yml` → vacío; `grep -n "candado de transacción por hecho" PLAN.md` → solo esta fila | HECHO (`evidencia/H14-S2-M1-bajas.txt`) |
| H14.S3.M1 | Regresión notificaciones (test, webTest, integrationTest, contractTest, sagaTest, testBarrido) `--rerun-tasks` | 0 fallos | gradle | HECHO (`evidencia/H14-S3-M1-regresion.txt`: 278/0 — test 89, webTest 47, integrationTest 140, testBarrido 2) |
| H14.S3.M2 | `ci_pasos.sh` sobre el árbol commiteado | 15/15 | script | HECHO (`evidencia/H14-S3-M2-ci-pasos.txt`: «FALLOS: ninguno» sobre a312e20c1; 1.ª corrida roja en 6d por criterios faltantes, corregida) |
| H14.S3.M3 | `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` | exit 0 | git | HECHO (`evidencia/H14-S3-M3-merge-tree.txt`: exit 0 contra nice-mayer 6cda1983c) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Cambiar la fábrica de Kafka de plataforma afecta a los 14 servicios | consumidores existentes cambian de comportamiento ante fallo (DLT en vez de descarte) | test en plataforma + regresión de servicios con consumidores |
| Orden de llegada aplicado/cobrado entre tópicos | aviso perdido | el aplicado sin preparación falla y se reintenta (backoff); agotado va a DLT (H3) |
| Stack local pesado (14 servicios) en el contenedor | recorrido H1.S3 no ejecutable | si falla por entorno: `BLOQUEADO` con evidencia; H1.S2.M2 cubre Kafka real + Postgres real |
