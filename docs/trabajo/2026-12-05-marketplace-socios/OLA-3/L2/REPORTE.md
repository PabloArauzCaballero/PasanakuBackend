# Reporte — MKT Ola 3 · L2: tiempo real, reanudación, Kong y push

> **AVANCE: 8 / 9 — 88,9 %.** (`plan_status.py`; las filas R* de las revisiones no entran en su conteo.) Cierre del lote tras el merge de #642: CI del head final y de `dev` sin rojos; suites re-corridas sobre `dev` en verde; contrato contra L1 real probado. H3.S2.M8 queda A MEDIAS por la traza distribuida (98.8.5); H3.S2.R9b sigue BLOQUEADA (`DECISION_REQUIRED`).


### Rojos de CI del head `b88e041` (clasificación con el log)

| Job | Causa | Clase | Qué se hizo |
|---|---|---|---|
| Los cinco corredores | `servicios:notificaciones:jacocoTestCoverageVerification`: «branches covered ratio is 0.80, expected 0.82». Reproducido localmente: 560/692 = 0,809; `ConsumidorDeMensajesDeChatKafka` (L2) tenía 13 de 28 ramas sin cubrir (validación del sobre y la carga) | PRODUCT/TEST de este PR | Prueba `ConsumidorDeMensajesDeChatLecturaTest` (correcto, límite, inválido): 569/692 = 0,8223. El piso no se tocó |
| Dependencias vulnerables (OSV-Scanner) | GHSA-3924-r96c-gp9w, `minimatch` 11.0.9 → 11.0.10 en `yarn.lock` (CVSS 3.7). `git diff origin/dev HEAD -- yarn.lock` vacío: el mismo rojo está en `dev` | EXTERNAL (dev) | Documentado, sin tapar: lo arregla otra sesión |

H3.S2.R9b: se **acepta por escrito** que `boleto_tiempo_real` crezca (una fila por conexión, hash + sesion_id, sin dato personal) hasta que Pablo decida conceder DELETE a `svc_conversaciones` (cambia permisos fuera del lote, regla 97.1).
- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mkt-ola3-L2-tiempo-real` (desde `origin/claude/marketplace-ola3-plan`, con `origin/dev` mergeado: #613, #621, #626, #627, #629)
- Sesiones: relevo 2 de un lote que perdió dos sesiones por límite de uso (07:23 y 14:36 UTC). Lo que no se había empujado se rehízo; M1 y M3 ya estaban en la rama.
- Peldaño de evidencia alcanzado (regla 30): **`VERIFIED` contra dobles declarados** para conversaciones (socket real, Kafka real, PostgreSQL real, Kong 3.9.1 real) y notificaciones (CU-80/CU-83 reales y semilla real). **No** llega a `REGRESSION_VERIFIED` contra L1 real, FCM/APNs reales ni la CI de GitHub: ver «No cubierto».

## Arreglos de la revisión R0 de #642 (veredicto FAIL sobre `8b950a651`)

Base: `origin/dev` (`f6a5b889f`) y `origin/claude/marketplace-ola3-plan` (#619, `a88524248`) mergeados sin conflictos;
`generar_ddl`, `catalogo_de_datos --escribir`, `inyectar_metadata`, `generar_gateway` y `generar_semillas` regenerados: 0 diff.
Kong: sin cambios (ni `generar_gateway.py` ni `kong*.yml`).

| ID | Hallazgo | Qué cambió | Antes → después | Evidencia |
|---|---|---|---|---|
| H3.S2.R1 | 1 · `permitAll()` fuera de la guardia | Ruta del socket abierta en `ConfiguracionDeSeguridad` + `modelo.RUTAS_PUBLICAS`; `SeguridadDelSocket` borrado | `CU153ArranqueDelSocketTest` 401 → 101+4401; `verificar_seguridad.py` 3b OK | [R1](evidencia/R0-arreglos-R1.txt) |
| H3.S2.R2 | 2 · token en la URL de APNs | Línea declarada en `salidas-sensibles-conocidas.txt` (clave `ruta\|URL\|token`, sin número de línea) | `testBarrido` rojo → verde | [R2](evidencia/R0-arreglos-R2.txt) |
| H3.S2.R3 | 3 · cliente lento 4500 | Cierre 1008 sobre la sesión original, no el decorador | prueba `clienteLentoCierra1008`: 4500 → 1008 | [R3–R8](evidencia/R0-arreglos-R3-R8.txt) |
| H3.S2.R4 | 4 · sin límite de marcos / 4429 | Cubo de fichas por socket (`marcos-por-segundo` 20, `rafaga-de-marcos` 40): `error AP-CU152-05` y al 3.er exceso en 10 s 4429; el límite de L1 suma; AP-RT-02 confirmado cuenta para 1008 | ráfagas: sin cierre → 4429; 3 ajenos: sin cierre → 1008; uso normal sin cierre | idem |
| H3.S2.R5 | 5 · revocación con socket abierto | 2 pruebas (enviar → 4401 y 0 filas; revalidación PT1S → 4401) | mutantes M5 y M6: vivos → muertos | idem |
| H3.S2.R6 | 6 · `escribiendo` S→C | prueba con miembro pasado a VENTAS → 0 `escribiendo` | mutante M9: vivo → muerto | idem |
| H3.S2.R7 | 7 · caída del acceso → 4403 | `AutorizacionEnVivo.consultar` distingue sin acceso / sin respuesta; caída: no entrega, sigue la conversación, tras `tolerancia-caida-acceso` (PT30S) 1011 | caída breve: hueco/desuscripción → [1, 2] sin hueco; caída persistente → 1011 | idem |
| H3.S2.R8 | 8 · binario 1003 | `handleBinaryMessage` → AP-RT-01 (cuenta para 1008) | 1003 → AP-RT-01 | idem |
| H3.S2.R9a | 9 · tope de boletos no atómico | `pg_advisory_xact_lock` por persona antes de contar | ronda 1 emitía 2 → 15 rondas con 1 | [R9](evidencia/R0-arreglos-R9.txt) |
| H3.S2.R9b | 9 · boletos sin purga | **No hecho**: falta DELETE para `svc_conversaciones` (cambio de esquema fuera del lote) | — | `DECISION_REQUIRED`, ver R9 |
| H3.S2.R10 | 10 · REPORTE con 100 % y CI roja | Primera línea con el avance calculado y el estado de la CI | — | este archivo |

Suites locales con todos los arreglos: conversaciones test 5/5, webTest 71/71, integrationTest 61/61 (49 previas + 12
nuevas); `./gradlew spotlessCheck testBarrido` (todos los módulos) BUILD SUCCESSFUL; `verificar_criterios`,
`verificar_seguridad`, `verificar_boveda`, `verificar_pruebas_web`, `generar_gateway --verificar`: EXIT=0. Notificaciones no
cambió código en esta ronda (solo la línea del barrido de plataforma): sus suites no se volvieron a correr.


| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| H3.S2.M1 | Boleto de 256 bits, un uso, 60 s; la base guarda solo el SHA-256; reusado, vencido o de sesión revocada → 4401 | `integrationTest --tests '*CU153Boleto*'` | PASS 8/8 · [evidencia](evidencia/H3.S2.M1.txt) (sesión anterior) y DoD final |
| H3.S2.M2 | Socket `aportaya.chat.v1`: `autenticar` en el primer marco, `ack`/`error`, lista blanca, ≤ 64 KB (1009), 4408, 1002, 1008, AP-RT-01/02/03, `escribiendo`, 4403 por miembro pasado a VENTAS | `integrationTest --tests '*CU153Socket*'` (StandardWebSocketClient real) | PASS 18/18 · [evidencia](evidencia/H3.S2.M2.txt) |
| H3.S2.M3 | Reanudación por versión y `listarEventosDeConversacion` (tope 500, 409 AP-CU153-02); corte a mitad de 100 → 100 aplicados, 0 perdidos, 0 duplicados | `integrationTest --tests '*CU153Reanudacion*'` | PASS 9/9 · [evidencia](evidencia/H3.S2.M3.txt) |
| H3.S2.M4 | Fan-out por Kafka con grupo `conversaciones-tiempo-real-<instancia>` desde el final: mensaje en la réplica A llega al socket en B; Kafka pausado → se guarda, la reanudación completa y al volver no se duplica | `integrationTest --tests '*CU153DosReplicas*'` (Kafka real) | PASS 3/3 · p95 = 1050–1123 ms · [evidencia](evidencia/H3.S2.M4.txt) |
| H3.S2.M5 | `marcarLectura` (REST y marco `leido`): `GREATEST` en la escritura, `ENTREGADO` siempre, `VISTO` solo sin visto apagado, feed + outbox en la misma transacción; fuera de rango → 422 AP-CU153-03 | `integrationTest --tests '*CU153Lectura*'` + `webTest` | PASS 8/8 y 15/15 · [evidencia](evidencia/H3.S2.M5.txt) |
| H3.S2.M6 | Kong: route exacta GET `/conversaciones/tiempo-real` sin `jwt`, `rate-limiting` 60/min por IP (redis), timeouts 75 s; humo contra Kong 3.9.1 real: 101 + `aportaya.chat.v1`, 4401 con boleto inválido, 429 por IP | `generar_gateway.py --verificar` + `test_generar_gateway.py` + humo | PASS 38/38 · [evidencia](evidencia/H3.S2.M6.txt) |
| H3.S2.M7 | Push: `ConsumidorDeMensajesDeChatKafka` → CU-80 por PUSH con `CHAT_MENSAJE_NUEVO` (semilla 31) → CU-83 → `ProveedorDePush`; duplicado (por `event_id` y por mensaje) → 1 push; silenciada → 0; token inválido → canal `NO_ALCANZABLE`, sin reintento infinito; proveedor caído → reintento con tope y cola muerta; FCM/APNs reales contra doble HTTP en 3 niveles | `integrationTest --tests '*chat*'` + `generar_semillas.py` ×2 | PASS 13/13 · [evidencia](evidencia/H3.S2.M7.txt) |
| H3.S2.M8 | DoD del lote: suites completas de los dos servicios, barrido, verificadores, seguridad, merge de dev — **reabierto: sale de Completado hasta ver la CI del head nuevo en verde** (H3.S2.R11) | ver «Evidencia» | Local PASS · [gradle](evidencia/H3.S2.M8-dod-gradle.txt) · [python](evidencia/H3.S2.M8-dod-python.txt) · [seguridad](evidencia/H3.S2.M8-seguridad.txt) |

## A medias

### H3.S2.M8 — DoD de cierre del lote
- **Qué anda:** CI remota del head final de #642 (`3da2246be`): 13 success, 5 skipped, 0 rojos; merge en `dev` (`89987256`): igual; `dev` actual (`056be92bd`): 22 success, 15 skipped, 0 rojos ([ci-remota](evidencia/H3.S2.M8-ci-remota.txt)). Re-corrida en esta sesión sobre `dev` + la prueba nueva: conversaciones `*CU153*` + contrato → 62 tests, 0 fallos, 0 omitidos; p95 entre réplicas 1048 ms (n=50); Kafka pausado → guardado=1, reanudación [1], 0 duplicados, publicado al volver; notificaciones push del chat 9/9 y 7/7 ([corridas](evidencia/H3.S2.M8-cierre-corridas.txt)). Seguridad 90.6 con salida en [seguridad](evidencia/H3.S2.M8-seguridad.txt).
- **Qué no anda / falta de evidencia:** la traza distribuida punta a punta con `correlationId` (98.8.5) no tiene salida: no hay collector de trazas en la sesión. Tampoco se re-corrió la suite completa de notificaciones (solo las pruebas del chat), ni 4429 por tope de sockets, ni FCM/APNs reales.
- **Qué falta exactamente:** (1) levantar un collector (o leer el log de las dos réplicas con `correlationId` impreso) y pegar la secuencia gateway → conversaciones → Kafka → notificaciones con el mismo id; (2) la suite completa de notificaciones en CI/local si se quiere el peldaño 6; (3) FCM/APNs reales: `DECISION_REQUIRED` (A4).
- **Dónde quedó:** rama `claude/cierre-ola3-l2` (desde `origin/dev`), compila, pruebas nuevas en verde.

## Cierre 2026-12-07 — qué cambió
Se agregó `servicios/conversaciones/src/test/.../chat/ContratoConL1RealResilienciaTest.java` (H3.S2.M9, solo prueba; sin cambio de código de producción). Nota de entorno: la sesión levantó Postgres 16 y aplicó `sql/aplicar.sql` (EXIT=0) para `generateJooq`; no se tocó esquema ni semillas, por lo que no hay deriva que verificar. Un `gradlew.bat` con fin de línea modificado por el entorno quedó en un `git stash` local, sin comprometerse.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| Socket/lectura de punta a punta contra los beans reales de L1 | L1 ya está en `dev`; el contrato de eventos sí se probó contra L1 real (H3.S2.M9), pero `CU153Socket*` sigue usando `DoblesDeL1` | Volver a correr `CU153*` con los beans reales (los dobles salen del contexto) |
| FCM/APNs reales | `DECISION_REQUIRED` (A4) | Pablo: proyecto de Firebase y/o clave APNs; encender `aportaya.notificaciones.push.habilitado` con las variables de entorno (ver `ConfiguracionDePush`) |
| Alta de tokens de dispositivo (`canal_vinculado` tipo PUSH) | Brecha: no hay contrato | Orquestadora: definir quién registra el token (identidad o notificaciones) y su endpoint |

## Evidencia

Índice de `evidencia/` (salidas literales): `H3.S2.M1.txt`, `H3.S2.M2.txt`, `H3.S2.M3.txt`, `H3.S2.M4.txt`, `H3.S2.M5.txt`, `H3.S2.M6.txt` (+ `humo_ws.py`), `H3.S2.M7.txt`, `H3.S2.M8-dod-gradle.txt`, `H3.S2.M8-dod-python.txt`, `H3.S2.M8-seguridad.txt`.

```text
$ ./gradlew --continue …conversaciones/notificaciones: spotlessApply testBarrido test webTest integrationTest --no-daemon -i
    LATENCIA_ENTRE_REPLICAS n=50 p50=1053ms p95=1123ms max=3067ms
    KAFKA_CAIDO guardado=1 reanudacion_aplico=[1] duplicados_aplicados=0 publicado_al_volver=true
BUILD SUCCESSFUL in 3m 42s
conversaciones testBarrido 2/2 · test 5/5 · webTest 71/71 · integrationTest 49/49 (0 fallas, 0 skip)
notificaciones testBarrido 2/2 · test 89/89 · webTest 47/47 · integrationTest 153/153 (0 fallas, 0 skip)
# Post-merge de dev: conversaciones igual (p95=1113ms); notificaciones 4 rojos intermitentes del push → causa demostrada
# (carrera con DespachoDeLaCola de otro contexto sobre la cola compartida), fix del reloj, 2 corridas completas 153/153.

$ python3 scripts/verificar_criterios.py
Sin divergencias entre la boveda y el codigo.
$ python3 scripts/generar_gateway.py --verificar && python3 scripts/test_generar_gateway.py
Ran 38 tests … OK
$ python3 scripts/generar_ddl.py && git diff --exit-code -- sql/      → EXIT=0
$ psql -f aplicar.sql → EXIT=0 · sembrar.sql ×2 → EXIT=0, conteos 1/2/2 iguales (la 2.a no inserta)
$ python3 scripts/verificar_pruebas_web.py → "La capa web esta cubierta segun ADR-043." EXIT=0
$ python3 scripts/listar_topicos.py → EXIT=0
```

### Regla 98.8 — cambio que cruza servicios

1. **Saltos.** (a) App → Kong → `conversaciones` `POST /conversaciones/tiempo-real/boletos` (JWT) → boleto. (b) App → Kong (route exacta, sin `jwt`, límite por IP) → `conversaciones` socket; `autenticar` canjea el boleto. (c) `enviar` → `EnvioDeMensajes` (L1) guarda mensaje + `evento_conversacion` + outbox `evento_publicado` y `mensaje_recibido` en una transacción. (d) Relevo del outbox → Kafka `aportaya.conversaciones.evento_publicado` → cada réplica de conversaciones (grupo propio) → sockets locales, que leen el evento del feed con la autorización de su persona. (e) Kafka `aportaya.conversaciones.mensaje_recibido` → `notificaciones` → CU-80 (PUSH) → CU-83 → `ProveedorDePush`.
2. **Contrato.** Actualizado el 2026-12-07 (L1 ya está en `dev`): `ContratoConL1RealResilienciaTest` (3/3) toma las cargas que escribe el productor REAL (`CU152EnviarMensaje` → `EventosDelChat`, PostgreSQL real), las valida contra `contratos/esquemas-eventos/conversaciones.{evento_publicado,mensaje_recibido}.json` (requeridos, sin propiedades de más, tipos string) y alimenta con ellas al consumidor real del fan-out (`alRecibir`); límite: `version` viaja como cadena; inválido: carga ilegible, sin conversación o nula → rechazada. Del lado de notificaciones, `ConsumidorDeMensajesDeChatLecturaTest` lee la v1 con UUID en texto (compatible con lo que emite L1: lista de UUID en texto) pero **no** se capturó una fixtura del productor real para notificaciones. Salida: [cierre-corridas](evidencia/H3.S2.M8-cierre-corridas.txt).
3. **Duplicado.** Socket: el mismo `idCliente` dos veces → `ack repetido:true` y 1 fila; la misma versión por Kafka y por el camino corto → 0 repetidos (dedupe por versión). Push: el mismo `event_id` dos veces → 1 push; el mismo mensaje con otro `event_id` → 1 push.
4. **Caída del dependido** (de verdad, no mock): Kafka **pausado** (`docker pause`) → el envío se guarda, la otra réplica completa al reanudar, al despausar el relevo publica y no se duplica. Proveedor push caído (doble en nivel «no disponible») → CU-83 reintenta y para en el tope (cola muerta, 3 intentos). `AccesoAConversaciones` caído → el socket falla cerrado (AP-RT-02, nada se guarda). L1 ausente del contexto → boleto inválido sigue en 4401 y uno válido cierra 1011.
5. **Traza.** El consumidor del fan-out pone el `correlation_id` del sobre en el MDC; el push usa el `correlation_id` del sobre como traza de CU-80. **No** se recogió una traza distribuida punta a punta (no hay collector en la sesión) → No cubierto.
6. **Inconsistencia y duración.** Con Kafka caído: el mensaje está guardado y el feed lo tiene; los sockets de OTRAS réplicas no lo reciben en vivo hasta que vuelve Kafka y el relevo reintenta (backoff 1 s … tope 5 min). Un cliente que reconecta lo recibe ya por `reanudar`. El push sale recién cuando Kafka vuelve. Los sockets de la MISMA réplica lo reciben en el acto (camino corto tras el `ack`).

### Seguridad — regla 90.6

| Amenaza | Control (archivo) | Prueba | Resultado |
|---|---|---|---|
| JWT o boleto en URL o logs | Boleto en el primer marco, nunca en URL/cabecera (`Marcos.java`, `RutaDelSocket.java`); `BoletoEmitido.toString` enmascarado; solo SHA-256 en base | `CU153BoletoTest` (hash), grep de logs | 0 JWT, 0 boletos, 0 tokens, 0 textos en los logs de la corrida DoD ([seguridad](evidencia/H3.S2.M8-seguridad.txt)) |
| Handshake sin JWT abre una puerta | Ruta exacta abierta en la guardia central `ConfiguracionDeSeguridad` (R0 #642 h.1; antes `SeguridadDelSocket`); Kong route exacta solo GET; sin boleto válido → 4401/4408 sin entregar nada | `CU153ArranqueDelSocketTest`, humo Kong (POST al mismo camino y `/boletos` sin token → 401) | PASS |
| BOLA por marco o por evento (R0 H-7) | `AutorizacionEnVivo` en cada marco y cada evento; falla cerrado | AP-RT-02 en ajena/inexistente; miembro a VENTAS → 0 eventos y 4403 | PASS |
| Reuso / carrera del boleto | Precondición en el `UPDATE` (un uso) | `Concurrencia: dos conexiones con el mismo boleto…` | PASS |
| Inundación | Kong 60/min por IP; 20 boletos/min por persona; 10 sockets por persona por réplica (4429); 3 marcos inválidos/10 s → 1008; cola por socket acotada → 1008 | humo 429; pruebas de 1008 y 429 de boletos | PASS (4429 por sockets sin prueba dedicada) |
| Contenido en el push (C4) | Plantilla y texto fijos sin variables; `AvisoPush` solo con `envioId` y `ruta` | `llegaElPush` comprueba título, cuerpo y claves de datos | PASS |
| Credenciales FCM/APNs | Solo por entorno, sin default; con la bandera encendida y sin ellas no arranca (`getRequiredProperty`) | — | No ejercitado con la bandera encendida → No cubierto |

Riesgo residual: FCM no deduplica por clave (se usa `collapse_key`/`apns-collapse-id`: un reintento reemplaza en el dispositivo, no suma); `CSWSH` no aplica porque no hay credencial ambiental, pero el origen no se restringe (la app móvil no manda `Origin`).

## No cubierto

- **Todo lo del socket y la lectura contra L1 REAL**: se probó con `DoblesDeL1` (tres niveles: guardado/repetido; bloqueada/429; ajena/dependencia caída). `VistaDelEvento` arma el mensaje base: adjuntos, reacciones y «borrado para mí» los da la lectura REST de L1.
- **FCM y APNs reales** (A4): solo contra doble HTTP local (200 / 404-410-400 / 503-timeout), con la firma del JWT verificada con la clave pública generada en la prueba.
- **Origen de los tokens de dispositivo**: no hay contrato de alta del token PUSH; la prueba los inserta en `canal_vinculado` (sintéticos).
- `escribiendo` entre réplicas distintas: solo se difunde dentro de la réplica (no hay tópico efímero).
- Ping cada 25 s / dos ping sin pong → 1001 y revalidación cada 5 min: con los tiempos de producción no se ejercitaron.
- 4429 por tope de sockets por persona: sin prueba dedicada.
- Prueba de contrato consumer-driven con los esquemas de eventos (L1 los genera) y traza distribuida recogida.
- CI de GitHub del PR: ver comentario del PR (se reporta allí).

## Desvíos del plan

- **Transacción en `consumo/`** (`ConsumidorDeMensajesDeChatKafka` con `TransactionTemplate`): `aplicacion/` de notificaciones está fuera del lote; el trabajo lo hace `CU80DespacharNotificacion.despacharEn`, pensado para «el consumidor ya abrió la transacción».
- **`EnrutadorDePush` `@Primary`** envuelve a `MensajeriaSimulada` para no tocar `infraestructura/simulado/` (fuera del lote); el push sale con texto fijo porque CU-83 no le pasa la plantilla renderizada al adaptador.
- **Orden del handshake** (`ConfiguracionDelSocket`, `HIGHEST_PRECEDENCE`): bug encontrado por el humo contra Kong real (`GET /conversaciones/{id}` de L1 se quedaba con el upgrade → 401).
- **Pruebas renombradas** para `verificar_criterios.py` (que corre el CI): los 4 gherkin de CU-153 con su prueba exacta, el resto con prefijo admitido; las del push pasaron a `*ResilienciaTest` (no son criterios de CU-80). `autenticaConBoleto` se fusionó en la prueba del gherkin del boleto (la primera conexión verifica subprotocolo y `listo`): no se debilitó ninguna aserción.
- **`CU153SocketTest` partido** (`BaseDeSocket` + `CU153SocketEnvioTest`) y **`LatidosDelSocket` extraído** por el barrido de 300 líneas; constantes `LIMITE_*` pasadas a configuración por `sin-umbral-literal`.
- **Rojo intermitente del push** (`PushDelChatResilienciaTest`, 4/7 solo en la suite completa): TEST_BUG de aislamiento, demostrado con el diagnóstico de la prueba y el log (`DespachoDeLaCola` de otro contexto de Spring despachando la misma cola compartida). Fix: reloj de la prueba un año adelante; dos corridas completas seguidas en verde. No se agregaron reintentos ni se subieron tiempos.
- **Merge de `dev` (#613)**: los generados en conflicto se tomaron de dev y se regeneraron con su generador; la semilla 27 salió de dev, la 31 queda.

## CI del PR #642 (head `cb396f7f9`) y lo que quedaba bloqueado (resuelto en los arreglos R0: H3.S2.R1 y R2)

Corregido en este lote: SQL de literales concatenados → bloques de texto (`verificar_seguridad.py` 3); literales que parecían
secretos en pruebas (clave EFÍMERA sin cabecera PEM, token sintético renombrado); `claveIdempotencia` fuera de los logs de los
proveedores push; comentario entre `@Permiso` y la firma que rompía `generar_postman.py`.

**BLOQUEADO, fuera del lote (archivos de plataforma):**
1. `verificar_seguridad.py` 3b: `permitAll()` fuera de la guardia central (`SeguridadDelSocket`). ADR-071 exige el handshake sin
   JWT; la guardia central solo abre `@Publico` de controladores y el contrato está congelado. Destraba: la orquestadora/plataforma
   (enseñarle a `ConfiguracionDeSeguridad`/`LoQueEstaAbierto` las rutas de socket declaradas, o declararla en el gate).
2. `SalidasSensiblesBarridoTest`: `ProveedorDePushApns:68 URL «token»` — APNs exige el token en `/3/device/{token}` (TLS a Apple).
   Destraba: declararlo en `plataforma/comun-pruebas/src/test/resources/seguridad/salidas-sensibles-conocidas.txt` (dueño plataforma).
No se disfrazó ninguno de los dos para pasar el gate.

## Riesgos residuales

- Latencia entre réplicas p95 ≈ 1,1 s: la domina el intervalo del relevo del outbox (PT1S). Ni ADR-071 ni el plan fijan objetivo: está medida, no evaluada.
- Sin L1 en `dev`, el socket desplegado cierra 1011 al autenticar (falla cerrado a propósito).
- `canal_vinculado` NO_ALCANZABLE no tiene camino de vuelta a ACTIVO desde este lote (depende del alta de tokens).

## Decisiones y ambigüedades

| # | Decisión / supuesto | A quién confirmar |
|---|---|---|
| L2-A1 | `CHAT_MENSAJE_NUEVO` categoría SOPORTE, no obligatorio, prioridad NORMAL (el CHECK no admite MEDIA), canales IN_APP,PUSH | Pablo |
| L2-A2 | Cada push del chat deja su fila en la bandeja (D-15) | Pablo |
| L2-A3 | FCM HTTP v1 para Android e iOS; APNs directo como alternativa por configuración | Pablo (A4) |
| L2-A4 | Feed fuera de ventana por `ocurrido_en`, sin borrar; `TrabajoDeBoletosYFeed` no se crea | Orquestadora |
| L2-A5 | Límite de upgrades en Kong: 60/min por IP (redis, fault_tolerant false), timeouts del servicio conversaciones 75 s | Orquestadora |
| L2-A6 | Texto fijo del push («Tenés una novedad en la app.») hasta que CU-83 pase el contenido renderizado al adaptador | Dueño de CU-83 |
| L2-A7 | Ampliación de alcance para cerrar los hallazgos 1 y 2 de R0: `ConfiguracionDeSeguridad.java`, `scripts/modelo.py` (`RUTAS_PUBLICAS`) y `salidas-sensibles-conocidas.txt`, fuera de «archivos L2». No se tocó la lógica de ningún gate ni `scripts/ci/` | Orquestadora / Pablo |
| L2-A8 | El exceso de marcos responde `error AP-CU152-05` (código existente de «límite de envío») en vez de un código nuevo, para no versionar el contrato congelado; valores por omisión 20 marcos/s, ráfaga 40, tolerancia a la caída del acceso PT30S (técnicos, no regulatorios) | Orquestadora (dueña de `tiempo-real-v1.md`) |
| L2-A9 | Purga de `boleto_tiempo_real` (R0 h.9): requiere conceder DELETE a `svc_conversaciones` sobre esa tabla y crear `TrabajoDeBoletosYFeed` con lote acotado | Pablo / orquestadora (`DECISION_REQUIRED`) |

## Arreglo de la revisión R1 de #642 (veredicto FAIL sobre `acbd0db9f`)

**Causa (TEST_BUG, reproducida por la sesión previa y confirmada aquí por las 10 corridas):** el reloj fijo de la prueba conserva nanosegundos; Postgres guarda microsegundos, así que `disponible_en` quedaba 1 µs después del `ahora` del lote y el envío no se veía disponible.
**Arreglo:** `truncatedTo(ChronoUnit.MICROS)` en `BaseDePushDelChat.RelojMovible` (inicio y `adelantar`) y en las cinco lecturas de `reloj.ahora()` de `CU80DespacharNotificacion`. Sin tocar timeouts ni reintentos.

| Paso | Resultado | Evidencia |
|---|---|---|
| 10 corridas de `*PushDelChatResilienciaTest --rerun` | 10 × exit 0; XML: 7 tests, 0 fallos, 0 omitidos | [R1-1-diez-corridas.txt](evidencia/R1-1-diez-corridas.txt) |
| Merge `origin/dev` | conflicto solo en semillas (`manifiesto.json`, `sembrar.sql`); conservadas 27, 28 y 31 | commit de merge |
| Generadores (`generar_ddl`, `generar_semillas`, `generar_catalogo_operaciones`, `generar_postman`, `generar_gateway`, `inyectar_metadata`, `catalogo_de_datos --escribir`) | segunda pasada sin diff | [merge-generadores.txt](evidencia/merge-generadores.txt) |
| `verificar_boveda`, `verificar_seguridad`, `generar_gateway --verificar`, `generar_compose --coolify`, `test_generar_gateway` | TODO OK · TODO OK (12 avisos) · exit 0 · exit 0 · 38 tests OK | [merge-verificadores.txt](evidencia/merge-verificadores.txt) |
| Gradle notificaciones (`check test webTest integrationTest testBarrido --rerun-tasks`) | BUILD SUCCESSFUL · test 93 · webTest 47 · integrationTest 153 · testBarrido 2 · 0 fallos, 0 omitidos | [gradle-notificaciones.txt](evidencia/gradle-notificaciones.txt) |
| Gradle conversaciones (ídem) | BUILD SUCCESSFUL · test 5 · webTest 71 · integrationTest 61 · testBarrido 2 · 0 fallos, 0 omitidos | [gradle-conversaciones.txt](evidencia/gradle-conversaciones.txt) |

**No cubierto:** CI remota del head nuevo (pendiente); prueba contra proveedor real FCM/APNs (doble declarado); intermitencia bajo carga distinta de la de esta máquina (10 corridas no prueban ausencia de otra carrera).
**Peldaño:** TESTED para el arreglo (10 corridas dirigidas verdes + suites de módulo); no se declara cerrado hasta la CI.
