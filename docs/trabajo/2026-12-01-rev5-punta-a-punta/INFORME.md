# INFORME — REV5 · revisión de `claude/mvp-ejec5-punta-a-punta` (cabeza `028bf0e2`) contra `origin/dev` (`da44e755`)

> **VEREDICTO GLOBAL: FAIL — cambios requeridos.** 0 Bloqueante · 3 Alta · 5 Media · 3 Baja (11 hallazgos).
> El recorrido se reproduce (misma tabla dos veces), pero **la conclusión central del REPORTE es falsa**: el ciclo real
> **no** se corta en la apertura del periodo 1. Sin ningún doble, los 3 aportes del periodo 1 se pagan con el periodo
> `PROGRAMADO`, nacen 3 asientos que cuadran y el sorteo corre (R5-01). Además, en un contenedor limpio el guion de stack
> falla con RC=5 (R5-02) y los X-Request-Id citados como traza no existen en ningún log (R5-03).

- Fecha: 2026-12-02 · Revisora: sesión REV5 · Rama del informe: `claude/mvp-rev5-punta-a-punta` (solo docs)
- Entorno: contenedor nuevo, sin dockerd en marcha, sin jars, sin imágenes, sin `servicios.yml` (4 CPU, 15 GB).
- No se corrigió código de producto ni los guiones de EJEC5.
- Evidencia: [`evidencia/`](./evidencia/) — PII enmascarada por el propio recorrido; la `huellaDispositivo` la enmascaré yo (R5-07).

## Veredicto por ítem

| # | Ítem | Veredicto | Resumen |
|---|---|---|---|
| 1 | Stack y recorrido reproducibles desde el repo en contenedor limpio | **FAIL** | 1.ª corrida RC=5: falta `despliegue/compose/servicios.yml` (gitignored, el guion no lo genera). Tras `python3 scripts/generar_compose.py` a mano: 16/16 healthy en 7 m 28 s, recorrido RC=1 dos veces con la misma tabla |
| 2 | Cada PASS real lo es; dobles listados y declarados | **FAIL** | P1–P3 figuran PASS "real" pero dependen de dos dobles (buzón de OTP, S3) no marcados en la tabla; el doble de apertura de P5 es innecesario y contamina P4b/P6/Cuadre (R5-01, R5-11) |
| 3 | Clasificación de los FAIL demostrada; B1 reproducido por API | **FAIL** | B1 **refutado para el periodo 1** (repro abajo); sigue siendo defecto para periodos ≥ 2. B2 confirmado (causa en código). B3 confirmado en código. B4 reproducido |
| 4 | Asientos y cuadre leídos del mayor (91.1.5) | **PASS con observaciones** | El lado contable sale de `asiento_contable`+`movimiento_contable`. Cruce por glosa de texto; el "pozo" comparado sale de `obligacion_aporte.monto_pagado` (suma operativa); reversa no ejercitada (R5-05) |
| 5 | Prueba de duplicado real | **PASS (HTTP) / no cubierto (mensaje)** | Mismo `Idempotency-Key` → mismo `pagoId`, `esNuevo=False`, 1 fila; mismo `ordenId`. No hay prueba de mensaje Kafka duplicado (98.8.3) |
| 6 | correlationId propagado en los saltos | **FAIL** | NGINX pisa el X-Request-Id del cliente; la `traza` del pago aparece solo en `aportes` (0 en `grupos` y `nucleo-financiero`); consumidores Kafka con `traza=sin-traza` (R5-03) |
| 7 | PII o secretos en la evidencia | **PASS con observación** | 0 teléfonos, correos, JWT o `Bearer`; nombres, cuentas y OTP enmascarados. `huellaDispositivo` (factor de dispositivo confiable) en claro (R5-07) |
| 8 | El script falla con ≠0 y es determinista | **FAIL** | Sale 1 **siempre** (hay FAIL esperados), no distingue regresión; `stack.sh` no falla si NGINX ≠ 200; tabla determinista solo normalizando ids (R5-08, R5-09) |
| 9 | Palabras del reporte vs evidencia | **FAIL** | "un comando", "Aquí se corta el ciclo real", "VERIFIED_FUNCTIONAL", "TABLAS IDENTICAS" y la descripción de B1 están por encima de la evidencia (R5-10, R5-04) |

## Ítem 1 — reproducción en contenedor limpio

Corrida 1 ([stack-limpio.txt](./evidencia/stack-limpio.txt)), literal:
```text
[ciclo 00:51:48] docker no responde: arranco dockerd
[ciclo 00:52:25] infra: postgres pgbouncer redis kafka
compose file "/home/user/PasanakuBackend/despliegue/compose/servicios.yml" is invalid: open /home/user/PasanakuBackend/despliegue/compose/servicios.yml: no such file or directory
real	0m37.392s
RC=5
```
```text
$ git check-ignore -v despliegue/compose/servicios.yml
.gitignore:56:despliegue/compose/servicios.yml	despliegue/compose/servicios.yml
$ python3 scripts/generar_compose.py
compose perfil `todo`: 15 servicios -> despliegue/compose/servicios.yml
```
Corrida 2 con build completo ([stack-limpio-2.txt](./evidencia/stack-limpio-2.txt)):
```text
crear-topicos: rc=0, topicos aportaya.* existentes: 275 de 275
[ciclo 00:55:08] sql vuelta 2: 61_dev/sembrar_dev.sql rc=0
[ciclo 00:55:08] tablas: 463
[ciclo 00:55:08] gradle bootJar (15 servicios + gateway)
[ciclo 00:58:53] imagenes: 16
[ciclo 01:00:20] servicios healthy: 16/16
[ciclo 01:00:20] nginx /nginx-vivo -> 200
real	7m28.765s
RC=0
```
Recorrido ×2 ([recorrido-rev5-1.stdout](./evidencia/recorrido-rev5-1.stdout), [recorrido-rev5-2.stdout](./evidencia/recorrido-rev5-2.stdout)): `RC=1` las dos;
misma tabla que el REPORTE (P1–P4a PASS, P5·apertura FAIL, P5 PASS contra doble, P4b·verificación FAIL, P4b PASS, P6·cuenta PASS,
P6 PASS contra doble, P6·acreditación BLOCKED, Cuadre PASS).
```text
$ diff <(norm rev5-1) <(norm rev5-2)     # norm = tabla con ids "xxxxxxxx…" y X-Request-Id reemplazados
TABLAS IDENTICAS (normalizando ids y X-Request-Id)
```

## Ítem 3 — reproducción mínima de B1 (pago con el periodo como lo deja el producto)

Guion: P1→P4a del propio recorrido (reales) y después **ningún** `UPDATE` sobre `grupos.periodo`; recarga de prueba + `POST /aportes/obligaciones/{id}/pagos`
por cada integrante. Salida literal recortada ([repro-b1.txt](./evidencia/repro-b1.txt)):
```text
## REPRO B1 (sin doble)
  periodo 1 estado = PROGRAMADO
  obligaciones del periodo 1 ya creadas por grupo_iniciado (estado, pendiente) = [('PENDIENTE', '100.00'), ('PENDIENTE', '100.00'), ('PENDIENTE', '100.00')]
  REPRO pago organizadora con periodo PROGRAMADO POST /aportes/obligaciones/99a590b1-…/pagos
    -> 201 {"pagoId": "acd7b599-…", "estadoObligacion": "PAGADO", "pendiente": {"monto": "0.00", "moneda": "BOB"}, "esNuevo": true}
  REPRO pago participante 1 con periodo PROGRAMADO … -> 201 {… "estadoObligacion": "PAGADO" …}
  REPRO pago participante 2 con periodo PROGRAMADO … -> 201 {… "estadoObligacion": "PAGADO" …}
  periodo 1 estado tras pagar = PROGRAMADO
    32 | PAGO | Aporte cobrado, pago 46cf17a8-… | 100.00 | 100.00 | CUADRA
    33 | PAGO | Aporte cobrado, pago b1944b01-… | 100.00 | 100.00 | CUADRA
    34 | PAGO | Aporte cobrado, pago acd7b599-… | 100.00 | 100.00 | CUADRA
    total del tramo: Σdebe=300.00 Σhaber=300.00
  RESULTADO: 3/3 aportes PAGADO con el periodo PROGRAMADO, sin UPDATE
  CU-60 compromiso … -> 201 · CU-60 revelacion … -> 200 {"verificado": true, …} · base: turnos=3
```
Causa en código: `servicios/aportes/.../CU21AbrirPrimeraCuota.java` crea la cuota 1 al consumir `grupos.grupo_iniciado` con el periodo
`PROGRAMADO` (R-GRP-20), y `servicios/grupos/.../ConsultasRepositorio.java:264-269` (`periodoAdmitePago`: «Un periodo admite pago salvo que este CERRADO, LIQUIDADO o CANCELADO») responde `periodoAbierto=true` para
`estado IN ('PROGRAMADO','ABIERTO','EN_GRACIA')`. Lo que devuelve 422 `AP-CU21-04` es `GenerarObligacionesDelPeriodo.java:81`,
que **no está en el camino del periodo 1**. Que nadie pase un periodo a `ABIERTO` (grep sin escrituras en `servicios/**` ni
`sql/40_reglas`) sí es cierto y sí rompe los periodos 2..N.

B2: `servicios/grupos/.../aplicacion/Consultas.java:213` `paqueteDelSorteo` es el único método de lectura sin
`@Transactional(readOnly = true)` → `SinTransaccion` (`plataforma/comun-datos/.../SinTransaccion.java:17`) → 422 `AP-DOM-01`. Reproducido:
`GET /grupos/sorteos/573e4b20-…/paquete -> 422 {"codigo": "AP-DOM-01", "mensaje": "conContexto exige una transaccion abierta…", "trazaId": "3a5ad68e-…"}`.
Clasificación `PRODUCT_BUG` **demostrada**.
B3: `DesembolsosController.java:104` `Boolean.TRUE.equals(cuerpo.getSaldoRetenido())` → `CU28EmitirDesembolso.java:117`. Confirmado en código.
B4: `409 {"codigo": "R-DES-01", "mensaje": "… clave de idempotencia Ãºnica."}` reproducido en la corrida 1.
O2 (TOTP sembrados): **no re-ejercitado** por mí.

## Ítem 6 — correlationId

```text
# X-Request-Id que el cliente mandó en el pago (y que la evidencia cita como traza):
nginx: 0   gateway: 0   aportes: 0   nucleo-financiero: 0   grupos: 0     (docker logs | grep -c 3c0f09f9-…)
# despliegue/nginx/aportaya.conf:69  proxy_set_header X-Request-Id $request_id;   ← lo reemplaza
# traza real del pago en aportes (1c42b732-aa45-…):
gateway: 0   aportes: 1   grupos: 0   nucleo-financiero: 0
# consumidores Kafka:
… ConsumidorDeGrupoIniciadoKafka [app=aportes traza=sin-traza …] - grupo iniciado …
# el asiento no guarda traza ni el pagoId:
32|PAGO|bedbfec3-…  (origen_id ≠ pagoId 46cf17a8-…); columnas traza/correl en asiento_contable: ninguna
```
El salto aportes→grupos (admisibilidad) y aportes→nucleo-financiero (asiento) no llevan la traza del pedido. Defecto de producto
preexistente; la falta de EJEC5 es declarar "cada pedido lleva X-Request-Id" y citar IDs que el sistema descartó.

## Dobles usados (ítem 2)

| Doble | Dónde | ¿Declarado? | Niveles 65 | Paso que lo usa | ¿Marcado en la tabla? |
|---|---|---|---|---|---|
| Apertura del periodo (`UPDATE grupos.periodo … 'ABIERTO'`) | `scripts/ciclo_central_recorrido.py:491` | Sí | correcto/límite/inválido | P5 y, por arrastre, P4b, P6, Cuadre | Solo P5. **Innecesario** (R5-01) |
| Fin del enfriamiento (`UPDATE … bloqueada_hasta`) | `recorrido.py` P6 | Sí | correcto + inválido (AP-CU28-02); sin límite | P6 | Sí |
| Buzón de correo (fuerza bruta del HMAC con la pimienta local) | `otp_de_alta()` | Sí (No cubierto) | solo correcto | P1, P3 (y P2 por depender de P1) | **No** |
| S3 (`adobe/s3mock` con alias `minio`) | `ciclo_central_stack.sh:70-73` | Sí | solo correcto | P1, P3 | **No** |
| Pasarela `QR_INTEROP` y recargas de prueba | dobles del producto (#547/#549) | Sí | correcto/duplicado/inválido | P5 | Parcial |
| Operadores sintéticos por `INSERT` SQL con TOTP | `preparar()` | Sí | — | P1, P5, P6 | n/a (precondición) |

## Hallazgos

| ID | Sev. | Hallazgo | Archivo:línea | Reproducción | Corrección |
|---|---|---|---|---|---|
| R5-01 | **Alta** | **"P5·apertura FAIL — aquí se corta el ciclo real" es falso.** La cuota 1 la crea `grupo_iniciado` y se paga con el periodo `PROGRAMADO`. El recorrido llama a `GenerarObligaciones` (fuera del camino), lo toma como bloqueo, y aplica un doble innecesario que escribe en `grupos` y deja P4b, P6 y el Cuadre corriendo sobre un estado que el producto nunca produce. B1 queda mal acotado (es real para periodos ≥ 2, no para el 1). | `scripts/ciclo_central_recorrido.py:483-497`; REPORTE fila P5·apertura y B1 | [repro-b1.txt](./evidencia/repro-b1.txt) | Quitar el doble; P5 por el camino real (pagar las obligaciones que ya existen) → PASS real; re-redactar B1 como "nadie abre los periodos 2..N" con una repro que llegue al periodo 2 |
| R5-02 | **Alta** | El "un comando" no es reproducible desde el repo: `servicios.yml` está gitignored y el guion lo usa sin generarlo → RC=5 en contenedor limpio. La evidencia de EJEC5 es `--sin-build` sobre un entorno ya preparado. | `despliegue/ensayos/ciclo_central_stack.sh:26,65`; `.gitignore:56` | [stack-limpio.txt](./evidencia/stack-limpio.txt) | `python3 scripts/generar_compose.py` antes del paso 2 (o fallar con mensaje explícito) y volver a capturar desde cero con build |
| R5-03 | **Alta** | Sin trazabilidad de punta a punta (98.5, 98.8.5): NGINX reemplaza el X-Request-Id; la traza del pago no cruza a `grupos` ni a `nucleo-financiero`; Kafka sin traza; asiento sin traza ni `pagoId`. EJEC5 cita como trazas de B1/B2 IDs que no existen en ningún log. | `despliegue/nginx/aportaya.conf:69`; `HechosDeGruposPorHttp.java`; consumidores Kafka; REPORTE §Microservicios 5 | Ítem 6 | Evidencia: citar el `trazaId` de la respuesta. Producto: propagar `X-Request-Id`/`traceparent` en clientes HTTP y en el sobre del evento; guardar traza en el asiento. Registrar como bug a los dueños |
| R5-04 | Media | Peldaño sobre-afirmado: "VERIFIED_FUNCTIONAL" con caída del dependido, duplicado de mensaje, contrato y reversa **no** ejercitados. 98.8 y 91.6 dicen que sin eso el peldaño es `TESTED`. | REPORTE l. 6-8 | §Microservicios 2/4/6 y Dinero 4 del propio REPORTE | Bajar a `TESTED`, o ejercitar: apagar `nucleo-financiero` durante un pago, re-publicar un `grupo_iniciado`, contra-asiento |
| R5-05 | Media | Cuadre: el lado contable sí sale del mayor, pero el cruce asiento↔pago es por **glosa de texto** y el "pozo" contra el que se compara sale de `aportes.obligacion_aporte.monto_pagado` (lo que `entregas` usa para fondear, no del mayor: 91.1.5, preexistente y no señalado). Reversa no ejercitada (91.6.4). | `recorrido.py` `cuadre_final`; `servicios/aportes/.../RecaudoRepositorio.java:14-38` | corrida 1 l. 388-392 | Cruce por `origen_id` cuando el asiento lleve el `pagoId`; abrir bug "pozo de la entrega fuera del mayor"; ejercitar un contra-asiento |
| R5-06 | Media | Teléfonos sintéticos en espacio **asignable**: participantes `+5916` + 7 dígitos aleatorios = formato de móvil boliviano real; los operadores sí usan `+5910…` no asignable. 97.6.1/90.2. | `scripts/ciclo_central_recorrido.py:306` | lectura | Usar el mismo rango no asignable (`+59100…`) |
| R5-07 | Baja | `huellaDispositivo` en claro en la evidencia (9 veces por archivo). Es un factor del dispositivo marcado confiable por `clave_dev.py`. | `recorrido.py` `CLAVES_SENSIBLES`; `evidencia/recorrido-*.txt` de EJEC5 | `grep -c 'huellaDispositivo": "[0-9a-f]'` → 9 | Agregar `huella` a `CLAVES_SENSIBLES` y re-enmascarar la evidencia de EJEC5 |
| R5-08 | Media | Script como gate: (a) sale 1 siempre mientras haya un FAIL o BLOCKED conocido, así que no distingue una regresión; (b) si la generación devuelve otra cosa que 422 AP-CU21-04, no queda veredicto de apertura; (c) `stack.sh` sale 0 aunque NGINX ≠ 200; (d) la evidencia se escribe en la carpeta de EJEC5 (`EVID` fijo); (e) idempotencia de semillas "probada" solo con rc=0 (97.4.3 pide que la 2.ª vuelta no inserte nada). | `recorrido.py:48,772`; `ciclo_central_stack.sh:78-84,161` | ítems 1 y 8 | Lista de fallos esperados con su bug, que dé ≠0 solo si cambia; `[ "$code" = 200 ] \|\| exit 11`; `EVID` por argumento; conteo antes y después de la 2.ª vuelta |
| R5-09 | Baja | `diff-tablas.txt` dice "TABLAS IDENTICAS" sin comando ni normalización; las tablas crudas difieren (uids, X-Request-Id). | `docs/trabajo/2026-12-01-ejec5-punta-a-punta/evidencia/diff-tablas.txt:1` | `diff` crudo de las dos tablas de EJEC5 → 3 bloques distintos | Pegar el comando y la normalización |
| R5-10 | Baja | Contradicción interna no resuelta: el REPORTE anota que las obligaciones "al parecer las crea un evento al conformarse" y aun así afirma que "sin [apertura] aportes no genera obligaciones y el ciclo no tiene aporte, sorteo ni entrega" (frase gatillo "al parecer", regla 60). | REPORTE §No cubierto y B1 | R5-01 | Investigarlo antes de clasificar |
| R5-11 | Media | P1–P3 figuran como PASS "real" pero el alta depende del doble del buzón y las fotos del doble S3; ninguno marcado en la tabla ni simulado en límite/inválido (65.2.3). | REPORTE tabla P1–P3 | tabla de dobles | Marcar "contra doble (buzón, S3)" y agregar sus niveles límite/inválido (OTP vencido o equivocado, S3 caído) |

## No cubierto por esta revisión
- O2 (login de `+59171000091`) y O3/O4: no re-ejercitados.
- No apagué servicios ni repetí mensajes Kafka: confirmo que falta, no que el producto falle ahí.
- No medí la carga de la máquina ni el tiempo de un `--sin-build`.
- B3 solo por lectura de código (la respuesta 201/422 sí aparece en mis corridas, con `saldoRetenido` del cuerpo).

---

# Segunda vuelta — `claude/mvp-ejec5-punta-a-punta` @ `b67755c1` (desde `028bf0e2`)

> **VEREDICTO 2.ª VUELTA: FAIL — cambios requeridos.** 9 de los 11 hallazgos de la 1.ª vuelta quedan **resueltos** y 2 **parciales**.
> La corrección abrió **2 Alta nuevas**: el cambio de NGINX deja que un `X-Request-Id` del cliente que no sea UUID tire **500** en el alta
> pública (R5-12), y la lista `ESPERADOS` **tapa regresiones**: con `transparencia` caída la verificación pública da 500 y el guion sale
> **RC=0** (R5-13). Abiertos: 0 Bloqueante · 2 Alta · 4 Media · 0 Baja.

## Entorno de la 2.ª vuelta
Clon de `b67755c1` en `/home/user/clon-rev5` tras `git clean -xfd`: sin `servicios.yml` ni `build/`; 0 volúmenes de Docker, 0 imágenes
`aportaya/`, `/tmp/ciclo_central` borrado. Quedaron en caché las imágenes de terceros y `~/.gradle`, por eso el build tarda menos.
Un primer intento ([v2-stack-volumenes-sucios.txt](./evidencia/v2-stack-volumenes-sucios.txt)) **no vale como prueba**: el volumen de
Postgres de mi 1.ª vuelta seguía vivo. Sirve solo para R5-14.

## Estado de los hallazgos de la 1.ª vuelta

| ID | Estado | Evidencia |
|---|---|---|
| R5-01 | **Resuelto** | P5 PASS `[real, sin dobles salvo las pasarelas de dev del producto]`, periodo 1 `PROGRAMADO`, 3/3 PAGADO, duplicado mismo `pagoId` y 1 fila; el `UPDATE` ya no está en el guion. P7·periodo 2 → **422 AP-CU21-04** (B1 bien acotado) |
| R5-02 | **Resuelto** | clon limpio: `compose perfil todo: 15 servicios`, `semillas: filas antes de la vuelta 2 = 1846 · despues = 1846`, `servicios healthy: 16/16`, `nginx /nginx-vivo -> 200`, `real 4m3.502s`, `RC=0` ([v2-stack.txt](./evidencia/v2-stack.txt)) |
| R5-03 | **Parcial** | El id del cliente llega a `aportes` (1 línea por pago en `docker logs`) y a la cabecera `trace_id` del evento `aporte_cobrado` (igual al id enviado). `nucleo-financiero` registra `traza=sin-traza` (B5, declarado). El salto aportes→grupos no se puede observar (0 líneas en `grupos`). El arreglo introdujo R5-12 |
| R5-04 | Resuelto | REPORTE declara `TESTED` y enumera lo no ejercitado |
| R5-05 | **Parcial** | Ahora compara mayor = contrato = pozo; el cruce sigue siendo por glosa (declarado); reversa no ejercitada (declarada). El esperado se calcula con `float` (R5-15) |
| R5-06 | Resuelto | `tel = "+591001" + 5 dígitos` (rango no asignable) |
| R5-07 | Resuelto | `huella` en `CLAVES_SENSIBLES`; 0 huellas en claro en la evidencia de EJEC5 y en la mía |
| R5-08 | Resuelto (b, c, d, e) / **reemplazado (a)** | NGINX ≠ 200 → `exit 11`; `--evidencia`; idempotencia de semillas por conteo de filas. La salida por `ESPERADOS` trae R5-13 |
| R5-09 | Resuelto | `diff-tablas.txt` con comando, normalización y `rc=0` |
| R5-10 | Resuelto | REPORTE reescrito; B1 = periodo 2 |
| R5-11 | Resuelto | P1–P3 marcados "buzón y S3 contra doble"; inválido OTP equivocado **422**, límite OTP reusado **200** (idempotente), S3 fuera de la red → sin 500 y recupera |

## Reproducción de la 2.ª vuelta
Recorrido ×2 desde el clon ([corrida-1](./evidencia/v2/corrida-1.stdout), [corrida-2](./evidencia/v2/corrida-2.stdout)): **RC=0** las dos.
Misma tabla que el REPORTE de EJEC5 en todo salvo **Traza**: el REPORTE dice "aportes: sí (2 líneas)" y mis dos corridas dicen `aportes=no` (ver R5-16):
```text
| P5 | PASS | [real, sin dobles salvo las pasarelas de dev del producto] periodo 1 PROGRAMADO; cuota 1 creada por grupo_iniciado, 3/3 obligaciones PAGADO en base; …
| Cuadre | PASS | descuadrados=0; mayor 300.00 == contrato 300.00 == pozo de entregas 300.00 |
| P7·periodo 2 | FAIL | PRODUCT_BUG B1: periodo 2 queda PROGRAMADO y ningun servicio lo abre; generar -> 422 AP-CU21-04 (trazaId=5b1d7e49-…) |
| Traza | FAIL | aportes=no, cabecera Kafka=si, consumo en nucleo-financiero=no (sin-traza); B5: …
RESULTADO: coincide con lo esperado (…)
RC=0
```

## Hallazgos nuevos o abiertos (2.ª vuelta)

| ID | Sev. | Hallazgo | Archivo:línea | Reproducción | Corrección |
|---|---|---|---|---|---|
| R5-12 | **Alta** | **Regresión de producción introducida por el arreglo de R5-03.** NGINX ahora pasa tal cual el `X-Request-Id` del cliente, sin validar formato ni largo. `Traza.normalizar` solo convierte 32 hex y deja pasar cualquier otra cosa, e identidad hace `UUID.fromString(ctx.traza().id())`. Resultado: un cliente puede tirar **500** en el alta pública (y en las otras 7 rutas de identidad con el mismo patrón). Además el valor vuelve tal cual como `trazaId` (reflejado) y entra al MDC de los logs | `despliegue/nginx/aportaya.conf` (map `$traza_entrante` l. 26, `proxy_set_header` l. 76); `plataforma/comun-web/.../Traza.java:43-55`; `servicios/identidad/.../VerificacionCorreoRepositorio.java:106` y 7 más | [x-request-id.txt](./evidencia/v2/x-request-id.txt): sin cabecera **202**; `rev5-no-es-uuid` → **500** `{"codigo":"AP-INT-01",…,"trazaId":"rev5-no-es-uuid"}`; 32 hex → **202** | En NGINX, conservar el id solo si cumple `^[0-9a-fA-F-]{32,36}$` (map con regex) y si no usar `$request_id`. Además `Traza.normalizar` debe rechazar lo que no sea UUID/32 hex. Agregar el caso inválido al recorrido |
| R5-13 | **Alta** | **`ESPERADOS` tapa regresiones.** Compara solo la palabra del veredicto (`FAIL`/`BLOCKED`), no la causa. Cualquier otra falla que caiga en un paso ya "esperado" sale **RC=0**. Demostrado: con `transparencia` apagada justo antes de la verificación pública, el endpoint público da **500** y el guion informa "coincide con lo esperado". Lo mismo con Traza: si el id dejara de llegar a aportes o a Kafka, sigue siendo `FAIL` y sale 0 | `scripts/ciclo_central_recorrido.py:846-851,882` | [corrida-4-inyeccion-transparencia.stdout](./evidencia/v2/corrida-4-inyeccion-transparencia.stdout): `-> 500 {… "error": "Internal Server Error" …}` · `RESULTADO: coincide con lo esperado` · `RC=0` | Que cada esperado fije la **firma** del fallo (estado HTTP + `codigo`, o los sub-resultados `aportes=si, kafka=si, nucleo=no`) y dé ≠0 si cambia. Para Traza, exigir (1) y (2) en verde y esperar solo (3) en rojo |
| R5-14 | Media | El aprovisionamiento de cuentas de servicio no corta ante error: `… \| grep -E 'creadas\|ERROR' \|\| exit 9` sale 0 justamente cuando hay líneas `ERROR`, y el guion arranca los servicios sin claves | `despliegue/ensayos/ciclo_central_stack.sh:148` | [v2-stack-volumenes-sucios.txt](./evidencia/v2-stack-volumenes-sucios.txt): 4 `ERROR: … la clave no se puede recuperar`, `sed: can't read …` ×4 y después `arrancando 15 servicios` | Usar `PIPESTATUS[0]` y fallar si aparece `ERROR`; validar que existan los 4 `.env` antes del override |
| R5-15 | Media | Dinero en `float` en la verificación (91.1.1 lo prohíbe en cualquier capa, planillas de verificación incluidas): `esperado = f"{float(CTX['monto_aporte']) * int(CTX['cupos_ini']):.2f}"`. Con 100.00 × 3 da exacto, pero con aportes con centavos puede no darlo | `scripts/ciclo_central_recorrido.py:786` | lectura | `Decimal(CTX['monto_aporte']) * cupos` y `quantize(Decimal('0.01'))` |
| R5-16 | Media | El sub-chequeo (1) de Traza **no es determinista**. Los servicios escriben `%n` literal en vez de salto de línea (patrón de log), así que el último evento de un contenedor queda sin cerrar en el buffer de `docker logs` hasta que llega otro. El guion contó 0 líneas; un minuto después, el mismo comando sobre el mismo id da 2. Es la causa de que EJEC5 viera "sí" y yo "no". Defecto de plataforma (logs que no salen) más defecto del guion | `plataforma/comun-web/src/main/resources/logback-spring.xml:11` (`%maskPii(%msg)%n` sale con `%n` literal); `recorrido.py` `traza_de_punta_a_punta` | `docker logs … \| grep -c f996fa4f-…` → 1 (y 2 con el comando del guion, minutos después) frente a `(1) aportes: lineas con la traza = 0` en la corrida | Corregir el patrón de log (B nuevo de plataforma); en el guion, esperar por condición a que aparezca la línea |

Observación (no se cuenta como hallazgo de la rama, es del producto, 98.2.4): con `transparencia` caída, `POST /grupos` responde
**422 AP-DOM-01** (un error de dominio para una caída de infraestructura) y `GET /publico/sorteos/{id}/verificacion` responde **500**
con el cuerpo por defecto de Spring (`timestamp`, `path`, `error`). La degradación no está declarada
([corrida-3](./evidencia/v2/corrida-3-transparencia-apagada.stdout), [corrida-4](./evidencia/v2/corrida-4-inyeccion-transparencia.stdout)).

## ¿Listar fallas como "esperadas" puede tapar una regresión? (pedido de la orquestadora)
**Sí, y lo demostré (R5-13).** Una lista de fallos conocidos es legítima solo si cada entrada fija la *firma* exacta del fallo y vence
cuando cambia en cualquier sentido. Con solo la palabra `FAIL`, un paso conocido sirve de escondite para cualquier rotura nueva en él.
Con la firma completa (estado, `codigo`, sub-resultados), el mecanismo sirve y es preferible a "sale 1 siempre".

## No cubierto (2.ª vuelta)
- No reprobé B2/B3/B4 más allá de lo que muestran las corridas (B2 y B4 siguen apareciendo igual).
- No repetí mensajes Kafka ni apagué un servicio de dinero (EJEC5 tampoco los declara hechos).
- Las otras 7 rutas de identidad con `UUID.fromString(traza)` (R5-12) no se ejercitaron una por una: se identificaron por código.

---

# Tercera vuelta — `claude/mvp-ejec5-punta-a-punta` @ `25559c9e` (desde `b67755c1`)

> **VEREDICTO 3.ª VUELTA: PASS con observaciones.** R5-12…R5-16 **resueltos** y reproducidos en contenedor limpio; R5-03 y R5-05
> quedan cerrados en la rama (lo que sigue abierto es producto: B5 y B7, declarados con firma). Abiertos en la rama:
> 0 Bloqueante · 0 Alta · 1 Media · 2 Baja (R5-17…R5-19). El ciclo **de producto** sigue roto donde el REPORTE dice
> (B1, B2, B5, B7, acreditación): esta aprobación es del arnés y de la honestidad del reporte, no del producto.

## Entorno
Clon de `25559c9e`; dockerd reiniciado. `--bajar` + `docker volume prune -af` + `git clean -xfd` → `volumenes=0 imagenes_aportaya=0
contenedores=0 servicios.yml=0`. El volumen `aportaya-datos-pg` de la 2.ª vuelta **sí** existía y se borró antes de empezar. Caché de
`~/.gradle` y de las imágenes de terceros, presentes.

## Reproducción (salida literal recortada)
[v3/stack.txt](./evidencia/v3/stack.txt):
```text
compose perfil `todo`: 15 servicios -> despliegue/compose/servicios.yml
[ciclo 02:22:19] semillas: filas antes de la vuelta 2 = 1846 · despues = 1846
[cuentas] creadas: 4 · completadas: 0
[ciclo 02:23:59] servicios healthy: 16/16
[ciclo 02:24:00] nginx /nginx-vivo -> 200
real	4m0.194s
RC=0
```
Recorrido ×2 ([corrida-1](./evidencia/v3/corrida-1.stdout), [corrida-2](./evidencia/v3/corrida-2.stdout)): **RC=0** las dos, tabla igual a la del REPORTE:
```text
| Cuadre | PASS | descuadrados=0; mayor 300.00 == contrato 300.00 == pozo de entregas 300.00 |
| P7·periodo 2 | FAIL | PRODUCT_BUG B1: … 422 AP-CU21-04 …
| Traza | FAIL | aportes=si kafka=si nucleo=sin-traza; B5 …
| Traza·id invalido | PASS | X-Request-Id=rev5-no-es-uuid: alta 202 (sin 500), rechazo 400 con trazaId propio de NGINX; …
| Reversa | FAIL | solicitar 201; misma persona 422 AP-CU14-02; otra persona 201; otra vez 422 AP-CU14-05; reverso=EJECUTADO; espejo en billetera=1; contra-asientos en el mayor=0; …
RESULTADO: coincide con lo esperado (…)
RC=0
```
`ci_pasos.sh` ([v3/ci_pasos.txt](./evidencia/v3/ci_pasos.txt)): 16 pasos `exit=0`, `FALLOS: ninguno`, `RC=0`; el árbol del clon queda sin cambios.

## Estado de los hallazgos

| ID | Estado | Evidencia |
|---|---|---|
| R5-12 | **Resuelto** | [v3/x-request-id.txt](./evidencia/v3/x-request-id.txt): `rev5-no-es-uuid` → **202**; su rechazo → 400 con `trazaId` de NGINX (no el enviado). `aaaa…aaaa x` (UUID con basura) → 202 y `trazaId` propio. 32 hex y UUID → se conservan |
| R5-13 | **Resuelto** | La mutación del guion (`--mutar transparencia`) da **RC=1**, y mi inyección externa también ([corrida-inyeccion-rev5](./evidencia/v3/corrida-inyeccion-rev5.stdout)): `DESVIO: P4b·verificacion publica dio FAIL pero con OTRA firma: «… 500 verifica=None …»` · `RC=1`. Segunda mutación propia, NGINX vuelve a pisar el id ([corrida-mutar-nginx-pisa-id](./evidencia/v3/corrida-mutar-nginx-pisa-id.stdout)): `DESVIO: Traza dio FAIL pero con OTRA firma: «aportes=no kafka=no nucleo=sin-traza»` · `RC=1` |
| R5-14 | **Resuelto** | [v3/stack-sin-env.txt](./evidencia/v3/stack-sin-env.txt): 4 `ERROR: … la clave no se puede recuperar` → `ERROR: el aprovisionamiento de cuentas de servicio fallo (rc=0)` · `RC=9`, antes de `arrancando` |
| R5-15 | **Resuelto** | `esperado = str((Decimal(…) * int(…)).quantize(Decimal("0.01")))` |
| R5-16 | **Resuelto** | (1) se prueba con el `trazaId` del rechazo (determinista); mis 2 corridas: `aportes=si` las dos. El `%n` del log queda como B6 de plataforma |
| R5-03 | Cerrado en la rama | id del cliente → aportes (`trazaId` del rechazo) → `trace_id` de Kafka; `nucleo=sin-traza` es B5 (producto), fijado con firma |
| R5-05 | Cerrado en la rama | El cuadre lee solo el mayor por `asiento_contable.grupo_id` (sin glosa ni aportes); lo recomputé: `fcd535bd-…\|300.00`. Reversa ejercitada a cuatro ojos (misma persona **422 AP-CU14-02**) |

## Hallazgos abiertos (3.ª vuelta)

| ID | Sev. | Hallazgo | Archivo:línea | Reproducción | Corrección |
|---|---|---|---|---|---|
| R5-17 | **Media** | **B7 está sub-descrito.** El REPORTE dice "reverso sin contra-asiento en el mayor". Lo observado es una **divergencia de tres fuentes**: la billetera devuelve el aporte (tx espejo), el mayor sigue diciendo que el grupo cobró 300.00 y aportes deja las obligaciones `PAGADO`. Un reverso de aporte hoy le devuelve la plata a la persona sin que su cuota deje de figurar pagada (91.1.5, 91.3) | REPORTE de EJEC5 l. 1, 43, 75; `CU14ReversarTransaccion.java` (emite outbox, no escribe asiento) | `reverso_transaccion`: `EJECUTADO\|0\|1\|1` ×6 (estado, asientos del reverso, asientos del original, tx espejo); obligaciones de esos pagos: `PAGADO\|6` | Describir B7 como divergencia billetera / mayor / aportes, con las tres consultas; que el dueño decida si un aporte se reversa por CU-14 o por CU-19 (reembolso de aportes) |
| R5-18 | Baja | `Traza·id invalido` da PASS aunque el id de 32 hex **no** se conserve: su condición solo mira `c.estado == 400`. Con NGINX mutado devolvió `trazaId=e0ce37fe-…` (no el enviado) y siguió en PASS. Lo atrapa el paso Traza, así que no hay enmascaramiento, pero el paso afirma más de lo que comprueba | `scripts/ciclo_central_recorrido.py` `traza_invalida` | [corrida-mutar-nginx-pisa-id](./evidencia/v3/corrida-mutar-nginx-pisa-id.stdout) | Exigir `c.get('trazaId').replace('-','') == hexa` |
| R5-19 | Baja | Defensa en profundidad: `Traza.normalizar` sigue aceptando cualquier valor y 8 rutas de identidad hacen `UUID.fromString(traza)`. Hoy solo NGINX publica puertos (`aportaya-nginx 0.0.0.0:80`), así que no es explotable desde afuera. Cualquier entrada nueva que no pase por ese `map` reabre R5-12 | `plataforma/comun-web/.../Traza.java:43-55` | `docker ps` puertos | Validar formato en `Traza.normalizar` (regenerar si no es UUID/32 hex) |

Observaciones (producto, no cuentan para la rama): el aprovisionador `aprovisionar_cuentas_servicio_test.sh` sale `rc=0` con líneas
`ERROR` (ahora lo atrapa el envoltorio); con `transparencia` caída, la verificación pública responde 500 con el cuerpo por defecto de Spring.

## Error mío, declarado
El primer intento de la mutación de NGINX ([corrida-mutar-nginx-NO-APLICADA](./evidencia/v3/corrida-mutar-nginx-NO-APLICADA.stdout))
**no se aplicó**: `sed -i` reemplaza el inodo y el bind mount de un solo archivo sigue viendo el viejo. Su RC=0 no prueba nada. Lo
repetí escribiendo sobre el mismo inodo, con `grep -c "MUTACION REV5"` = 1 dentro del contenedor y `trazaId` distinto al enviado, y
revertí (dentro del contenedor: 0; `git status` del clon: limpio).

## No cubierto (3.ª vuelta)
Caída de un servicio de dinero, mensaje Kafka duplicado, pruebas de contrato (EJEC5 los declara no ejercitados). B2/B3/B4 sin cambios.
