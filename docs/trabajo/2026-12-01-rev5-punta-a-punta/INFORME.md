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
