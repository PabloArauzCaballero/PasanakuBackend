# VEREDICTO: FAIL — 0 altas · 3 medias (R10-26, R10-27, R10-28) · 3 bajas · 1 info — REV10 6.ª pasada sobre `f72f4580`

> **6.ª PASADA (cerrada) sobre `origin/claude/mvp-ejec10-entregas-stepup` @ `f72f4580`** (diff `5d022fee..f72f4580`),
> contra `origin/claude/nice-mayer-29szbv`. Pasadas 1–5: `docs/trabajo/2026-12-01-rev10-entregas/INFORME.md`.
> Revisora independiente: no escribí el código. Mis pruebas de ataque corrieron en un worktree local de `f72f4580` y se
> borraron después; su fuente queda en `evidencia/*.java.txt`. No toqué la rama de EJEC-10 ni código de producción.

## Pruebas que corrí yo (entorno: dockerd en la nube, Postgres 16 por Testcontainers, `sql/aplicar.sql` rc=0 en 127.0.0.1:5433 para jOOQ)

| Corrida | Resultado | Evidencia |
|---|---|---|
| `ci_pasos.sh` sobre `f72f4580` (árbol commiteado) | **PASS** · «FALLOS: ninguno», 15/15 `exit=0` | `evidencia/ci_pasos-f72f4580.txt` |
| entregas `test webTest integrationTest --rerun-tasks` | **PASS** · 62 / 100 / 169, 0 fallas, 0 omitidas (coincide con el REPORTE) | `evidencia/regresion-entregas-f72f4580.txt` |
| núcleo `test webTest integrationTest --rerun-tasks` | **PASS** · 112 / 119 / 528, 0 fallas, 0 omitidas | `evidencia/regresion-nucleo-f72f4580.txt` |
| Ataques a P-25 (`CU18Rev10P25AtaqueTest`, mía) | 3 PASS, 1 FAIL esperado → R10-29 | `evidencia/r26-ataque-p25*.txt` |
| Desenlace desconocido fuera de la lista (`CU28Rev10DesconocidoTest`, mía) | 2 FAIL → R10-28 | `evidencia/r28-desenlace-desconocido*.txt` |

## Veredicto por ítem pedido

| Ítem | Veredicto | Base |
|---|---|---|
| R10-21 (anular con evidencia v2 real) | **PASS** (cerrado en la 5.ª; sigue verde en la regresión) | regresión entregas |
| R10-23 · TIMEOUT / GATEWAY_TIMEOUT | **PASS** en lo pedido: el intento se graba `TIMEOUT` y la anulación queda `ANULACION_PENDIENTE` (`CU28AnulacionTimeoutTest` en la regresión) | regresión |
| R10-23 · residual | **FAIL → R10-28**: cualquier otro código (o ninguno) sigue valiendo como «el proveedor contestó que no pagó» | `r28` |
| R10-25 (otro operador retoma ANULACION_PENDIENTE) | **PASS**: cuatro ojos + evidencia propia atada a la orden (`CU28AnularOrden.java:119-126`); verde en la regresión | lectura + regresión |
| B6 (evidencia atada a la ORDEN) | **PASS** en entregas (`CU28AnularOrden.java:164-180`, `CU28AnulacionStepUpTest` verde). Residual de documentación en identidad → R10-31 | lectura + regresión |
| P-25 · operador sin permiso / participante | **PASS**: 403 AP-CU18-11 antes de la base; `@Permiso("VERIFICACION_RESOLVER")` en el método (la guardia usa la del método antes que la de la clase, `GuardiaDePermiso.java:97-104`) | regresión |
| P-25 · autoverificación del titular | **PASS**: AP-CU18-10 y R-DES-08 en la base (trigger `fn_des_verificacion_por_operador`) | regresión |
| P-25 · step-up de otro acto / recurso / con monto / vencido / de otro / reusado | **PASS**: AP-CU18-08/09 (`CU18VerificacionPorOperadorRechazosTest`, `jtiReusado`) | regresión |
| P-25 · doble verificación concurrente (dos operadores) | **PASS**: 1 decisión, 1 bitácora, 1 evento; el otro recibe 409 AP-CU18-12 (carrera forzada con el lock retenido y 2 pedidos esperando) | `r26` |
| P-25 · misma clave concurrente | **FAIL → R10-29 (Baja)** | `r26` |
| P-25 · replay de la clave | PASS en efecto (no escribe) · **R10-30 (Baja)** en semántica | `r26` |
| P-25 · cambio de cuenta + desembolso inmediato | **PASS**: recién verificada, `fn_des_cuenta_no_apta` = `EN_ENFRIAMIENTO` (24 h); una cuenta nueva nace PENDIENTE | `r26` |
| P-25 · PII en logs | **PASS**: el log de CU-18 lleva solo ids; 0 apariciones de número, nombre, documento, motivo o JWT en los system-out | `r26` |
| P-25 · uso real con identidad | **FAIL → R10-26** | lectura de EJEC-13 |

## Hallazgos

### R10-26 · MEDIA · P-25 no tiene quién emita su evidencia: hoy nadie puede verificar una cuenta (y sin eso nadie cobra)
- `CU18VerificarPorOperador.java:102-103` exige `VERIFICAR_CUENTA_DESTINO` sin monto; `EvidenciaDeStepUpJwt.java:98-102` rechaza si trae monto.
- Identidad (`origin/claude/mvp-ejec13-stepup-v2` @`7d01687a`, `AtaduraDeEvidencia.java:37-44` y `:67-72`): el acto no está en
  `AUDIENCIA_DEL_ACTO`, y para toda audiencia que no sea la de gobierno **exige** recurso, monto y moneda (invariante del
  constructor, REV-13 B1). El portal (`origin/claude/mvp-ejec15-portal-stepup-v2`, `paso-de-seguridad-v2.ts`) tampoco lo conoce,
  y su `AtaduraDeDinero` exige monto.
- Reproducción (lectura): pedir a identidad un desafío `ADMIN, aportaya-entregas, VERIFICAR_CUENTA_DESTINO, recurso=<cuenta>`
  sin monto → AP-CU04-12; con monto → entregas lo rechaza (AP-CU18-09). No hay combinación válida.
- Está **declarado** en el REPORTE (doble del emisor, regla 65), pero es el mismo hueco que R10-22 (Media), y P-25 era la
  condición para que «alguien pueda cobrar» (REPORTE de `nice-mayer`, l.95/123). No se puede habilitar hasta que EJEC-13 cambie
  una invariante endurecida y el portal agregue la pantalla. Corrección: coordinar con EJEC-13 (acto sin monto para
  `aportaya-entregas`) + prueba de contrato productor/consumidor (regla 98.1.4).

### R10-27 · MEDIA · Una RECHAZADA bloquea para siempre esa cuenta bancaria real, por decisión de un solo operador y sin revisión
- `uq_verificacion_cuenta_destino_cuenta_destino_id` + `CU18VerificarPorOperador.java:99-101` (409 AP-CU18-12): no se vuelve a decidir.
- El escape declarado («el titular registra otra cuenta», en las «Decisiones» del REPORTE y en el mensaje de `YaDecidida`) **no
  funciona** para la misma cuenta real: `CU18RegistrarCuentaDestino.java:96-99` devuelve la fila existente por `uq_cuenta_benef_hash`.
- Reproducción (`r26`, `verificadaNoCobraYRechazadaBloqueaLaCuentaReal`): un operador rechaza → el titular re-registra el mismo
  número → `cuentaId igual=true estado=RECHAZADA`; un segundo operador intenta revisar → `AP-CU18-12`.
- Impacto: un rechazo erróneo o malicioso de UN operador deja al beneficiario sin poder cobrar en su cuenta (tiene que abrir otra
  en el banco). Rechazar no tiene cuatro ojos ni apelación (regla 91.4.3; regla 00 §1.7: la ambigüedad se resolvió con una
  premisa falsa). Corrección: una ruta de revisión (segundo operador / apelación) que permita una nueva decisión append-only, o
  una decisión explícita de Pablo registrada como P-25b.

### R10-28 · MEDIA (latente; bloqueante para habilitar el webhook del proveedor) · R10-23 residual: el «desenlace desconocido» es una lista blanca que falla abierto
- `ReintentoDeDesembolso.java:38` y `:44`: solo `TIMEOUT`/`GATEWAY_TIMEOUT` → `TIMEOUT`; **cualquier otro código, o `null`** → `FALLIDO`,
  es decir «el proveedor dijo que no pagó». `codigoError` es texto libre y nulable en el contrato (`entregas.yaml`,
  `EntradaRespuestaDesembolso`), y no hay contrato del proveedor (P-14).
- Reproducción (`r28`): orden emitida, respuesta `exitoso=false` con `codigoError=null` o `SIN_RESPUESTA`, cuenta degradada →
  RETENIDA/FALLIDO; proveedor «no sabe»; anular → **CANCELADA**, `claves al proveedor=[]`. Es el doble pago de R10-23 por otra puerta.
- Hoy no mueve plata (la anotación manual devuelve 410; no hay webhook). Corrección: invertir la lista — `FALLIDO` solo para
  los códigos que el proveedor documenta como «no ejecutada» (p. ej. `DEFINITIVOS`); todo lo demás, `TIMEOUT`.

### R10-29 · BAJA · La misma Idempotency-Key concurrente devuelve 409 en vez de la decisión
- `CU18VerificarPorOperador.java:90-101`: `porClave` se lee ANTES del `FOR UPDATE`; el segundo pedido espera el lock, ve la cuenta
  decidida y lanza `YaDecidida`. Reproducción (`r26`, `mismaClaveConcurrente`): `[ERR:AP-CU18-12, OK:VERIFICADA:true]`.
- No duplica nada (1 decisión, 1 bitácora, 1 evento), pero el cliente que reintentó su propio pedido recibe un error.
  Corrección: volver a mirar `porClave` después de `bloquear`.

### R10-30 · BAJA · El replay de la clave no está atado al actor ni al cuerpo
- `CU18VerificarPorOperador.java:90-93` y `:162-167`: otro operador (o el titular con sesión BACKOFFICE), con la misma clave,
  **otra** decisión y **sin evidencia**, recibe 200 con la decisión guardada (`r26`: `OK:VERIFICADA:false` en los dos casos). No
  escribe ni gasta, pero contradice la convención (misma clave con otro cuerpo = 409/422) y le devuelve «200 VERIFICADA» a
  quien pidió RECHAZADA. Corrección: comparar `verificada_por` y `decision` en el reintento.

### R10-31 · BAJA (otro carril) · B6: identidad sigue documentando `recurso = la entrega` para ANULAR_DESEMBOLSO
- `identidad.yaml` l.2549 y el comentario de `AtaduraDeEvidencia.java:40` en EJEC-13 @`7d01687a`. Entregas 2.8.0 lo declara
  incompatible y `step-up-jwt.md` está al día; un cliente que siga a identidad recibe AP-CU28-20. Se corrige en EJEC-13.

### R10-32 · INFO
- `motivo` es texto libre (10–300) y va a `comun.bitacora_evento.motivo` y a `verificacion_cuenta_destino`; el mensaje pide «sin el
  número de la cuenta», pero nada lo impide (no llega a los logs).
- La retoma de R10-25 por otro operador queda solo en el log de aplicación y en el consumo del `jti`; `anulada_por` sigue siendo
  quien la pidió. Es aceptable; queda anotado para auditoría.

## Estado consolidado (6.ª pasada)
- Cerrados: R10-21, R10-22 (en la 5.ª), R10-23 en lo pedido (TIMEOUT), R10-25, B6 en entregas.
- Abiertos: **R10-26 (Media)**, **R10-27 (Media)**, **R10-28 (Media, latente)**, R10-29/R10-30 (Baja), R10-31 (Baja, EJEC-13),
  R10-10 (Baja, de antes). Info: R10-32, R10-12, R10-13, R10-19.

## No cubierto
- P-25 con identidad y portal reales en runtime: BLOCKED (identidad no emite el acto; R10-26). No levanté gateway ni backoffice.
- No reproduje R10-25 con una prueba propia: se apoya en la regresión verde y en la lectura del código.
- Reintento automático tras un intento `TIMEOUT` (¿se reenvía al proveedor con la misma clave?): no ejercitado; es preexistente.
- `dart analyze` del cliente: no corrido (sin SDK), igual que en EJEC-10.
