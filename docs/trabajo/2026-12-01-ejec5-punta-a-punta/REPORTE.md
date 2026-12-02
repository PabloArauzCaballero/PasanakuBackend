> **AVANCE: 22 / 23 — 95,7 %.** H1.S1.M4 A MEDIAS por B2 (grupos). El ciclo real llega a la **orden de desembolso** del turno 1 y se corta en el **periodo 2** (B1).

# Reporte — EJEC5 · M-03 S2: recorrido de punta a punta del ciclo central del MVP (segunda vuelta, tras REV-5)

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec5-punta-a-punta` (desde `dev` `da44e755`)
- Revisión atendida: REV-5 FAIL, `docs/trabajo/2026-12-01-rev5-punta-a-punta/INFORME.md` (rama `claude/mvp-rev5-punta-a-punta` @ `9684980b`).
- **Peldaño (regla 30): `TESTED`.** El camino real se ejercitó por NGINX → gateway → servicios → Postgres/Kafka con persistencia comprobada,
  pero **no** se ejercitaron: caída de un servicio de negocio dependido, mensaje Kafka duplicado, prueba de contrato ni reversa
  (98.8 y 91.6 exigen eso para `VERIFIED`). Sí se ejercitó la caída del almacén de objetos (doble S3).
- Corrección de la 1.ª vuelta: la afirmación «P5·apertura FAIL, aquí se corta el ciclo real» era **falsa** (R5-01). La cuota 1 la
  crea aportes al consumir `grupos.grupo_iniciado` y se paga con el periodo `PROGRAMADO`. El doble que «abría» el periodo se quitó.

## Cómo se corre (desde un clon limpio)

```bash
bash despliegue/ensayos/ciclo_central_stack.sh      # genera servicios.yml, jars, imágenes, infra, esquema, semillas, tópicos,
                                                   # cuentas de servicio, doble S3, 15 servicios + gateway + NGINX (falla si NGINX ≠ 200)
python3 scripts/ciclo_central_recorrido.py         # sale 0 si TODO coincide con los fallos conocidos (ESPERADOS); ≠0 si algo cambia
bash despliegue/ensayos/ciclo_central_stack.sh --bajar
```

## Tabla paso → veredicto

Corrida final [recorrido-20261202-012621.txt](./evidencia/recorrido-20261202-012621.txt) (RC 0); la anterior
[recorrido-20261202-012526.txt](./evidencia/recorrido-20261202-012526.txt) (RC 0) da la misma tabla normalizada
([diff-tablas.txt](./evidencia/diff-tablas.txt): comando, normalización y `rc=0` pegados).

| Paso | Qué | Veredicto | Real / doble | Evidencia (literal resumida) |
|---|---|---|---|---|
| P1 | Alta CU-01 (OTP de correo) + 5 fotos + KYC aprobado por OFICIAL_CUMPLIMIENTO | **PASS** | real; **buzón y S3 contra doble** | alta 202 → `APROBADA`; aprobar sin fotos **422 AP-CU01-09**; decide una participante **403**; buzón: OTP equivocado **422 AP-CU01-09**, OTP reusado **200** (idempotente); S3 fuera de la red → **422 AP-DOM-01** o **504** del gateway según la caché DNS de la JVM (en la corrida final 504), sin guardar; identidad vuelve a guardar fotos al volver el almacén |
| P2 | Habilitación de organizador + `POST /grupos` CU-20 | **PASS** | real (la persona viene de P1) | grupo 202 → `ABIERTO_A_INSCRIPCION` por la saga grupo_creado → tarifas; `cupos: 2` **400 AP-VAL-01** |
| P3 | Enlace, solicitudes, aceptación y firma CU-68/69 hasta ≥75 % | **PASS** | real; altas con buzón y S3 contra doble | 3/4 OCUPADO; iniciar con 2/4 **422 AP-CU69-16** `{minimoRequerido: 3, ocupados: 2}` |
| P4a | `POST /grupos/{id}/inicio` + re-aceptación del reglamento N+1 | **PASS** | real | `CONFORMADO` 3 cupos / 3 periodos; sortear antes de la 1.ª cuota **422 AP-CU60-11** |
| P5 | Aportes CU-21 `POST /aportes/obligaciones/{id}/pagos` de los 3 cupos, duplicado, aviso `QR_INTEROP`, mayor | **PASS** | **real, sin dobles** (salvo las pasarelas de dev del propio producto) | periodo 1 `PROGRAMADO`; cuota 1 creada por `grupo_iniciado` (aparece 0,1 s después del inicio); 3/3 `PAGADO`; duplicado mismo `pagoId`, `esNuevo:false`, 1 fila; avisos PROCESADO×3, DUPLICADO, orden desconocida **422 AP-CU100-11**; canal `QR_INTEROPERABLE` **422 AP-CU21-10**; sin clave **400** |
| P4b | Sorteo CU-60 — **mecanismo a reemplazar (regla nueva: orden por calificación crediticia)** | **PASS** | real | compromiso 201, revelación `verificado:true`, 3 turnos, 2.ª revelación idéntica; sorteo inexistente **422 AP-CU60-02** |
| P4b·verificación pública | `GET /publico/sorteos/{id}/verificacion` CU-61 | **FAIL — B2** | real | 200 `verifica:false`, `metodo: NO_DISPONIBLE`; `GET /grupos/sorteos/{id}/paquete` → **422 AP-DOM-01** |
| P6·cuenta | CU-18 cuenta de destino | **PASS** | real | registro 201, verificación 200 `VERIFICADA`, `disponible:false` (enfriamiento 24 h); cuenta a nombre de otra persona **422 AP-CU18-01** |
| P6 | CU-22 pozo completo → autorización → ejecución; CU-28 `POST /desembolsos` | **PASS** | real; **tiempo del enfriamiento contra doble** | fondeo 201 `FONDEADO` pozo 300.00 = confirmado 300.00; mismo fondeo → mismo `entregaId`; autoriza RESPONSABLE_RIESGOS 200 (TESORERIA **403**, beneficiario **403**); ejecución **410 AP-CU22-11** (retirada en el contrato); orden 201 `ENVIADA_A_PROVEEDOR`, misma clave → mismo `ordenId`; 2.ª orden **409 R-DES-01**; cuenta en enfriamiento **422 AP-CU28-02**; `saldoRetenido:false` **422 AP-CU28-04** |
| P6·acreditación | Orden → `ACREDITADA`, entrega `ENTREGADA`, asiento `ENTREGA` | **BLOCKED** (por diseño) | — | única vía: webhook firmado del proveedor de desembolsos (F3.L2.M02), que no existe; respuesta manual **410 AP-CU28-08** |
| Cuadre | Mayor balanceado; mayor = contrato = pozo | **PASS** | real | 0 descuadrados; mayor (2.1.02, periodo 1) **300.00** = contrato 100.00 × 3 = **300.00** = pozo de entregas **300.00** |
| P7·periodo 2 | Obligaciones del periodo 2 | **FAIL — B1** | real, sin dobles | periodo 2 `PROGRAMADO`; generar → **422 AP-CU21-04** (trazaId `38d896c5-9d23-40bf-bad9-15246e06887a`). **Aquí se corta el ciclo real** |
| Traza | `X-Request-Id` del cliente de punta a punta | **FAIL — B5** | real | aportes: sí (2 líneas); cabecera `trace_id` del evento `aportes.aporte_cobrado`: sí, igual al del cliente; consumo en nucleo-financiero: `traza=sin-traza` |

Fallos conocidos con los que el guion sale 0 (`ESPERADOS` en el script): P4b·verificación pública (B2), P6·acreditación (F3.L2.M02),
P7·periodo 2 (B1), Traza (B5). Cualquier otro resultado, o uno de estos que cambie (por ejemplo, un fix de EJEC-8), da ≠0 y obliga a
actualizar la lista y este reporte.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H0.S1.M1–M4 | Stack completo desde un clon sin `servicios.yml` | `rm despliegue/compose/servicios.yml; ciclo_central_stack.sh --bajar; ciclo_central_stack.sh` | PASS: `RC_BAJAR=0`, 0 contenedores, «compose perfil `todo`: 15 servicios», «semillas: filas antes de la vuelta 2 = 1846 · despues = 1846», «imagenes: 16», «servicios healthy: 16/16», «nginx /nginx-vivo -> 200», `RC=0` ([stack-arranque.txt](./evidencia/stack-arranque.txt)) |
| H1.S1.M1–M3, M5–M7 | P1, P2, P3, P5, P6 y repetibilidad | `python3 scripts/ciclo_central_recorrido.py` ×2 | PASS, RC 0 las dos, diff normalizado `rc=0` |
| H2.S1.M1 | Reporte | `python3 .claude/hooks/report_gate.py --self-test` | PASS «14 PASS, 0 FAIL» (1.ª vuelta) |
| H2.S1.M2 | Rama publicada (1.ª vuelta) | `git ls-remote` | `7086e060` |
| H3.S1.M1–M9 | Correcciones R5-01 a R5-11 | ver PLAN H3 | PASS |
| H3.S1.M10 | Rama publicada (2.ª vuelta) y aviso a la orquestadora | `git ls-remote origin claude/mvp-ejec5-punta-a-punta` | `3fca437f…` |

## A medias

### H1.S1.M4 — inicio + sorteo CU-60
- Qué anda: inicio con ≥75 %, re-aceptación N+1, compromiso, revelación verificada, 3 turnos, revelación repetida idéntica.
- Qué no anda: la verificación pública CU-61 (B2).
- Qué falta exactamente: que el dueño de `grupos` agregue la transacción de lectura a `Consultas.paqueteDelSorteo` y re-correr; P4b·verificación
  pública pasa a PASS solo con `verifica:true` y `ordenCoincide:true` (y entonces hay que sacarla de `ESPERADOS`). Con la regla nueva
  (orden por calificación crediticia) puede quedar sin objeto: lo decide negocio.
- Dónde quedó: `scripts/ciclo_central_recorrido.py` (`paso4b_sorteo`), rama `claude/mvp-ejec5-punta-a-punta`; corre y lo informa.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| P7·periodo 2 (B1) | BLOQUEADO para el ciclo real | EJEC-8 (según la orquestadora): un reloj que pase `PROGRAMADO → ABIERTO` |
| P6·acreditación | BLOQUEADO por diseño (P-14, F3.L2.M02) | proveedor de desembolsos contratado + webhook firmado |

## Bugs y hallazgos de backend (regla 80.4; NO corregidos)

| # | Clase | Hallazgo | Reproducción |
|---|---|---|---|
| B1 | `PRODUCT_BUG` | **Nadie abre los periodos 2..N.** Ningún servicio, trabajo ni regla del esquema escribe `grupos.periodo.estado = 'ABIERTO'`, y solo un periodo `ABIERTO` genera obligaciones (`GenerarObligacionesDelPeriodo.java:81`). El periodo 1 **no** está afectado: su cuota la crea `CU21AbrirPrimeraCuota` al consumir `grupo_iniciado`, y `periodoAdmitePago` admite `PROGRAMADO` (`servicios/grupos/.../ConsultasRepositorio.java:264-269`). | `POST /api/v1/aportes/periodos/{periodo2}/obligaciones` (ADMIN_PLATAFORMA) → `422 {"codigo":"AP-CU21-04","mensaje":"Solo un periodo ABIERTO genera obligaciones: este esta PROGRAMADO."}` · trazaId `38d896c5-9d23-40bf-bad9-15246e06887a` (en el log de aportes) |
| B2 | `PRODUCT_BUG` | **La verificación pública del sorteo nunca verifica**, y la respuesta filtra un mensaje interno (90.1.13). Causa (localizada por REV-5 en código): `servicios/grupos/.../aplicacion/Consultas.java:213` `paqueteDelSorteo` es la única lectura sin `@Transactional(readOnly = true)`. | `GET /api/v1/grupos/sorteos/{id}/paquete` → `422 {"codigo":"AP-DOM-01","mensaje":"conContexto exige una transaccion abierta: SET LOCAL fuera de una transaccion no fija nada"}` · trazaId `9f8b8743-0665-4846-a88b-76de6032b2b8` (grupos no registra ese 422 en su log) |
| B3 | `PRODUCT_BUG` (a confirmar con el dueño) | CU-28 cree el `saldoRetenido` del cliente: `DesembolsosController.java:104` → `CU28EmitirDesembolso.java:117`, sin comprobar retención (90.1.7, 91.3). | `POST /api/v1/desembolsos` con `true` → 201; con `false` → 422 `AP-CU28-04` |
| B4 | `PRODUCT_BUG` (menor) | Mojibake en `R-DES-01`: «idempotencia Ãºnica». | 2.ª orden viva → `409 {"codigo":"R-DES-01",…"Ãºnica."}` · trazaId `d8c8b4fd-9ab0-4bcd-aa67-6aee54310aeb` |
| B5 | `PRODUCT_BUG` (plataforma) | **La traza se pierde al consumir de Kafka.** Con el arreglo de NGINX, el `X-Request-Id` del cliente llega a aportes, y aportes lo publica como `trace_id` del evento (`Outbox.java:35-38`); pero `ConsumidorDeAportesKafka` (`servicios/nucleo-financiero/.../consumo/ConsumidorDeAportesKafka.java:52-57`) lo registra con `traza=sin-traza`. **Hipótesis no verificada:** el bean `RecordInterceptor<String,String>` (`plataforma/comun-mensajeria/.../InterceptorDeTrazaKafka.java:14`, `ConfiguracionMensajeria.java:48-52`) no queda conectado a la fábrica de listeners. No se tocó `plataforma/**`. | paso «Traza»: cabecera `trace_id:85cba161-e67e-4462-86dd-b7546dae3215` en el evento del pago `428786a2-…`; línea de nucleo-financiero: `ConsumidorDeAportesKafka [app=nucleo-financiero traza=sin-traza …] - aporte cobrado … (pago 428786a2-…) -> APLICADO` |
| O1 | `DECISION_REQUIRED` | La orden de desembolso queda `ENVIADA_A_PROVEEDOR` contra `ACH_INTERBANCARIA`, informado `activo:false`. | P6 |
| O2 | `DATA` | Los TOTP sembrados de los operadores de dev (incluido `+59171000091`) son `enc:v1:demo-…`: ningún operador sembrado inicia sesión (1.ª vuelta: `422 AP-CU04-03`; no re-ejercitado). Se usan 4 operadores sintéticos con TOTP real. | — |
| O3 | Observación | `aceptaContratos` del alta acepta cualquier UUID (`CU01RegistrarUsuario.java:150` solo exige lista no vacía). | P1 |
| O5 | Observación (91.1.5, preexistente) | El pozo con el que entregas fondea lo calcula aportes desde `obligacion_aporte` (`servicios/aportes/.../RecaudoRepositorio.java:14-38`), no desde el mayor. Hoy coinciden (300 = 300). | Cuadre |
| O6 | Observación | El asiento del aporte no guarda el `pagoId` (`origen_id` es otro id): el cruce asiento↔pago solo es posible por la glosa de texto. | Cuadre |
| O7 | Observación | Con el almacén caído, el gateway responde 504 con su cuerpo de Spring (`timestamp`, `path`, `error`), no el contrato de errores `{codigo, mensaje, trazaId}`. | P1, corrida final |
| O8 | Observación | Confirmar el OTP de alta dos veces con el mismo código responde 200 `verificada:true` (idempotente, sin segundo efecto). | P1 |

## Dinero (regla 91.6)

1. **Asientos generados** (P5, corrida final):
   ```text
   35 | PAGO | Aporte cobrado, pago 428786a2-1b55-4466-b700-93e789c7a519 | 100.00 | 100.00 | CUADRA
   36 | PAGO | Aporte cobrado, pago 065a5078-bbdc-4ec7-aa08-218d6e08dd67 | 100.00 | 100.00 | CUADRA
   37 | PAGO | Aporte cobrado, pago 7ad05333-feb7-4020-a24a-2f6eb8268423 | 100.00 | 100.00 | CUADRA
     asiento 35: 2.1.01 Dinero electrónico por pagar — usuarios  debe 100.00 haber   0.00 BOB
     asiento 35: 2.1.02 Dinero electrónico por pagar — grupos    debe   0.00 haber 100.00 BOB
     (36 y 37 con las mismas dos líneas)
   total del tramo: Σdebe=300.00 Σhaber=300.00
   ```
   P6 no genera asientos (`Σdebe=0 Σhaber=0`): el asiento `ENTREGA` nace al acreditarse (P6·acreditación).
2. **Idempotencia:** mismo aporte y misma clave → 200, mismo `pagoId`, `esNuevo:false`, 1 fila en `aportes.pago`; mismo aviso → `DUPLICADO`;
   mismo fondeo → mismo `entregaId`; misma orden → mismo `ordenId`. **No cubierto:** el mismo mensaje Kafka entregado dos veces.
3. **Cuadre**, contra el mayor:
   ```text
   SELECT count(*) FROM (… GROUP BY a.id HAVING sum(m.debe) <> sum(m.haber)) x            -> 0
   cobrado según el MAYOR (2.1.02, periodo 1)                                              -> 300.00
   esperado por contrato = montoAporte 100.00 x cupos 3                                    -> 300.00
   pozo que afirmó entregas (aportes lo calcula desde obligacion_aporte, O5)               -> 300.00
   ```
   Consultas completas en la evidencia, sección «Cuadre del mayor».
4. **Reversa:** **no ejercitada**.
5. **Redondeo:** no aplica (3 × 100.00 BOB, sin divisiones; cotización de recarga `gratuita:true`).

## Microservicios (regla 98.8)
1. **Saltos:** NGINX → gateway → {identidad, organizador, grupos, aportes, nucleo-financiero, entregas, transparencia}; grupos → tarifas
   (Kafka); grupos → aportes (`grupo_iniciado`, crea la cuota 1); aportes → grupos (admisibilidad, HTTP); aportes → nucleo-financiero
   (`aporte_cobrado`, asiento); entregas → aportes (recaudo); transparencia → grupos (paquete, falla: B2).
2. **Prueba de contrato:** no hay pruebas consumer-driven nuevas; cada ruta y cuerpo se verificó contra el OpenAPI del servicio.
3. **Duplicado:** por HTTP sí (Dinero §2); de mensaje Kafka, no.
4. **Caída del dependido:** solo el almacén de objetos (doble S3 fuera de la red → la foto no se guarda, 422/504, sin 500; vuelve a guardar al
   reconectar). No se apagó un servicio de negocio.
5. **Traza:** el `X-Request-Id` del cliente se conserva desde NGINX (cambio en `despliegue/nginx/aportaya.conf`) y llega a aportes y a la
   cabecera del evento; se pierde en el consumidor de nucleo-financiero (B5). El `trazaId` que devuelven los servicios es ahora el mismo
   id que mandó el cliente: es el que se cita en este reporte. El gateway no escribe log por pedido.
6. **Qué queda inconsistente si falla en el medio:** no ejercitado.

## Evidencia
- [stack-arranque.txt](./evidencia/stack-arranque.txt) — `rm servicios.yml`, `--bajar` (`RC_BAJAR=0`, 0 contenedores) y arranque completo
  (`real 5m39s`, `RC=0`). Los jars estaban al día en la caché de Gradle (`bootJar` 28 s); el build en frío lo midió REV-5 (7 m 28 s).
- [recorrido-20261202-012526.txt](./evidencia/recorrido-20261202-012526.txt), [recorrido-20261202-012621.txt](./evidencia/recorrido-20261202-012621.txt)
  — cada pedido con método, ruta, `X-Request-Id`, `Idempotency-Key`, cuerpo y respuesta enmascarados (teléfono, nombre, correo,
  documento, cuenta, tokens, código de enlace, OTP y `huellaDispositivo`). Barrido: 0 teléfonos, 0 correos, 0 nombres, 0 JWT, 0 `Bearer`,
  0 huellas, 0 códigos de enlace en claro.
- [diff-tablas.txt](./evidencia/diff-tablas.txt) — `norm()` + `diff` + `rc=0`, y el código de salida de las dos corridas (0 y 0).
- [mayor-vs-billetera.txt](./evidencia/mayor-vs-billetera.txt) — origen de los asientos y recargas (solo lectura, base limpia).
- Lint: `pyflakes scripts/ciclo_central_recorrido.py` sin hallazgos · `bash -n` del guion OK · `nginx -t` del `aportaya.conf` modificado: «syntax is ok».

## No cubierto
- **Contra doble** (declarado en el código y en la tabla, regla 65):
  - *Buzón de correo*: el OTP del alta se recupera del HMAC (pimienta **local**), solo lectura. Niveles: correcto, inválido (OTP
    equivocado → 422) y límite (OTP reusado → 200 idempotente).
  - *Almacén S3* (`adobe/s3mock` con alias `minio`; MinIO no se puede bajar desde este entorno). Niveles: correcto e inválido (fuera de la
    red → 422/504, sin 500), con recuperación medida al reconectar. Se desconecta de la red en vez de apagarlo porque el doble guarda en
    memoria y perdería el bucket que identidad crea al arrancar.
  - *Tiempo del enfriamiento* de la cuenta (24 h, sin reloj inyectable): `bloqueada_hasta = now() - 1 min`, después de observar el
    rechazo real `AP-CU28-02`.
  - *Pasarela `QR_INTEROP`* y *recarga de prueba*: dobles de dev del propio producto (#547/#549).
- Caída de un servicio de negocio, mensaje Kafka duplicado, reversa/contra-asiento, prueba de contrato y traza en colector OTel.
- Acreditación del desembolso y asiento `ENTREGA`.
- Las recargas de prueba (18 `ACREDITADA` en la base) no dejan asiento `RECARGA`; no se verificó si se contabilizan en el cierre diario.
  Pregunta abierta, no se afirma defecto.
- Las obligaciones se leen de la base (solo lectura): la única API que las lista (`GET /aportes/grupos/{id}/primera-cuota`) es solo
  para `SERVICIO_GRUPOS`.
- Saltos sin log por pedido (gateway, la consulta de admisibilidad en grupos): la traza no se puede verificar ahí por log.

## Desvíos del plan
- 1.ª vuelta: doble de apertura del periodo 1 **innecesario**, conclusión falsa sobre el corte del ciclo (R5-01). Corregido en H3.S1.M1.
- Orden P4a → P5 → P4b (el sorteo exige la 1.ª cuota, `AP-CU60-11`).
- Participantes por alta + KYC en cada corrida (tope de grupos `AP-CU69-15` con las cuentas sembradas); operadores sintéticos (O2).
- El aporte va por `/pagos` como pide el encargo, pero el canal lo fija el servidor (`BILLETERA_MOVIL`; `QR_INTEROPERABLE` → `AP-CU21-10`).
  La orden `QR_INTEROP` la abre el propio cobro (`SIM-…`) y el aviso se dispara con `POST /qr/simulador/avisos-de-pago`.
- Se tocó `despliegue/nginx/aportaya.conf` (autorizado por la orquestadora para R5-03): además de la directiva hizo falta un `map` en el
  contexto `http`, porque NGINX no tiene una forma en línea de «usar el entrante o generar uno».
- No se agregó colección a `postman/` (A1).

## Riesgos residuales y deuda
- Imágenes con un Dockerfile mínimo (mismas capas y libs nativas que `despliegue/Dockerfile`, sin `apt-get`, `wget` como shim de
  healthcheck), JVM a `-Xmx300m`: es un entorno de ensayo, no la imagen de TEST.
- El recorrido escribe precondiciones en la base de dev: contraseña de dev y dispositivo confiable (`clave_dev.py`), 4 operadores
  sintéticos y el doble del enfriamiento. Aborta si `app.entorno <> 'dev'`. Secretos en `/tmp/ciclo_central/secretos` (600).
- Respeta el `429` del limitador del gateway (`Retry-After` o 1 s, máx. 6 intentos) y lo deja escrito.
- El cambio de NGINX acepta el `X-Request-Id` del cliente tal cual. Un cliente podría mandar un valor arbitrario: conviene validar su
  formato en el borde (decisión de quien es dueño de `despliegue/`).

## Decisiones y ambigüedades
- A1 — ¿colección Postman además del guion? `postman/**` lo emite `generar_postman.py`. **Confirmar con Pablo.**
- A2, A3 — MinIO y buzón de correo como dobles en este entorno. Sin decisión pendiente.
- A4 — «aporte por QR_INTEROP en `/pagos`» contradice el contrato vigente (F1.L1.M11). Se siguió el contrato. **Confirmar con quien escribió el encargo.**
- A5 — Regla nueva (orquestadora, 2026-12-01): orden de cobro por calificación crediticia. P4b y B2 son del sorteo CU-60: **mecanismo a reemplazar**.
- B3 y O1 necesitan decisión del dueño de `entregas` y de negocio.
