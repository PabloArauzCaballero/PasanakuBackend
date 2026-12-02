> **AVANCE: 12 / 13 — 92,3 %.** (H1.S1.M4 A MEDIAS por un defecto de `grupos`; el ciclo real se corta en la apertura del periodo y en la verificación pública del sorteo).

# Reporte — EJEC5 · M-03 S2: recorrido de punta a punta del ciclo central del MVP

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec5-punta-a-punta` (desde `dev` `da44e755`)
- Peldaño de evidencia (regla 30), por área:
  - Stack local real (guion `despliegue/ensayos/ciclo_central_stack.sh`): **RUNS** — levanta desde cero 16/16 healthy, re-verificado tras el último cambio.
  - Recorrido (`scripts/ciclo_central_recorrido.py`): **VERIFIED_FUNCTIONAL** del camino real por NGINX → gateway → servicios → Postgres/Kafka,
    con persistencia comprobada en base. **No** `REGRESSION_VERIFIED`: no corre en CI y dos tramos van contra doble declarado.
- Un solo comando, sobre el stack arriba: `python3 scripts/ciclo_central_recorrido.py` (sale 1 mientras haya un paso que no sea PASS).

## Hasta dónde llega el ciclo real hoy (tabla paso → veredicto)

Corrida final [recorrido-20261202-002712.txt](./evidencia/recorrido-20261202-002712.txt); la anterior
[recorrido-20261202-002648.txt](./evidencia/recorrido-20261202-002648.txt) da la **misma tabla** ([diff-tablas.txt](./evidencia/diff-tablas.txt)).

| Paso | Qué | Veredicto | Evidencia (resumen literal) |
|---|---|---|---|
| P1 | Alta CU-01 (OTP de correo) + 5 fotos + KYC aprobado por OFICIAL_CUMPLIMIENTO (`/identidad/verificaciones/{id}/decision`) | **PASS** | alta 202 → `APROBADA`, usuario `BASICO/ACTIVO`; inválidos: aprobar sin fotos **422 AP-CU01-09**, decide una participante **403 AP-SEG-01** |
| P2 | Habilitación de organizador (contrato Aprendiz + rol) y `POST /grupos` CU-20 | **PASS** | grupo 202 → `ABIERTO_A_INSCRIPCION` (saga grupo_creado → tarifas por Kafka); inválido `cupos: 2` **400 AP-VAL-01** |
| P3 | Enlace del grupo, solicitudes, aceptación y firma CU-68/69 hasta ≥75 % | **PASS** | 3/4 cupos OCUPADO; inválido iniciar con 2/4 **422 AP-CU69-16** `{minimoRequerido: 3, ocupados: 2}` |
| P4a | `POST /grupos/{id}/inicio` + re-aceptación del reglamento N+1 | **PASS** | `CONFORMADO` 3 cupos / 3 periodos; inválido sortear antes de la 1.ª cuota **422 AP-CU60-11** |
| P5·apertura | Generar obligaciones del periodo 1 tal como queda | **FAIL — PRODUCT_BUG** | el periodo queda `PROGRAMADO`; **422 AP-CU21-04** «Solo un periodo ABIERTO genera obligaciones». Ningún servicio, trabajo ni regla del esquema lo pasa a `ABIERTO`. **Aquí se corta el ciclo real.** |
| P5 | Aportes CU-21 `POST /aportes/obligaciones/{id}/pagos` con `Idempotency-Key` de los 3 cupos + duplicado + aviso `QR_INTEROP` + mayor | **PASS contra doble** (apertura del periodo) | 3/3 `PAGADO`; duplicado mismo `pagoId` `esNuevo:false`, 1 fila; 3 asientos que cuadran; avisos `QR_INTEROP` PROCESADO×3, DUPLICADO, orden desconocida **422 AP-CU100-11**; inválidos: canal `QR_INTEROPERABLE` **422 AP-CU21-10**, sin clave **400** |
| P4b | Sorteo CU-60: compromiso + revelación — **mecanismo a reemplazar (regla nueva: orden por calificación crediticia)** | **PASS** | compromiso 201, revelación `verificado:true`, 3 turnos, segunda revelación idéntica; inválido sorteo inexistente **422 AP-CU60-02** |
| P4b·verificación pública | `GET /publico/sorteos/{id}/verificacion` (CU-61) | **FAIL — PRODUCT_BUG** | 200 `verifica:false`, `metodo: NO_DISPONIBLE`: transparencia no obtiene el paquete porque `GET /grupos/sorteos/{id}/paquete` → **422 AP-DOM-01** |
| P6·cuenta | CU-18 cuenta de destino registrada y verificada | **PASS** | registro 201 `PENDIENTE`, verificación 200 `VERIFICADA`, `disponible:false` (enfriamiento 24 h); inválido cuenta a nombre de otra persona **422 AP-CU18-01** |
| P6 | CU-22 pozo completo → autorización → ejecución; CU-28 `POST /desembolsos` | **PASS contra doble** (tiempo del enfriamiento) | fondeo 201 `FONDEADO` pozo 300.00 = confirmado 300.00; reintento misma clave mismo `entregaId` `esNuevo:false`; autoriza RESPONSABLE_RIESGOS 200 (TESORERIA **403**, beneficiario fondea **403**); ejecución **410 AP-CU22-11** (retirada en el contrato); desembolso 201 `ENVIADA_A_PROVEEDOR`, duplicado mismo `ordenId` `esNueva:false`, segunda orden **409 R-DES-01**, cuenta en enfriamiento **422 AP-CU28-02**, `saldoRetenido:false` **422 AP-CU28-04** |
| P6·acreditación | Orden → `ACREDITADA`, entrega `ENTREGADA`, asiento `ENTREGA` | **BLOCKED** (por diseño, no es bug) | la única vía es el webhook firmado del proveedor de desembolsos (F3.L2.M02), que no existe; la respuesta manual está retirada **410 AP-CU28-08** |
| Cuadre | Mayor balanceado y cobrado = pozo | **PASS** | 0 asientos descuadrados en todo el mayor; cobrado en 2.1.02 del periodo 1 = **300.00** = pozo de entregas **300.00** |

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H0.S1.M1 | Postgres, PgBouncer, Redis, Kafka healthy | `bash despliegue/ensayos/ciclo_central_stack.sh --sin-build` | PASS, [stack-arranque.txt](./evidencia/stack-arranque.txt) |
| H0.S1.M2 | `aplicar.sql` + `sembrar.sql` + `sembrar_dev.sql` dos veces, rc 0 (idempotentes); 463 tablas | ídem | PASS, «sql vuelta 2 … rc=0» |
| H0.S1.M3 | 15 jars + gateway (`./gradlew bootJar`, rc 0) y 16 imágenes `aportaya/<svc>:local` | ídem (build hecho antes con `bootJar`) | PASS, «imagenes: 16» |
| H0.S1.M4 | 15 servicios + gateway healthy, NGINX 200, con tópicos y cuentas de servicio | ídem, desde `--bajar` | PASS, «servicios healthy: 16/16», «nginx /nginx-vivo -> 200» |
| H1.S1.M1 | P1 alta + KYC | `python3 scripts/ciclo_central_recorrido.py` | PASS |
| H1.S1.M2 | P2 organizador + grupo | ídem | PASS |
| H1.S1.M3 | P3 ≥75 % | ídem | PASS |
| H1.S1.M5 | P5 aportes + duplicado + mayor | ídem | PASS contra doble de apertura de periodo |
| H1.S1.M6 | P6 cuenta, fondeo, autorización, desembolso | ídem | PASS contra doble de tiempo del enfriamiento |
| H1.S1.M7 | Dos corridas con la misma tabla | `diff` de las tablas | PASS, [diff-tablas.txt](./evidencia/diff-tablas.txt) «TABLAS IDENTICAS» |
| H2.S1.M2 | Rama publicada (y aviso a la orquestadora con send_message) | `git ls-remote origin claude/mvp-ejec5-punta-a-punta` | PASS «7086e060… refs/heads/claude/mvp-ejec5-punta-a-punta» |
| H2.S1.M1 | Este reporte | `python3 .claude/hooks/report_gate.py --self-test` | PASS «report_gate self-test: 14 PASS, 0 FAIL» |

## A medias

### H1.S1.M4 — P4 inicio + sorteo CU-60
- Qué anda: inicio con ≥75 % (achica a 3 cupos, versión N+1 del reglamento re-aceptada por los tres), compromiso 201, revelación
  `verificado:true` con 3 turnos, revelación repetida idéntica; rechazos `AP-CU60-11` y `AP-CU60-02` (P4a y P4b PASS).
- Qué no anda: la verificación pública CU-61. `GET /grupos/sorteos/{id}/paquete` responde 422 `AP-DOM-01` «conContexto exige una
  transaccion abierta: SET LOCAL fuera de una transaccion no fija nada», así que transparencia contesta `verifica:false`.
- Qué falta exactamente: que el dueño de `grupos` corrija ese endpoint (abrir la transacción antes de `conContexto`) y re-correr el
  recorrido; el paso pasa a PASS solo si `verifica:true` y `ordenCoincide:true`.
- Dónde quedó: `scripts/ciclo_central_recorrido.py` (`paso4b_sorteo`), rama `claude/mvp-ejec5-punta-a-punta`; el guion corre y lo
  reporta como `P4b·verificacion publica | FAIL`.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| Apertura de periodos (bug 1) | BLOQUEADO para el ciclo real | dueño de `grupos`/`aportes`: un reloj que pase `PROGRAMADO → ABIERTO` |
| Acreditación del desembolso | BLOQUEADO por diseño (P-14, F3.L2.M02) | proveedor de desembolsos contratado + webhook firmado |

## Bugs y hallazgos de backend (clasificados, regla 80.4; NO corregidos: fuera de alcance)

| # | Clase | Hallazgo | Reproducción exacta |
|---|---|---|---|
| B1 | `PRODUCT_BUG` | **Nadie abre un periodo.** Tras `POST /grupos/{id}/inicio` los periodos quedan `PROGRAMADO` y no hay servicio, trabajo programado ni regla del esquema que los pase a `ABIERTO` (búsqueda en `servicios/**/*.java` y `sql/40_reglas`: ninguna escritura de `grupos.periodo.estado = 'ABIERTO'`). Sin eso `aportes` no genera obligaciones y el ciclo no tiene aporte, sorteo ni entrega. El carril G ya lo esquivaba por SQL (`despliegue/ensayos/integracion/mundo.py:160`). | Con un grupo `CONFORMADO`: `POST /api/v1/aportes/periodos/{periodo1}/obligaciones` (ADMIN_PLATAFORMA, `Idempotency-Key`) → `422 {"codigo":"AP-CU21-04","mensaje":"Solo un periodo ABIERTO genera obligaciones: este esta PROGRAMADO."}` · X-Request-Id `f1ae89da-3fb7-48ed-a5f5-8706b4ab8f63` |
| B2 | `PRODUCT_BUG` | **La verificación pública del sorteo nunca verifica.** `GET /grupos/sorteos/{sorteoId}/paquete` responde 422 `AP-DOM-01` y además expone un mensaje interno al cliente («conContexto exige una transaccion abierta…», regla 90.1.13). | `GET /api/v1/grupos/sorteos/{sorteoId}/paquete` (organizador, sorteo revelado) → `422 {"codigo":"AP-DOM-01","mensaje":"conContexto exige una transaccion abierta: SET LOCAL fuera de una transaccion no fija nada"}`; consecuencia: `GET /api/v1/publico/sorteos/{sorteoId}/verificacion` → `200 {"verifica":false,…,"metodo":"NO_DISPONIBLE"}` · X-Request-Id `cd548d17-0005-4674-8bf8-89ceaf7aae04` |
| B3 | `PRODUCT_BUG` (seguridad/dinero, a confirmar con el dueño) | **CU-28 cree el `saldoRetenido` del cliente.** `DesembolsosController.java:104` pasa el booleano del cuerpo y `CU28EmitirDesembolso.java:117` solo lo mira; no se comprueba ninguna retención en el servidor (regla 90.1.7 «prohibido confiar en campos calculados en el frontend», 91.3). | `POST /api/v1/desembolsos` (TESORERIA) con `"saldoRetenido": true` → 201; con `false` → 422 `AP-CU28-04`. Nada en el servidor distingue un pozo retenido de uno que no. |
| B4 | `PRODUCT_BUG` (menor) | Mensaje de `R-DES-01` con codificación rota: «idempotencia **Ãºnica**» (UTF-8 doblemente codificado). | Segunda orden viva para la misma entrega → `409 {"codigo":"R-DES-01","mensaje":"… con clave de idempotencia Ãºnica."}` |
| O1 | Observación (`DECISION_REQUIRED`) | La orden de desembolso queda `ENVIADA_A_PROVEEDOR` contra `ACH_INTERBANCARIA`, que `GET /pagos/proveedores` informa `activo:false`. | ver P6 en la evidencia |
| O2 | `DATA` | Los TOTP sembrados de los operadores de dev (incl. `USR000091`, el backoffice que nombra el pedido) son `enc:v1:demo-…`: ningún operador sembrado puede iniciar sesión (identidad pide factor y el código por correo vive solo en memoria). | `POST /api/v1/sesiones` con `+59171000091` → `422 AP-CU04-03` |
| O3 | Observación | `aceptaContratos` del alta acepta cualquier UUID: el recorrido manda uno aleatorio y el alta responde 202 (`CU01RegistrarUsuario.java:150` solo exige que la lista no esté vacía). | ver P1 en la evidencia |
| O4 | `ENVIRONMENT` (repo) | Sin los tópicos de Kafka el lector de revocaciones deja **todo** token en 401 (fail-closed) hasta que existe `aportaya.identidad.revocacion`; `base.yml` no los crea. El guion nuevo corre `despliegue/host/crear-topicos.sh` antes de los servicios. | primera corrida: `POST /identidad/verificaciones/{id}/decision` con token válido → 401 |

## Dinero (regla 91.6)

1. **Asientos generados** (P5, corrida final; consulta en `mayor_desde()` del guion):
   ```text
   29 | PAGO | Aporte cobrado, pago 5e86122c-c957-47d9-93c0-527ea8675fc8 | 100.00 | 100.00 | CUADRA
   30 | PAGO | Aporte cobrado, pago 2aaf7648-efd1-4ee4-8ea8-6dcf4e129eb6 | 100.00 | 100.00 | CUADRA
   31 | PAGO | Aporte cobrado, pago df9357cf-833c-49ab-88d3-c8a6239a5210 | 100.00 | 100.00 | CUADRA
     asiento 29: 2.1.01 Dinero electrónico por pagar — usuarios  debe 100.00 haber   0.00 BOB
     asiento 29: 2.1.02 Dinero electrónico por pagar — grupos    debe   0.00 haber 100.00 BOB
     (30 y 31 con las mismas dos lineas)
   total del tramo: Σdebe=300.00 Σhaber=300.00
   ```
   P6 (fondeo, autorización, orden): **ningún asiento** (`Σdebe=0 Σhaber=0`): el asiento `ENTREGA` nace al acreditarse, que hoy no ocurre (P6·acreditación).
2. **Idempotencia ejecutada:** mismo aporte con la misma `Idempotency-Key` → `200`, mismo `pagoId`, `esNuevo:false`, `aportes.pago` con
   **1** fila; mismo aviso `QR_INTEROP` → `DUPLICADO`; mismo fondeo → mismo `entregaId` `esNuevo:false`; misma orden de desembolso →
   mismo `ordenId` `esNueva:false`; generar obligaciones otra vez → `creadas: 0`, mismo calendario.
3. **Cuadre** (consultas pegadas en la evidencia, sección «Cuadre del mayor»):
   ```sql
   SELECT count(*) FROM (SELECT a.id FROM nucleo_financiero.asiento_contable a JOIN nucleo_financiero.movimiento_contable m
     ON m.asiento_id = a.id GROUP BY a.id HAVING sum(m.debe) <> sum(m.haber)) x;            -- 0
   SELECT coalesce(sum(m.haber),0) FROM … asiento PAGO … cuenta '2.1.02' … grupo y periodo 1;   -- 300.00 = pozo 300.00
   ```
   El cruce pago↔asiento se hace por la glosa `'Aporte cobrado, pago ' || pago.id` (el `origen_id` del asiento no es el `pagoId`).
4. **Reversa:** **no ejercitada** (ver No cubierto).
5. **Redondeo:** no aplica en este recorrido: 3 × 100.00 BOB, sin divisiones ni comisiones (cotización de recarga `gratuita:true`).

## Microservicios (regla 98.8)

1. **Saltos ejercitados:** NGINX → gateway → {identidad, organizador, grupos, aportes, nucleo-financiero, entregas, transparencia};
   grupos → tarifas por Kafka (`grupo_creado` → `tarifa_congelada` → `ABIERTO_A_INSCRIPCION`); identidad → organizador (firma del
   contrato); aportes → grupos (calendario del periodo); aportes → nucleo-financiero (asiento del aporte); entregas → aportes (recaudo
   del pozo); transparencia → grupos (paquete del sorteo: **falla**, B2).
2. **Prueba de contrato:** no hay pruebas de contrato nuevas; se verificó cada ruta y cuerpo contra el OpenAPI del servicio.
3. **Duplicado:** ver Dinero §2.
4. **Caída del dependido:** **no ejercitada**.
5. **Traza:** cada pedido lleva `X-Request-Id` (impreso en la evidencia); no se reconstruyó la traza distribuida en un colector (sin `otel-collector`).
6. **Qué queda inconsistente si falla en el medio:** no ejercitado.

## Evidencia
- [stack-arranque.txt](./evidencia/stack-arranque.txt) — `--bajar` + `ciclo_central_stack.sh --sin-build` desde cero:
  ```text
  [ciclo 00:22:42] kafka: faltan 274 topicos
  [cuentas] creadas: 4 · completadas: 0
  [ciclo 00:26:34] servicios healthy: 16/16
  [ciclo 00:26:34] nginx /nginx-vivo -> 200
  ```
- [recorrido-20261202-002648.txt](./evidencia/recorrido-20261202-002648.txt) y [recorrido-20261202-002712.txt](./evidencia/recorrido-20261202-002712.txt)
  — cada pedido con método, ruta, `X-Request-Id`, `Idempotency-Key`, cuerpo y respuesta **enmascarados** (teléfono, nombre, correo,
  documento, cuenta, tokens, código del enlace y OTP). Barrido posterior: 0 coincidencias de teléfono, correo, nombre, JWT o `Bearer`.
- [diff-tablas.txt](./evidencia/diff-tablas.txt) — «TABLAS IDENTICAS».
- [mayor-vs-billetera.txt](./evidencia/mayor-vs-billetera.txt) — origen de los asientos y estados de recarga (solo lectura).
- Build: `./gradlew --no-daemon -q :plataforma:gateway:bootJar :servicios:<15>:bootJar` → rc 0 (16 jars).
- Lint de lo nuevo: `pyflakes scripts/ciclo_central_recorrido.py` sin hallazgos · `bash -n despliegue/ensayos/ciclo_central_stack.sh` OK.

## No cubierto
- **Contra doble**, declarado en el código y en la tabla (regla 65):
  - *Apertura del periodo 1* (B1): el guion hace solo `UPDATE grupos.periodo SET estado='ABIERTO' WHERE id=… AND estado='PROGRAMADO'`.
    Niveles: correcto (abre el 1 y se generan obligaciones), límite (generar otra vez → `creadas:0`), inválido (periodo 2 sigue
    `PROGRAMADO` → 422 `AP-CU21-04`). Pendiente verificar contra el reloj real cuando exista.
  - *Tiempo del enfriamiento* de la cuenta (24 h, sin reloj inyectable): `bloqueada_hasta = now() - 1 min`, después de observar el
    rechazo real `AP-CU28-02`.
  - *Buzón de correo*: el OTP del alta se recupera del HMAC (pimienta **local**) en `identidad.token_verificacion`, solo lectura.
  - *Almacén de objetos*: MinIO no se puede bajar desde este entorno (quay.io bloqueado); las fotos del KYC van a un doble S3
    (`adobe/s3mock`) con alias `minio`.
  - *Pasarela `QR_INTEROP`* y *recarga de prueba*: son los dobles de dev del propio producto (#547/#549), no proveedores reales.
- Acreditación del desembolso, asiento `ENTREGA`, entrega `ENTREGADA`: no alcanzables (P6·acreditación).
- Reversa/contra-asiento, caída de un servicio dependido, prueba de contrato consumer-driven, traza en colector OTel.
- Las recargas de prueba acreditan saldo (`saldoDespues 150.00`, `orden_recarga` `ACREDITADA`) pero **no** aparece un asiento
  `RECARGA` en `asiento_contable` en el tramo; no se verificó si se contabilizan en el cierre diario. Pregunta abierta, no se afirma defecto.
- El alta por `POST /usuarios` responde `cuentaBilleteraId: null`; la billetera existe al consultarla después (consistencia eventual).
- La primera generación de obligaciones por API ya informa `creadas: 0`: las obligaciones existían (al parecer las crea un evento al
  conformarse). No se investigó el origen.
- Pantallas y apps: fuera de alcance (solo API).

## Desvíos del plan
- Orden P4a → P5 → P4b (el sorteo exige la 1.ª cuota, `AP-CU60-11`), ver PLAN «Cambios al plan».
- Participantes por alta + KYC en cada corrida en vez de `+59171000002..009` (tope de grupos `AP-CU69-15` al repetir).
- Operadores sintéticos con TOTP en vez de `+59171000091` (O2).
- El aporte va por `POST /aportes/obligaciones/{id}/pagos` como pide el encargo, pero **no** «por QR_INTEROP» en el cuerpo: el contrato
  vigente rechaza cualquier canal que no sea `BILLETERA_MOVIL` (`AP-CU21-10`, ejercitado como inválido). La orden `QR_INTEROP` la
  abre el propio cobro (referencia `SIM-…` en el pago) y el aviso firmado se dispara con `POST /qr/simulador/avisos-de-pago`.
- `POST /entregas/{id}/ejecucion` está retirada (410): se ejercita y se espera el 410.
- No se agregó colección a `postman/` (ver ambigüedad A1).

## Riesgos residuales y deuda
- El guion de stack construye imágenes con un Dockerfile mínimo (mismas capas y libs nativas que `despliegue/Dockerfile`, sin `apt-get`,
  `wget` como shim de healthcheck) y JVM a `-Xmx300m`: es un entorno de ensayo, no la imagen de TEST.
- El recorrido escribe precondiciones en la base de dev (contraseña de dev y dispositivo confiable vía `clave_dev.py`, cuatro operadores
  sintéticos, y los dos dobles de B1 y del enfriamiento). Aborta si `app.entorno <> 'dev'`. Secretos en `/tmp/ciclo_central/secretos` (600).
- Respeta el `429` del limitador del gateway (`Retry-After` o 1 s, máx. 6 intentos) y lo deja escrito; no es un reintento a ciegas.
- Es lento de levantar (~4 min sin build; Gradle de los 16 jars ~10 min más).

## Decisiones y ambigüedades
- A5 — Regla nueva informada por la orquestadora (2026-12-01): el orden de cobro deja de ser por sorteo y pasa a ser por calificación crediticia (ranking de puntaje); detalles por confirmar. P4b y B2 ejercitan el sorteo CU-60 porque es lo que existe hoy en el backend: **mecanismo a reemplazar**. No se invirtió esfuerzo extra en él.
- A1 — `postman/**` lo emite `scripts/generar_postman.py` («no se edita a mano»); el recorrido real quedó en Python. **Confirmar con Pablo**
  si quiere además una colección Postman exportada (habría que tocar el generador, que está fuera del alcance de esta sesión).
- A2 — MinIO reemplazado por doble S3 en este entorno. Sin decisión pendiente.
- A3 — Buzón de correo como doble (HMAC con pimienta local). Sin decisión pendiente.
- A4 — «aporte por QR_INTEROP en `/pagos`» contradice el contrato vigente (F1.L1.M11). Supuesto tomado: seguir el contrato. **Confirmar con
  quien escribió el encargo** si el destino es `/pago-con-saldo`.
- B3 y O1 necesitan decisión del dueño de `entregas`/negocio antes de tratarlos como defectos cerrados.
