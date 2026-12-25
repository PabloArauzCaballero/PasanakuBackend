> **AVANCE: 30 / 31 — 96,8 %.** (Conciliación 2026-12-07: H1.S1.M4 pasó de A MEDIAS a DESCARTADO — el sorteo CU-60 ya no existe por decisión de la orquestadora/ADR-059; B2 cubierto por `CU137DesempateSorteadoTest` 7/7; ver [evidencia](../2026-12-07-conciliacion-planes/evidencia/ejec5-h1s1m4-sorteo-grupos.txt).) Histórico previo: H1.S1.M4 quedaba A MEDIAS por B2 (grupos). El ciclo real llega hasta la **orden de desembolso** del turno 1, se corta en el **periodo 2** (B1) y el **reverso no deja contra-asiento** en el mayor (B7, nuevo).

# Reporte — EJEC5 · M-03 S2: recorrido de punta a punta del ciclo central del MVP (tercera vuelta, tras la 2.ª revisión de REV-5)

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec5-punta-a-punta` (desde `dev` `da44e755`)
- Revisiones atendidas: REV-5 (`docs/trabajo/2026-12-01-rev5-punta-a-punta/INFORME.md`, rama `claude/mvp-rev5-punta-a-punta`), 1.ª vuelta (@ 9684980b, R5-01..R5-11) y 2.ª vuelta (@ 38538258, R5-12..R5-16).
- **Peldaño (regla 30): `TESTED`.** Se ejercitó el camino real NGINX → gateway → servicios → Postgres/Kafka, con persistencia comprobada, y también:
  la caída de un dependido (S3; transparencia en la mutación), una reversa y un id de traza inválido. **No** se ejercitaron: la caída de un
  servicio de dinero, un mensaje Kafka duplicado ni pruebas de contrato. Por eso no alcanza `VERIFIED` (98.8).

## Cómo se corre (desde un clon limpio)

```bash
bash despliegue/ensayos/ciclo_central_stack.sh      # genera servicios.yml, jars, imagenes, infra, esquema y semillas (x2, por conteo), topicos,
                                                   # cuentas de servicio (corta si fallan), doble S3, 15 servicios + gateway + NGINX (corta si NGINX != 200)
python3 scripts/ciclo_central_recorrido.py         # RC 0 si cada paso da PASS, o el fallo conocido con su FIRMA exacta; RC != 0 ante cualquier cambio
python3 scripts/ciclo_central_recorrido.py --mutar transparencia   # prueba del guion: apaga un dependido; tiene que dar RC != 0
bash despliegue/ensayos/ciclo_central_stack.sh --bajar
```

## Tabla paso → veredicto

- **Corrida final:** [recorrido-20261202-021246.txt](./evidencia/recorrido-20261202-021246.txt), RC 0.
- **Corrida anterior:** [recorrido-20261202-021112.txt](./evidencia/recorrido-20261202-021112.txt), RC 0. Da la misma tabla normalizada y las mismas firmas; [diff-tablas.txt](./evidencia/diff-tablas.txt) pega el comando y los dos `rc=0`.
- **Mutación:** con `--mutar transparencia` el guion sale **RC 1** ([mutacion/](./evidencia/mutacion/)). La verificación pública da **500** en vez del 200 conocido, y el guion lo marca como `DESVIO … con OTRA firma`.

| Paso | Qué | Veredicto | Real / doble | Evidencia (literal resumida) |
|---|---|---|---|---|
| P1 | Alta CU-01 (OTP de correo) + 5 fotos + KYC aprobado por OFICIAL_CUMPLIMIENTO | **PASS** | real; buzón y S3 contra doble | alta 202 → `APROBADA`. Rechazos: aprobar sin fotos **422 AP-CU01-09**; decide una participante **403**. Buzón: OTP equivocado **422**; OTP reusado **200** (idempotente). S3 fuera de la red: no guarda y no da 500 (422 o 504 del gateway); vuelve a guardar cuando el almacén vuelve |
| P2 | Habilitación de organizador + `POST /grupos` CU-20 | **PASS** | real | 202 → `ABIERTO_A_INSCRIPCION`; `cupos: 2` **400** |
| P3 | CU-68/69 hasta ≥75 % | **PASS** | real; altas con buzón y S3 contra doble | 3/4 OCUPADO; iniciar con 2/4 **422 AP-CU69-16** |
| P4a | `POST /grupos/{id}/inicio` + reglamento N+1 | **PASS** | real | `CONFORMADO`, 3 cupos / 3 periodos; sortear antes de la 1.ª cuota **422 AP-CU60-11** |
| P5 | Aportes CU-21 `POST /aportes/obligaciones/{id}/pagos` ×3, duplicado, aviso `QR_INTEROP` | **PASS** | real, sin dobles (solo las pasarelas de dev del producto) | periodo 1 `PROGRAMADO`; cuota 1 creada por `grupo_iniciado` (el guion la espera por condición); 3/3 `PAGADO`; duplicado → mismo `pagoId`, `esNuevo:false`, 1 fila; avisos PROCESADO×3, DUPLICADO; orden desconocida **422 AP-CU100-11**; canal QR **422 AP-CU21-10**; sin clave **400** |
| P4b | Sorteo CU-60 (**mecanismo a reemplazar**: la regla nueva ordena por calificación crediticia) | **PASS** | real | compromiso 201; revelación `verificado:true`, 3 turnos; 2.ª revelación idéntica; sorteo inexistente **422 AP-CU60-02** |
| P4b·verificación pública | CU-61 | **FAIL — B2** | real | firma: `GET /publico/sorteos/{id}/verificacion 200 verifica=False metodo=NO_DISPONIBLE ordenCoincide=False; GET /grupos/sorteos/{id}/paquete 422 AP-DOM-01` |
| P6·cuenta | CU-18 | **PASS** | real | 201 → `VERIFICADA`, `disponible:false` (enfriamiento); cuenta a nombre de otra persona **422 AP-CU18-01** |
| P6 | CU-22 pozo → autorización → ejecución; CU-28 `POST /desembolsos` | **PASS** | real; el tiempo del enfriamiento contra doble | `FONDEADO` pozo 300.00 = confirmado 300.00. Autoriza riesgos; TESORERIA y el beneficiario **403**. Ejecución **410** (retirada en el contrato). Orden 201 `ENVIADA_A_PROVEEDOR`; misma clave → mismo `ordenId`. Rechazos: 2.ª orden **409 R-DES-01**; cuenta en enfriamiento **422 AP-CU28-02**; `saldoRetenido:false` **422 AP-CU28-04** |
| P6·acreditación | Desembolso `ACREDITADA` + asiento `ENTREGA` | **BLOCKED** (por diseño) | — | firma: `orden=ENVIADA_A_PROVEEDOR entrega=AUTORIZADA; POST /desembolsos/{id}/respuesta 410 AP-CU28-08` (F3.L2.M02) |
| Cuadre | Solo el mayor | **PASS** | real | 0 asientos descuadrados; 2.1.02 de los asientos `PAGO` del grupo (`asiento_contable.grupo_id`, sin glosa) **300.00** = contrato `Decimal("100.00") × 3` **300.00** = pozo de entregas **300.00** |
| P7·periodo 2 | Obligaciones del periodo 2 | **FAIL — B1** | real, sin dobles | firma: `POST /aportes/periodos/{id}/obligaciones 422 AP-CU21-04 periodo2=PROGRAMADO` (trazaId `6348885a-1e66-459d-af80-e2834baadcd7`). **Aquí se corta el ciclo real** |
| Traza | `X-Request-Id` del cliente de punta a punta | **FAIL — B5** | real | firma: `aportes=si kafka=si nucleo=sin-traza`. (1) El rechazo de aportes devuelve `trazaId` = id enviado. (2) La cabecera `trace_id` del evento es el id del pago. (3) nucleo-financiero registra el consumo de ese pago con `traza=sin-traza` |
| Traza·id inválido | R5-12 | **PASS** | real | `X-Request-Id: rev5-no-es-uuid` → alta **202** (antes **500**). El rechazo lleva un `trazaId` propio de NGINX, no el reflejado. Un id de 32 hex se acepta y se normaliza |
| Reversa | 91.6.4, cuatro ojos | **FAIL — B7** (nuevo) | real | firma: `solicitar 201; misma persona 422 AP-CU14-02; otra persona 201; otra vez 422 AP-CU14-05; reverso=EJECUTADO; espejo en billetera=1; contra-asientos en el mayor=0`. El asiento original sigue en pie |

`ESPERADOS` (en el script) fija estado **y firma** de B2, P6·acreditación, B1, B5 y B7. El guion sale 0 si cada paso da PASS o falla exactamente así. Sale ≠0 si algo cambia: un 500 en un paso conocido, un sub-resultado distinto o un defecto que se arregle.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H0.S1.M1–M4 | Stack completo desde un clon sin `servicios.yml` | `rm servicios.yml; ciclo_central_stack.sh --bajar; ciclo_central_stack.sh` | `RC_BAJAR=0`, 0 contenedores, «semillas: filas antes de la vuelta 2 = 1846 · despues = 1846», «servicios healthy: 16/16», «nginx /nginx-vivo -> 200», `real 4m7s`, `RC=0` ([stack-arranque.txt](./evidencia/stack-arranque.txt)) |
| H1.S1.M1–M3, M5–M7 | P1, P2, P3, P5, P6, repetibilidad | recorrido ×2 | RC 0 y 0; diff `rc=0` |
| H2.S1.M1–M2 | Reporte y rama (1.ª vuelta) | `report_gate.py --self-test`; `git ls-remote` | 14 PASS; `7086e060` |
| H3.S1.M1–M10 | Correcciones R5-01..R5-11 | ver PLAN H3 | `3fca437f` / `b67755c1` |
| H4.S1.M8 | Rama publicada (3.ª vuelta) y aviso | `git ls-remote origin claude/mvp-ejec5-punta-a-punta` | `e7265bbe` |
| H4.S1.M1–M7 | Correcciones R5-12..R5-16 y R5-05 | ver PLAN H4 | id inválido 202; mutación RC 1; sin `.env` `RC=9`; `Decimal`; cuadre solo con el mayor; reversa ejercitada; `ci_pasos.sh` «FALLOS: ninguno» ([ci_pasos.txt](./evidencia/ci_pasos.txt)) |

## A medias

### H1.S1.M4 — inicio + sorteo CU-60
- Qué anda: inicio, reglamento N+1, compromiso, revelación verificada, turnos.
- Qué no anda: la verificación pública CU-61 (B2).
- Qué falta: que el dueño de `grupos` agregue la transacción de lectura a `Consultas.paqueteDelSorteo` y volver a correr. Si sale PASS, la
  entrada de `ESPERADOS` hace que el guion dé ≠0 hasta que se saque. Con la regla nueva (orden por calificación crediticia) el sorteo
  puede quedar sin objeto; lo decide negocio.
- Dónde quedó: `scripts/ciclo_central_recorrido.py` (`paso4b_sorteo`), en esta rama.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| P7·periodo 2 (B1) | BLOQUEADO para el ciclo real | EJEC-8: un reloj que pase `PROGRAMADO → ABIERTO` |
| Traza (B5, B6) y validación Java del id | BLOQUEADO (plataforma, fuera de mi alcance) | EJEC-12 (`Traza.normalizar`, patrón de log); el consumidor Kafka |
| P6·acreditación | BLOQUEADO por diseño (P-14, F3.L2.M02) | proveedor de desembolsos + webhook firmado |
| Reversa (B7) | BLOQUEADO | dueño de `nucleo-financiero`: contra-asiento del reverso |

## Bugs y hallazgos de backend (regla 80.4; NO corregidos)

| # | Clase | Hallazgo | Reproducción |
|---|---|---|---|
| B1 | `PRODUCT_BUG` | **Nadie abre los periodos 2..N.** Ningún servicio, trabajo ni regla del esquema escribe `grupos.periodo.estado = 'ABIERTO'`, y `GenerarObligacionesDelPeriodo.java:81` exige `ABIERTO`. El periodo 1 no está afectado: `CU21AbrirPrimeraCuota` crea la cuota al consumir `grupo_iniciado`, y `ConsultasRepositorio.java:264-269` admite pagar con el periodo `PROGRAMADO`. | `POST /api/v1/aportes/periodos/{periodo2}/obligaciones` (ADMIN_PLATAFORMA) → `422 AP-CU21-04` · trazaId `6348885a-1e66-459d-af80-e2834baadcd7` |
| B2 | `PRODUCT_BUG` | La verificación pública del sorteo nunca verifica, y la respuesta filtra un mensaje interno. `Consultas.java:213` `paqueteDelSorteo` corre sin `@Transactional(readOnly = true)`. | `GET /api/v1/grupos/sorteos/{id}/paquete` → `422 {"codigo":"AP-DOM-01","mensaje":"conContexto exige una transaccion abierta…"}` · trazaId `83f6e7fd-b2e0-480a-85d5-5c4f50f227be` |
| B3 | `PRODUCT_BUG` (a confirmar) | CU-28 cree el `saldoRetenido` que manda el cliente: `DesembolsosController.java:104` → `CU28EmitirDesembolso.java:117` (reglas 90.1.7 y 91.3). | `true` → 201; `false` → 422 `AP-CU28-04` |
| B4 | `PRODUCT_BUG` (menor) | El mensaje de `R-DES-01` llega con mojibake: «Ãºnica». | 409 · trazaId `b5dc6d2b-518e-49c8-a8b0-24f76dc1972c` |
| B5 | `PRODUCT_BUG` (plataforma) | La traza se pierde al consumir de Kafka. El evento trae `trace_id` (`Outbox.java:35-38`), pero `ConsumidorDeAportesKafka.java:52-57` (nucleo-financiero) registra `traza=sin-traza`. **Hipótesis no verificada:** `InterceptorDeTrazaKafka` (`RecordInterceptor<String,String>`, `InterceptorDeTrazaKafka.java:14`; `ConfiguracionMensajeria.java:48-52`) no queda conectado a la fábrica de listeners. | paso «Traza»: `trace_id = da85acc5-…` en el evento del pago `11bcdd6e-…`; consumo con `traza=sin-traza` |
| B6 | `PRODUCT_BUG` (plataforma; lo corrige EJEC-12) | El patrón de log escribe `%n` literal (`plataforma/comun-web/src/main/resources/logback-spring.xml:11`). Sin salto de línea, `docker logs` retiene el último evento: contar líneas de log no es determinista. El guion ya no depende de eso. | REV-5: 0 líneas y, un minuto después, 2 |
| B7 | `PRODUCT_BUG` (dinero, nuevo) | **El reverso no deja contra-asiento en el mayor.** Con cuatro ojos correctos, `POST /billetera/reversos/{id}/autorizacion` → 201 `EJECUTADO` y crea la transacción espejo en la billetera, pero `asiento_contable` no recibe nada. Esperé 45 s por condición. `CU14ReversarTransaccion.java` no escribe ningún asiento. La billetera y el mayor quedan divergentes (reglas 91.1.3 y 91.1.5). | paso «Reversa»: reverso del aporte `11bcdd6e-…` → `reverso=EJECUTADO; espejo en billetera=1; contra-asientos en el mayor=0` |
| R5-12 | Corregido aquí (borde) / Java en EJEC-12 | El id de traza del cliente se valida en NGINX: solo UUID o 32 hex; si no, `$request_id`. La validación del lado Java (`Traza.normalizar`) es de EJEC-12. | `rev5-no-es-uuid` → 202 (antes 500 AP-INT-01) |
| O1 | `DECISION_REQUIRED` | La orden queda `ENVIADA_A_PROVEEDOR` contra `ACH_INTERBANCARIA`, que está `activo:false`. | P6 |
| O2 | `DATA` | Los TOTP sembrados de los operadores (incluido `+59171000091`) son marcadores `enc:v1:demo-…`: ningún operador sembrado inicia sesión. Uso 5 operadores sintéticos. | 1.ª vuelta: `422 AP-CU04-03` |
| O3 | Observación | `aceptaContratos` del alta acepta cualquier UUID (`CU01RegistrarUsuario.java:150`). | P1 |
| O5 | Observación (91.1.5) | El pozo de entregas lo calcula aportes desde `obligacion_aporte` (`RecaudoRepositorio.java:14-38`). Hoy coincide con el mayor. | Cuadre |
| O7 | Observación (98.2.4) | Ante un dependido caído, el gateway responde 504 o 500 con el cuerpo de Spring (`timestamp`, `path`, `error`) y no con el contrato de errores. Con transparencia caída, la verificación pública da **500**. | P1; mutación |
| O8 | Observación | Confirmar dos veces el OTP del alta con el mismo código → 200 (idempotente). | P1 |

## Dinero (regla 91.6)
1. **Asientos (P5, corrida final):**
   ```text
   38 | PAGO | Aporte cobrado, pago 11bcdd6e-cf26-4fa3-800d-c78636be7ab8 | 100.00 | 100.00 | CUADRA
   39 | PAGO | Aporte cobrado, pago 40585efa-4eb4-4699-9809-7e0001e086d9 | 100.00 | 100.00 | CUADRA
   40 | PAGO | Aporte cobrado, pago e435a103-5df4-4cdc-9a0b-d6bb9ecc56e4 | 100.00 | 100.00 | CUADRA
     cada uno: 2.1.01 usuarios debe 100.00 / 2.1.02 grupos haber 100.00 (BOB)
   total del tramo: Σdebe=300.00 Σhaber=300.00
   ```
   P6 no genera asientos: el de la entrega nace con la acreditación (P6·acreditación).
2. **Idempotencia (por HTTP).** Mismo aporte → mismo `pagoId` y 1 fila. Mismo aviso → `DUPLICADO`. Mismo fondeo → mismo `entregaId`. Misma orden → mismo `ordenId`. El reverso no se autoriza dos veces (422 AP-CU14-05). **No cubierto:** un mensaje Kafka duplicado.
3. **Cuadre, solo con el mayor:**
   ```sql
   SELECT count(*) FROM (… GROUP BY a.id HAVING sum(m.debe) <> sum(m.haber)) x;                                  -- 0
   SELECT coalesce(sum(m.haber) - sum(m.debe), 0) FROM nucleo_financiero.asiento_contable a JOIN … movimiento_contable m …
     JOIN … cuenta_contable c … WHERE a.origen_tipo = 'PAGO' AND a.grupo_id = '<grupo>' AND c.codigo = '2.1.02';     -- 300.00
   ```
   Contrato: `Decimal("100.00") × 3` → `300.00`. Pozo de entregas: `300.00`. No hay `float` para dinero (91.1.1).
4. **Reversa:** ejercitada; **FAIL por B7**. Hay reverso `EJECUTADO` y espejo en la billetera, pero 0 contra-asientos en el mayor.
5. **Redondeo:** no aplica (3 × 100.00, sin divisiones).

## Microservicios (regla 98.8)
1. **Saltos:**
   - NGINX → gateway → {identidad, organizador, grupos, aportes, nucleo-financiero, entregas, transparencia}.
   - Por Kafka: grupos → tarifas; grupos → aportes (`grupo_iniciado`); aportes → nucleo-financiero (`aporte_cobrado`).
   - Por HTTP: aportes → grupos; entregas → aportes; transparencia → grupos (falla, B2).
2. **Contrato:** cada ruta y cuerpo se verificó contra el OpenAPI de su servicio; no hay pruebas consumer-driven nuevas.
3. **Duplicado:** por HTTP sí; un mensaje Kafka duplicado, no.
4. **Caída del dependido:**
   - S3: fuera de la red, sin 500; se recupera al volver.
   - Transparencia (mutación): la verificación pública da 500, el guion lo detecta y sale RC 1.
   - No se apagó un servicio de dinero.
5. **Traza:** ver el paso «Traza». El `trazaId` que se cita es el id que viajó.
6. **Qué queda inconsistente si algo falla a mitad de camino:** tras un reverso, la billetera queda revertida y el mayor no (B7). El resto no se ejercitó.

## Evidencia
- [stack-arranque.txt](./evidencia/stack-arranque.txt): bajada y arranque completo desde cero. Gradle tenía los jars al día en caché; el build en frío de REV-5 tardó 7 m 28 s.
- [stack-cuentas-sin-clave.txt](./evidencia/stack-cuentas-sin-clave.txt): sin los `.env` de las cuentas de servicio, 4 `ERROR` y `RC=9` antes de arrancar los servicios (R5-14).
- [recorrido-20261202-021112.txt](./evidencia/recorrido-20261202-021112.txt), [recorrido-20261202-021246.txt](./evidencia/recorrido-20261202-021246.txt), [mutacion/](./evidencia/mutacion/): cada pedido enmascarado. Barrido sobre los tres archivos: 0 teléfonos, 0 correos, 0 JWT, 0 huellas, 0 códigos de enlace.
- [diff-tablas.txt](./evidencia/diff-tablas.txt): tabla y firmas normalizadas, `rc=0` ×2, códigos de salida 0 / 0 / 1 (mutación) y el DESVIO de la mutación.
- [ci_pasos.sh](./evidencia/ci_pasos.sh) (copiado de la rama de EJEC-7) y [ci_pasos.txt](./evidencia/ci_pasos.txt): 15 pasos `exit=0`, «FALLOS: ninguno».
- [mayor-vs-billetera.txt](./evidencia/mayor-vs-billetera.txt): consultas de solo lectura de la vuelta anterior.
- Lint: `pyflakes` limpio · `bash -n` OK · `nginx -t` «test is successful».

## No cubierto
- **Contra doble** (declarado en el código y en la tabla, regla 65):
  - buzón de correo: OTP recuperado del HMAC local. Probado: correcto, equivocado (422) y reusado (200).
  - S3 (`adobe/s3mock` con alias `minio`). Probado: correcto, y fuera de la red (sin 500) con recuperación.
  - tiempo del enfriamiento: `bloqueada_hasta = now() - 1 min`, después de observar el rechazo real `AP-CU28-02`.
  - pasarelas de dev del producto (`QR_INTEROP`, recarga de prueba).
- La caída de un servicio de dinero, un mensaje Kafka duplicado, pruebas de contrato y la traza en un colector OTel.
- Las recargas de prueba no dejan asiento `RECARGA`; no verifiqué el cierre diario. Es una pregunta abierta, no un defecto afirmado.
- Las obligaciones se leen de la base (solo lectura), porque `GET /aportes/grupos/{id}/primera-cuota` es solo para `SERVICIO_GRUPOS`.
- Las otras rutas de identidad que hacen `UUID.fromString(traza)` (R5-12) solo quedan protegidas por el borde; la validación Java es de EJEC-12.

## Desvíos del plan
- 1.ª vuelta: el doble de apertura del periodo era innecesario y la conclusión, falsa (R5-01). Corregido.
- 2.ª vuelta: el arreglo de NGINX abrió R5-12 y `ESPERADOS` comparaba solo la palabra del veredicto (R5-13). Corregido en H4.
- El orden quedó P4a → P5 → P4b porque el sorteo exige la 1.ª cuota (`AP-CU60-11`). Participantes por alta + KYC; operadores sintéticos (5).
- El aporte va por `/pagos` como pide el encargo, pero el canal lo fija el servidor. La orden `QR_INTEROP` la abre el propio cobro.
- Toqué `despliegue/nginx/aportaya.conf` con autorización de la orquestadora: un `map` con regex y la directiva `proxy_set_header`.
- Tomé `ci_pasos.sh` de la rama de EJEC-7 y lo copié en `evidencia/`, porque no está en `dev`.

## Riesgos residuales y deuda
- Las imágenes salen de un Dockerfile mínimo y las JVM corren a 300 MB: es un entorno de ensayo, no la imagen de TEST.
- El recorrido escribe precondiciones en la base de dev: contraseña de dev, dispositivo confiable, 5 operadores sintéticos y el doble del enfriamiento. Aborta si la base no es dev.
- Cada corrida deja un reverso ejecutado en la base de dev (B7 hace que el mayor no lo refleje).
- `--mutar transparencia` apaga y vuelve a prender el contenedor `aportaya-transparencia`: es solo para el stack local.

## Decisiones y ambigüedades
- A1: ¿una colección de Postman además del guion? **Confirmar con Pablo.**
- A4: «aporte por QR_INTEROP en `/pagos`» contradice el contrato vigente; seguí el contrato. **Confirmar con quien escribió el encargo.**
- A5: con la regla nueva (orden por calificación crediticia), el sorteo es un mecanismo a reemplazar.
- B3, B7 y O1 necesitan decisión del dueño del servicio y de negocio.
