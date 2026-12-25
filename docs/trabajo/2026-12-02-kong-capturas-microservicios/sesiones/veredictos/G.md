# Veredicto — Lote G (Kafka y Schema Registry, H5.S1) — REV-G

> **VEREDICTO: FAIL — 0 / 2 microtareas en PASS.** H5.S1.M1 FAIL (inventario incompleto) · H5.S1.M2 FAIL
> (dos eventos con payload literal descartados en silencio, sin esquema ni hallazgo). Lo re-ejecutado del registro
> (180/180 BACKWARD, idempotencia, 3 niveles, 0 deriva) reproduce; el defecto está en lo que **no** aparece.

- Fecha: 2026-12-03 · Rama revisada: `claude/kong-g-schema-registry` @ `7f4a04440` · PR #577 (draft, sin cambiar).
- Entorno del revisor: `dockerd` 29.9.3 local; `cp-kafka:7.7.1` y `cp-schema-registry:7.7.1` tirados de
  `mirror.gcr.io` y re-etiquetados; compose real `despliegue/compose/base.yml`. Registry **vacío** al empezar (`[]`).
- No se tocó código de producto. Solo este archivo.

## Tabla

| ID | Veredicto | Comando (revisor) | Salida recortada | Motivo |
|---|---|---|---|---|
| H5.S1.M1 broker | PASS | `docker compose -f despliegue/compose/base.yml --profile base --profile esquemas up -d --wait kafka schema-registry` · `bash despliegue/host/crear-topicos.sh aportaya-kafka` · `docker exec aportaya-kafka kafka-topics --bootstrap-server kafka:9092 --list` | `Container aportaya-kafka Healthy` · `rc=0, topicos aportaya.* existentes: 334 de 334` · `336` líneas, internos `__consumer_offsets` `_schemas`, 52 `.DLT`; `diff` contra `evidencia/H5.S1.M1-kafka-topics-list.txt` → **IDENTICO** | La lista del broker reproduce byte a byte. |
| H5.S1.M1 script | PASS | `python3 evidencia/H5.S1.M1-inventariar.py <mi lista>` · `grep -c '^\| \`aportaya' inventario/kafka.md` | `TOTAL aportaya.*=334 · DLT=52 · con consumidor=52 · sin cita de productor=4 · tipos en el codigo=279` · `334` | Reproduce. |
| H5.S1.M1 muestreo citas | PASS | script propio (scratch) que abre cada `archivo:línea` de productor y consumidor, verifica que la línea (±2) contenga el tipo / el tópico / `SUFIJO_COLA_MUERTA`, que el dueño = prefijo del tipo y que «ninguno» no tenga `@KafkaListener` | muestra 1 de cada 13: `muestra=26 ok=26 bad=0`; corrida completa: `334 ok=333`, el único aviso es `ConsumidorDeAsientosKafka.java:45` que cita el `@KafkaListener(` y el tópico está 4 líneas abajo (aceptable) | Citas y dueños correctos en la muestra. |
| H5.S1.M1 G-1 | PASS | `grep -rn 'derecho_cedido\|sorteo_revelado' servicios plataforma` (sin `/test/`) + búsqueda de `"entregas.(derecho\|cesion\|turno_vendido)"` y `"grupos.sorteo…"` | solo `ConsumidorDeCesionesKafka.java:46`, `AplicarCesionDeDerecho.java` (javadoc), `ConsumidorDeHechosConsultadosKafka.java:53`, `AvisosConsultados.java` (constante de consumidor) y `application.yml` | Confirmado: se consumen y nadie los publica. |
| **H5.S1.M1 completitud** | **FAIL** | `grep -rhoPz 'new EventoDominio\(\s*"[a-z_]+\.[a-z_]+"' servicios/*/src/main \| … \| comm -23 - <tópicos del inventario>` | `plan.vencido` · `riesgo.evento_registrado` · `seguridad.incidente_detectado` · `seguridad.incidente_reportado` · `seguridad.plazo_reporte_vencido` · `seguridad.titulares_notificados` (emitidos en `CU54EscalarPlanesVencidos.java:103`, `CU54RegistrarRiesgoOperativo.java:114`, `CU55GestionarIncidente.java:114`…); `grep -c` en `inventario/kafka.md` y en la lista del broker → `0`; `base.yml:188 KAFKA_AUTO_CREATE_TOPICS_ENABLE: "false"` | **Seis tipos que `cumplimiento` publica por outbox no están en el inventario ni tienen tópico en el broker.** Con auto-create apagado, el relevo publicaría a un tópico inexistente. Es exactamente lo que M1 tenía que encontrar y no figura ni como fila ni como hallazgo (G-1..G-3). Además el M2 **sí** les registró esquema (`aportaya.plan.vencido-value`, etc.): M1 y M2 se contradicen. |
| **H5.S1.M1 fantasma** | **FAIL** | `sed -n 42p servicios/aportes/.../ConsumidorDeTransaccionesReversadasKafka.java` | `public static final String METRICA = "aportes.reversas";` — fila del inventario: `` `aportaya.aportes.reversas` \| aportes \| …:42 (literal) `` | Es el nombre de una **métrica**, no un tipo de evento: el inventario declara un productor que no existe. G-2 solo lista dos fantasmas; este es un tercero (el resto de las filas `(literal)` revisadas son emisiones reales). |
| H5.S1.M2 deriva | PASS | `python3 scripts/registrar_esquemas.py extraer --verificar` | `180 esquemas en el codigo, 180 en disco, 0 con deriva` · exit=0 | Reproduce (pero ver fila «silencios»: la verificación es ciega a lo que el extractor descarta). |
| H5.S1.M2 registro ×2 | PASS | `no_proxy='*' python3 scripts/registrar_esquemas.py registrar --registry http://172.18.0.3:8081` (IP del contenedor en `aportaya-interna`), dos veces | 1ª y 2ª: `registrar: 180/180 subjects registrados con BACKWARD`; `diff <(grep ^OK 1a) <(grep ^OK 2a)` → **IDS_IDENTICOS** | Idempotencia reproducida. |
| H5.S1.M2 config | PASS | `curl $R/subjects` + `curl $R/config/<s>` para cada subject · `curl $R/config` | `180` subjects, iguales a `H5.S1.M2-subjects.json` (`True`); `BACKWARD=180 otros=0`; global `{"compatibilityLevel":"BACKWARD"}` | |
| H5.S1.M2 3 niveles | PASS | Sobre **otro** subject que el del ejecutor (`aportaya.aportes.periodo_recaudado-value`, copia de prueba `prueba-revg.…`, borrada al final) | correcto: `POST …/versions` mismo esquema → `{"id":5}`, versiones `[1]` · límite (campo opcional `observacion_revg`): `is_compatible:true`, copia → `{"id":181}`, `[1,2]` · inválido a (quitar `grupoId` requerido) → `HTTP 409 PROPERTY_REMOVED_FROM_CLOSED_CONTENT_MODEL` · inválido b (`grupoId` string→integer) → `HTTP 409 TYPE_CHANGED` · real intacto `[1]` | Los tres niveles reproducen. |
| **H5.S1.M2 silencios** | **FAIL** | copia instrumentada del extractor en scratch (mismo código, solo imprime en los `continue` mudos de `extraer()`: `except ValueError`, `len(args) != 5`, `not TIPO.match`) | `SILENCIO args=7 servicios/entregas/.../CU18RegistrarCuentaDestino.java:127 "entregas.cuenta_destino_registrada"` · `SILENCIO args=6 servicios/identidad/.../EnrolarTotp.java:110 "identidad.factor_enrolado"` | Ambos tienen **`Map.of` literal estable** (`usuarioId`, `numeroEnmascarado`, `entidad` / `usuarioId`); un comentario `//` con comas dentro de la llamada rompe `_argumentos` y el evento se **salta sin esquema y sin hallazgo** (no están en `H5.S1.M2-sin-payload-estable.txt`). Contradice la regla del lote («si no tiene payload estable se registra como hallazgo») y el ADR («los tipos sin payload estable no se registran: quedan como hallazgo»): acá ni una cosa ni la otra, y `extraer --verificar` no lo puede detectar. `entregas.cuenta_destino_registrada` es un evento de cuenta bancaria de beneficiario (regla 90.5). |
| H5.S1.M2 muestreo esquemas | PASS | 11 esquemas contra su `new EventoDominio(… Map.of(…))`: `aportes.periodo_recaudado`, `aportes.conciliacion_ejecutada`, `cumplimiento.kyc_revisado`, `cumplimiento.uif_declaracion_recibida`, `erp.periodo_cerrado`, `grupos.propuesta_materializada`, `notificaciones.recordatorio_debido`, `nucleo_financiero.qr_emitido`, `organizador.desempeno_evaluado`, `publicidad.impresion_registrada`, `tarifas.tarifario_en_preaviso`, + `identidad.aviso_de_acceso_solicitado` (2 sitios) | 12/12: claves **idénticas** al `Map.of`; todo campo tipado `string` sale de `.toString()`, `.name()` o constante `static final String` (p. ej. `CANAL_DEL_AVISO = "CORREO"`); el resto `{}` | Ningún esquema inventado ni discordante. Observación: el extractor deja `{}` en salidas claramente `string` (`Integer.toString`, `toPlainString`, `DateTimeFormatter.format`): conservador, no incorrecto. |
| H5.S1.M2 «48 sin payload» | PASS con observación | `wc -l` y `awk` sobre `H5.S1.M2-sin-payload-estable.txt`; cruce con los esquemas | 48 líneas: 27 tipos nombrados + **21 sitios «(tipo calculado)»** sin nombre de tipo; ninguno de los 27 tiene esquema (sin solapamiento) | Declarados como hallazgo, no adivinados. Pero «48 **tipos**» (entrega, ADR) es impreciso: son 48 **sitios**; los tipos sin esquema detrás de esos 21 sitios no se enumeran (p. ej. `organizador.tarea_completada/fallida` en `CU96EjecutarTarea.java:185`). |
| Licencia | PASS (declarada) | WebFetch: `github.com/confluentinc/schema-registry/blob/v7.7.1/README.md`, `raw…/v7.7.1/LICENSE-ConfluentCommunity`, `github.com/Aiven-Open/karapace`; `docker pull ghcr.io/aiven-open/karapace:{4.1.0,latest}` | ver «Licencia» abajo; pull → `Forbidden (agent proxy: no rule or network setting allows this host)` | Licencia correctamente descrita. Karapace: compatibilidad de API **por documentación**, runtime `BLOCKED` también para el revisor. El ADR-064 sigue diciendo «pendiente de la confirmación de Pablo» aunque la decisión se tomó el 2026-12-03 13:20 UTC (`lote-G.md`): hay que actualizarlo (no es FAIL del ejecutor: su último commit es de 12:45 UTC). |
| Alcance | PASS | `git diff --name-only $(git merge-base HEAD origin/claude/nice-mayer-29szbv) HEAD` | 196 archivos: 180 en `contratos/esquemas-eventos/`, `despliegue/compose/base.yml`, `despliegue/infra.yml` (solo `mensajeria.schema_registry`), ADR-064, `evidencia/H5.S1.*` (7), `inventario/kafka.md`, `entregas/G.md`, `pedidos/G.md`, `scripts/registrar_esquemas.py`, `_Arquitectura.md` (+1 fila), `planes/00 Plan maestro.md` (57→58 ADR). `-- plataforma/comun-mensajeria servicios` → **0**. Binarios de captura agregados: 0. Patrones de secreto en el diff: 0. `python3 scripts/verificar_boveda.py` → `TODO OK` exit=0 | Los dos archivos fuera de lista son los que exige la bóveda para un ADR nuevo; nada más fuera de alcance. Nit: `infra.yml` dice «(H5.S1, ADR-060)», el ADR es el **064**. |
| CI OSV | PASS (ajeno al PR) | `gh api repos/…/actions/jobs/144262288726/logs` · comparación de blobs de lockfiles HEAD vs `origin/claude/nice-mayer-29szbv` vs merge-base | las 22 filas con hallazgo tienen `SOURCE yarn.lock` (`cross-spawn 7.0.6`, `tar 7.5.22`, `ws 8.21.3`); los 20 lockfiles (`yarn.lock`, 16 `gradle.lockfile`, 2 `pubspec.lock`, `requirements-volumen.txt`) tienen **el mismo blob** en los tres | El rojo de OSV-Scanner no lo introduce el PR. |
| CI Frontend | ajeno al PR (informativo) | `gh api …/jobs/144263884199/logs` | `2 failed`: `apps/backoffice/e2e/catalogo-gobierno.e2e.ts:151` (`AbortError` en `page.evaluate`) y `accesibilidad.e2e.ts:15` (axe: `aria-required-attr`, `button-name` en el tablero) | El PR no toca `apps/`; no cuenta contra el lote, pero el check está rojo y no figura en la entrega. |

## Licencia — conclusión citada

- **Confluent Schema Registry 7.7.1**: README del tag v7.7.1 — «The project is licensed under the Confluent Community
  License, except for the client-* and avro-* libs» (esas dos, Apache 2.0). `LICENSE-ConfluentCommunity` §1.1: concede
  «(a) use the Software; (b) prepare modifications and derivative works…; (c) distribute…; (d) reproduce copies», salvo
  el «Excluded Purpose»: «making available any software-as-a-service, platform-as-a-service, infrastructure-as-a-service
  or other similar online service that competes with Confluent products or services that provide the Software».
  **No es una licencia OSI.** El uso interno de AportaYa (el registro no se ofrece como servicio a terceros) no cae en
  el Excluded Purpose. `www.confluent.io` (FAQ de la licencia) **no resolvió** desde esta sesión: hay que permitir ese
  dominio en la red de la sesión para citarla.
- **Karapace**: `github.com/Aiven-Open/karapace` — «Karapace is licensed under the Apache license, version 2.0»;
  «Karapace is compatible with Schema Registry 6.1.1 on API level» y «supports all operations in the API»; soporta
  `"schemaType": "JSON"` (Draft-7 por defecto) y `BACKWARD`. Eso cubre las tres llamadas de `registrar_esquemas.py`
  (`PUT /config/<subject>` con `{"compatibility":…}`, `POST /subjects/<s>/versions` con `schemaType: JSON`, lectura de
  `/subjects`). Advertencia de la propia doc: los mensajes de error pueden no coincidir exactamente — los textos
  `PROPERTY_REMOVED_FROM_CLOSED_CONTENT_MODEL`/`TYPE_CHANGED` del ADR son de Confluent y **no** hay que asumirlos en
  Karapace. Compatible **según documentación**; sin ejecutar (pull bloqueado por el proxy, igual que al ejecutor).

## Qué destraba el PASS

1. **M1** — En `inventario/kafka.md`: agregar las 6 filas de `cumplimiento` (`plan.vencido`, `riesgo.evento_registrado`,
   `seguridad.incidente_detectado`, `seguridad.incidente_reportado`, `seguridad.plazo_reporte_vencido`,
   `seguridad.titulares_notificados`) con su `archivo:línea`, dueño `cumplimiento` (el prefijo **no** es el servicio:
   la regla de dueño del inventario hay que corregirla) y la marca «sin tópico en el broker»; registrarlo como
   hallazgo nuevo (G-4) con pedido al dueño de `scripts/listar_topicos.py`/`crear-topicos.sh` (fuera del lote).
2. **M1** — Marcar `aportaya.aportes.reversas` como fantasma (nombre de métrica) junto a G-2, en vez de atribuirle
   productor `(literal)`, y extender el pedido PG-2.
3. **M2** — `scripts/registrar_esquemas.py`: que `extraer()` **no** descarte en silencio — todo `continue` (`ValueError`,
   `len(args) != 5`, tipo que no casa) tiene que ir a `hallazgos`; y que `_argumentos` ignore comentarios `//` y
   `/* */` (así `entregas.cuenta_destino_registrada` y `identidad.factor_enrolado` salen con esquema). Re-correr
   `extraer`, `extraer --verificar`, `registrar` ×2 y pegar la nueva cifra (esperable 182 o declarar los 2 como hallazgo).
4. **M2** — Corregir «48 tipos» por «48 sitios (27 tipos + 21 sitios con tipo calculado)» en entrega y ADR, o listar
   los tipos detrás de los 21 sitios.
5. **ADR-064** (no bloquea por sí solo, pero va con el próximo commit): pasar la licencia de «ambigüedad pendiente» a
   «decisión de Pablo 2026-12-03 13:20 UTC», y corregir `ADR-060` → `ADR-064` en el comentario de `infra.yml`.

## No cubierto por el revisor

- Karapace en runtime (blobs de `ghcr.io` bloqueados por el proxy de la sesión).
- Página de FAQ de `confluent.io` (dominio no resuelve en la sesión).
- qa/prod (`infra.yml` es informativo; `generar_k8s.py` no lo lee): no hay nada que ejecutar.
- La afirmación de la entrega «a mano solo `periodo_recaudado`: los 4 campos del pacto coinciden» no se re-verificó
  contra `contratos/pactos/`.
- No se enumeraron uno por uno los tipos detrás de los 21 sitios «(tipo calculado)».

## Limpieza

Contenedores `aportaya-kafka` y `aportaya-schema-registry` bajados con `docker compose … down -v` al cerrar; el
subject de prueba `prueba-revg.aportes.periodo_recaudado-value` borrado (soft + `permanent=true`, `[1,2] HTTP 200`).

---

# Ronda 2 — REV-G2

> **VEREDICTO: FAIL — 1 / 2 microtareas en PASS.** H5.S1.M2 **PASS** · H5.S1.M1 **FAIL**: el inventario le cita a
> **18 filas** de `identidad` un sitio de emisión que **no emite ese tipo** (el rastreo por enum mezcla dos `enum Accion`
> distintos), y `--verificar` no lo detecta porque solo exige que *alguna* cita sea real. Todo lo demás de «Qué destraba
> el PASS» quedó cerrado y reproduce.

- Fecha: 2026-12-03 · Rama revisada: `claude/kong-g-schema-registry` @ `9958139c1` (último commit 13:51 UTC; revisión
  arrancada 14:19 UTC, >10 min sin commits) · PR #577 (draft, sin cambiar).
- Entorno: `dockerd` 29.9.3 local; `cp-kafka:7.7.1` y `cp-schema-registry:7.7.1`; compose real
  `despliegue/compose/base.yml` (`--profile base --profile esquemas`). Registry **vacío** al empezar (`[]`).
- No se tocó código de producto ni scripts del ejecutor. Las copias instrumentadas y el rastreo propio viven en el
  scratch de la sesión (no se suben).

## Tabla

| ID | Veredicto | Comando (revisor) | Salida recortada | Motivo |
|---|---|---|---|---|
| R1-1 (6 filas `cumplimiento`, G-4) | PASS | `grep` de las 6 filas en `inventario/kafka.md` · cuenta de marcas en la columna dueño | `6 SIN TOPICO EN EL BROKER** (G-4)`; dueño `cumplimiento`; G-4 y PG-5 presentes | Cerrado. |
| R1-2 (`aportes.reversas` fantasma) | PASS | `grep` de la fila · `sed -n 42p ConsumidorDeTransaccionesReversadasKafka.java` | fila `FANTASMA` con el motivo «nombre de metrica»; `3 FANTASMA`, `2 SIN PRODUCTOR` | Cerrado. |
| R1-3 (sin `continue` mudo; comentarios) | PASS | copia instrumentada de `registrar_esquemas.py` con un `print(SILENCIO …)` en **cada** `continue` de rastreo/extracción (L286, L293, L309, L338–349, L385–388) | `leidos=237 · resueltos=237 · descartes=0`; silencios: `10 L286 decl-skip` (todas declaraciones `private … evento(`/`void emitir(`), `8 L293 aridad` (todas `outbox.emitir(dsl, e)` de 2 args, `retenciones.cerrar(5)`, `movimientos.cerrar(2)`, `cu91.emitir(2)`: **otros métodos**), `360 L309` (archivos sin enum: filtro), L338–349 = 0, L385/L388 = 45+5 reportados como `SIN_PAYLOAD_ESTABLE` | Ningún sitio real se pierde sin reporte. `CU18RegistrarCuentaDestino` e `EnrolarTotp` salen con esquema. |
| R1-4 («48 tipos») | PASS | `python3 scripts/registrar_esquemas.py extraer \| grep -c ^SIN_PAYLOAD` · `wc` de `H5.S1.M2-sin-payload-estable.txt` | `50` y `50`; 274 = 224 + 50 | Cifra corregida y consistente. |
| R1-5 (ADR-064 licencia; `ADR-060`) | PASS | `grep -n 'Pablo\|Licencia' ADR-064` · `grep -n ADR-06 infra.yml base.yml` | `:22 Decisión de Pablo del 2026-12-03 13:20 UTC` · `:90 ## Licencia — decisión tomada` · Karapace como reemplazo (`:139-140`) · `infra.yml:67 … ADR-064` | Cerrado. |
| H5.S1.M1 rastreo propio (237 sitios) | PASS | tokenizador propio (textos, caracteres, bloques `"""`, comentarios) sobre `servicios/*/src/main/**/*.java`, `new\s+EventoDominio\s*\(` en varias líneas | `sitios 237 · literales 210 · no_literales 27`; los 27 (6 constantes, 10 ternarios, 9 parámetros, 2 enum) revisados a mano: cada literal de origen de los 9 «parametro» es argumento de la llamada correcta (35 orígenes, 0 errados) | Mismo conjunto de sitios que el extractor. Fuera de `servicios/` solo emite `PublicadorDeIndicadores.java:74` (declarado). |
| H5.S1.M1 barrido de literales | PASS | todo `"<modulo>.<x>"` de `servicios/*/src/main` (sin comentarios) con prefijo de un módulo emisor y que **no** está en los 274 tipos | 16 sobrantes: tablas SQL (`grupos.turno`, `identidad.usuario`…), métricas (`aportes.reversas`, `inversiones.corridas`), nombres de consumidor (`notificaciones.*`), prefijos `startsWith` (`identidad.cuenta_servicio_`, `usuario_interno_`); 0 emisiones. Concatenaciones `"x." +`: 0 de tipo de evento | **0 faltantes**. |
| H5.S1.M1 kill-test `--verificar` | PASS | `python3 evidencia/H5.S1.M1-inventariar.py --verificar <inventario sin la fila X>` para X = `seguridad.titulares_notificados`, `aportes.aporte_compensado`, `identidad.rol_asignado` | completo: `274 tipos · 340 filas · faltantes=0 · fallos=0` exit 0 · cada uno sin su fila: `FALLO FALTA la fila de aportaya.<X> …` `faltantes=1` **exit 1** | La verificación automática falla si se quita una fila. |
| **H5.S1.M1 citas de emisión** | **FAIL** | `grep -n 'tipoDeEvento\|enum Accion'` en `servicios/identidad` · `grep` de las filas en `inventario/kafka.md` | Hay **dos** `enum Accion` con `String tipoDeEvento()`: `dominio/HechoDeAcceso.java` (9 tipos: `rol_asignado/revocado/vencido`, `usuario_interno_creado/suspendido/…`) usado en `BitacoraDeAccesos.java:57`, y `aplicacion/BitacoraDeCuenta.java:44` (9 tipos: `usuario_interno_invitacion_*`, `recuperacion_*`, `clave_*`, `factor_reinscrito`) usado en `BitacoraDeCuenta.java:94`. `_metodo_de_enum` toma **la unión de todos** los enums del servicio → ambos sitios salen con los 18 tipos. Inventario: `grep -cE 'BitacoraDeAccesos.java:57.*BitacoraDeCuenta.java:94'` → **18** filas; p. ej. `aportaya.identidad.rol_asignado` cita `BitacoraDeCuenta.java:94 (enum; literal en …HechoDeAcceso.java:59)` — ese sitio **no puede** emitir `rol_asignado` | 18 citas de productor inexistentes (la mitad de cada fila), sin marcar. `--verificar` no lo ve: exige `any(cita real)`, no que **todas** las citas lo sean. Dueño correcto (`identidad`) e impacto en esquemas nulo (los 18 tipos ya son `SIN_PAYLOAD_ESTABLE`: carga no literal), pero M1 pide cita `archivo:línea` correcta por fila. |
| H5.S1.M1 broker | PASS | `bash despliegue/host/crear-topicos.sh aportaya-kafka` · `kafka-topics --bootstrap-server kafka:9092 --list` · `diff` con `H5.S1.M1-kafka-topics-list.txt` · `grep -c` de los tópicos G-4 | `crear-topicos: rc=0, topicos aportaya.* existentes: 334 de 334` · `336` líneas · `IDENTICO` · `aportaya.plan.vencido`/`riesgo.evento_registrado`/`seguridad.incidente_detectado` → `0` | Reproduce byte a byte; G-4 confirmado (sin tópico). |
| H5.S1.M2 deriva | PASS | `python3 scripts/registrar_esquemas.py extraer --verificar; echo $?` | `leidos=237 · resueltos=237 · descartes=0 · tipos sin payload estable=50` · `224 esquemas en el codigo, 224 en disco, 0 con deriva` · `0`; `extraer` sin `--verificar` → `git status` vacío (determinista) | |
| H5.S1.M2 registro ×2 | PASS | `no_proxy='*' python3 scripts/registrar_esquemas.py registrar --registry http://<ip-contenedor>:8081` dos veces | `rc1=0 registrar: 224/224 …` · `rc2=0 registrar: 224/224 …` · `diff <(grep ^OK 1) <(grep ^OK 2)` → `IDS_IDENTICOS` | Idempotente. |
| H5.S1.M2 config | PASS | `curl $R/subjects` · `curl $R/config` · `curl $R/config/<s>` ×224 | `224` · `{"compatibilityLevel":"BACKWARD"}` · `BACKWARD=224` · registry == disco `True`, == `H5.S1.M2-subjects.json` `True` | |
| H5.S1.M2 3 niveles | PASS | script propio sobre **otro** subject que el ejecutor: `identidad.factor_enrolado` (uno de los recuperados del comentario), copia `prueba-revg2.…` | correcto: real `POST` mismo esquema → `{'id': 97}`, versiones `[1]` · límite: `is_compatible: True`, copia → `{'id': 225}`, `[1, 2]` · inválido a (quitar `usuarioId`) → `409 PROPERTY_REMOVED_FROM_CLOSED_CONTENT_MODEL` · inválido b (`usuarioId` string→integer) → `409 TYPE_CHANGED` · real después `[1]` · copia borrada (soft + `permanent=true`, `200`) | |
| H5.S1.M2 muestreo (11 nuevos/cambiados desde `7f4a04440`) | PASS | esquema vs `new EventoDominio(… Map.of(…))` del sitio | `entregas.cuenta_destino_registrada` {entidad *, numeroEnmascarado *, usuarioId string} = `CU18…:127`; `identidad.medida_cuenta_revocada` {usuarioId} = `EfectosDeMedida:180`; `nucleo_financiero.retencion_ejecutada` {cuentaBilleteraId, monto} = `CU13RetenerSaldo:244`; `inversiones.saldo_reservado` {id}; `auditoria.reporte_denegado` {reporte *, solicitadoPor}; `identidad.sesion_iniciada` {usuarioId}; `organizador.tarea_fallida` 4 claves `*` (`Integer.toString` → `{}` conservador); `nucleo_financiero.retiro_autorizado` 3 claves string; `cumplimiento.caso_abierto` 4 claves; `transparencia.resena_publicada` 3; `nucleo_financiero.dia_cerrado_con_observaciones` 3 | 11/11 claves idénticas; todo `string` sale de `.toString()`/constante; nada inventado. `retiro_rechazado` y `orden_rechazada` correctamente en `SIN_PAYLOAD_ESTABLE` (claves distintas por sitio). Diff de esquemas `7f4a04440..HEAD`: 45 A, 1 D, 1 R → 180+45−1 = 224. |
| Alcance | PASS | `git diff --name-only $(git merge-base HEAD origin/claude/nice-mayer-29szbv) HEAD` | 224 en `contratos/esquemas-eventos/` + `base.yml`, `infra.yml`, ADR-064, `_Arquitectura.md`, `planes/00 Plan maestro.md`, `scripts/registrar_esquemas.py`, `evidencia/H5.S1.*` (8), `inventario/kafka.md`, `entregas/`, `pedidos/`, `veredictos/G.md`; `-- plataforma servicios apps` → `0`; binarios de captura → `0`; patrones de secreto añadidos → 0 (solo el texto de la ronda 1) | Igual que la ronda 1. |
| Lockfiles | PASS | blob de cada lockfile (19: `yarn.lock`, `gradle.lockfile`, `pubspec.lock`, `requirements*.txt`) HEAD vs `origin/claude/nice-mayer-29szbv` | `diferentes=0` | |
| Bóveda | PASS | `python3 scripts/verificar_boveda.py` | `TODO OK` rc=0 | |

## Qué destraba el PASS (ronda 3)

1. `scripts/registrar_esquemas.py` `_metodo_de_enum`: resolver el enum **del tipo del receptor** (`HechoDeAcceso.Accion`
   en `BitacoraDeAccesos.java:57`, `BitacoraDeCuenta.Accion` en `BitacoraDeCuenta.java:94`), no la unión de todos los
   enums del servicio con `String tipoDeEvento()`. Si no se puede determinar, `DESCARTE`, no la unión.
2. Regenerar `inventario/kafka.md`: cada una de las 18 filas `identidad.rol_*` / `identidad.usuario_interno_*` con **un**
   sitio, el correcto.
3. `--verificar` del inventario: fallar si **alguna** cita de emisión de una fila no es un sitio que emite ese tipo
   (hoy basta con una). Kill-test: agregar a `aportaya.identidad.rol_asignado` la cita `BitacoraDeCuenta.java:94` → exit 1.
4. Re-correr `extraer --verificar` (debe seguir 224/0 deriva: los 18 tipos no tienen esquema) y pegar la evidencia.

## No cubierto por el revisor

- Karapace en runtime y FAQ de `confluent.io` (mismos bloqueos de red que la ronda 1).
- Los 50 `SIN_PAYLOAD_ESTABLE` se contaron, no se revisaron uno por uno contra el código.
- Columna de **consumidores** del inventario: no se re-muestreó en esta ronda (en la ronda 1, 26/26 OK; el ejecutor no
  la cambió de método).
- Tipos con `{}` que el código produce como `String` (`Integer.toString`, `toPlainString`): conservador, sin re-afinar.

## Limpieza

`docker compose … --profile base --profile esquemas down -v` al cerrar; subject de prueba
`prueba-revg2.identidad.factor_enrolado-value` borrado (soft + `permanent=true`, `200`). No queda nada corriendo.

---

# Ronda 3 — REV-G3

> **VEREDICTO: FAIL — 1 / 2 microtareas en PASS.** H5.S1.M2 **PASS** (regresión reproducida contra un registry real
> nuevo). H5.S1.M1 **FAIL**: los 4 puntos de la ronda 2 están cerrados para la columna de **emisión**, pero (a) la columna
> de **consumidores** repite el defecto de la ronda 2 — 6 filas citan 3 `@KafkaListener` cada una y solo 1 escucha ese
> tópico (12 citas falsas) —, (b) `aportaya.identidad.aviso_de_acceso_solicitado` figura «ninguno (sin consumidor)» y
> `notificaciones` lo consume (y el broker no tiene su `.DLT`), y (c) `--verificar` deja vivos 6 de 8 mutantes propios,
> 4 de ellos con citas de **emisión** falsas (el contrato del punto 3 de la ronda 2).

- Fecha: 2026-12-03 · Rama revisada: `claude/kong-g-schema-registry` @ `355147763` (último commit 14:42 UTC; revisión
  arrancada 14:59 UTC, >10 min sin commits; sin commits nuevos al cerrar) · PR #577 (draft, sin cambiar).
- Entorno: `dockerd` 29.9.3 local; `cp-kafka:7.7.1` y `cp-schema-registry:7.7.1` (Docker Hub respondió sin 429);
  compose real `despliegue/compose/base.yml --profile base --profile esquemas`. Registry **vacío** al empezar (`[]`).
- No se tocó código de producto, scripts del ejecutor ni el inventario. Mis scripts (`revg3_enum.py`,
  `revg3_mutantes.sh`, `revg3_rastreo.py`, `revg3_niveles.py`) viven en el scratch de la sesión; los comandos
  y la lógica se describen abajo para reproducirlos.

## Tabla

| ID | Veredicto | Comando (revisor) | Salida recortada | Motivo |
|---|---|---|---|---|
| R2-1 `_metodo_de_enum` (enums homónimos, casos propios) | PASS con observación O-1 | `python3 -I revg3_enum.py`: fuentes Java sintéticas en un tmpdir, **tres** `enum Tipo` homónimos (`Alfa.Tipo`, `Beta.Tipo` con `tipoDeEvento()`; `Gama.Tipo` **sin** él), nombres y formas distintas de las del ejecutor; llama a `sitios()` del script | `PASS sombra_local` (campo `Alfa.Tipo t` tapado por local `Beta.Tipo t` → `beta_uno`) · `PASS dos_metodos` (mismo parámetro `t`, `Alfa.Tipo` / `Beta.Tipo` en dos métodos → cada uno lo suyo) · `PASS for_each` (`for (Beta.Tipo t : …)`) · `PASS import_sin_metodo` (`import …Gama.Tipo` → `DESCARTE … 0 de 2 enums`, no cae en Alfa/Beta) · `PASS heredado` (campo heredado → `DESCARTE … no legible`) · **`FAIL import_tapa_toplevel`**: `import bo.y.Alfa.Tipo;` + `Tipo.java` top-level en el mismo paquete → resuelve `svc.top_uno` (Java: el import de tipo simple tapa al del paquete, JLS §6.4.1; debía dar `alfa_*`) | Lo pedido (resolver por el tipo del receptor, nunca la unión, DESCARTE si no se determina) está cerrado y en el código real los **2** sitios por enum resuelven bien (`BitacoraDeAccesos.java:57` → 9 de `HechoDeAcceso.Accion`; `BitacoraDeCuenta.java:94` → 9 de `BitacoraDeCuenta.Accion`). O-1: el orden de desempate (`stem == simple` antes que `import`) elige **en silencio** un enum equivocado en un caso Java legal; hoy 0 sitios reales caen ahí. No bloquea; corregir el orden (import explícito antes que archivo homónimo). |
| R2-2 las 18 filas de identidad | PASS | `grep` de las filas en `inventario/kafka.md` · `sed -n 59,67p HechoDeAcceso.java` · `sed -n 45,53p BitacoraDeCuenta.java` | 18 filas, **una** cita cada una; `grep -cE 'BitacoraDeAccesos.java:57.*BitacoraDeCuenta.java:94\|…'` → `0`; los 9 `rol_*`/`usuario_interno_{creado,suspendido,reactivado,dado_de_baja,desbloqueado,fecha_completada}` → `:57` con «literal en `HechoDeAcceso.java:59..67`»; los 9 `usuario_interno_{invitacion_*,recuperacion_*,clave_*,factor_reinscrito}` → `:94` con «literal en `BitacoraDeCuenta.java:45..53`»; cada línea contiene exactamente su literal | Cerrado. |
| **R2-3 `--verificar` («cualquier cita falsa → exit 1»)** | **FAIL** | `bash revg3_mutantes.sh`: 8 mutantes **propios** sobre una copia temporal del inventario, distintos de m1..m4 | `r1` 2ª cita falsa en el mismo segmento separada por `; ` → **rc=0** · `r2` cita falsa sin backticks tras `<br>` → **rc=0** · `r3` fila duplicada con cita falsa **antes** de la real → **rc=0** (el dict se queda con la última) · `r4` la misma, después → rc=1 · `r5` `PublicadorDeIndicadores.java:74→75` en `entregas.indicador_calculado` → **rc=0** (las filas de indicador y `revocacion` no se verifican) · `r6` línea +1 del sitio real → rc=1 · `r7` cita de **consumidor** `:39→:12` → **rc=0** · `r8` dueño `aportes→entregas` → **rc=0** · `mutantes=8 vivos=6` | `_citas_ajenas` solo mira la **primera** cita con backticks de cada segmento `<br>`; las filas repetidas se pisan; indicadores, `revocacion` y la columna de consumidores no se verifican, ni el dueño. r1/r2/r3/r5 son citas de **emisión** falsas que pasan: el punto 3 de la ronda 2 no está cerrado como contrato, solo para el formato que genera el propio script. |
| R2-4 `extraer --verificar` | PASS | `python3 scripts/registrar_esquemas.py extraer --verificar; echo $?` · `git status --porcelain` | `leidos=237 · resueltos=237 · descartes=0 · tipos sin payload estable=50` · `224 esquemas en el codigo, 224 en disco, 0 con deriva` · `rc=0` · árbol limpio | |
| M1 rastreo propio — emisión | PASS | `python3 -I revg3_rastreo.py` (**no** importa `registrar_esquemas.py`): blanqueo propio de comentarios/textos/bloques `"""`, todo `new EventoDominio(` de `servicios/*/src/main`, primer argumento leído con su propio parser; cruza cada cita de emisión de cada fila contra los sitios | `sitios 237` · `filas 340, distintas 340, duplicadas []` · `sitios no citados por ninguna fila: 0` · sitios con literal cuyo tipo falta en la fila que los cita: `[]` · citas de emisión que no son `new EventoDominio(`: solo `identidad.revocacion` (`VigiaDeRevocaciones.java:177`, `kafka.send` declarado) y las 3 filas **FANTASMA** (motivo, no productor) · «literal en»: `73` citas, `41` en la línea exacta del literal, `32` en la línea donde **empieza** la llamada que lo pasa (literal ≤8 líneas abajo), `0` no encontrados | 0 faltantes, 0 citas de emisión falsas, fantasmas marcados (`aportes.reversas` = métrica, `identidad.cuenta_servicio_` / `usuario_interno_` = prefijos de `startsWith`, `ConsumidorDeCambiosDeAccesoKafka.java:118/121`). O-2: 32 «literal en» apuntan al inicio de la llamada, no a la línea del literal (impreciso, no falso). |
| **M1 rastreo propio — consumidores** | **FAIL** | script propio: cada `@KafkaListener` de `servicios/*/src/main` con su `topics`/`topicPattern`; cada cita de consumidor de cada fila (expandiendo `Archivo.java:a,b,c`) tiene que ser un listener que escuche **ese** tópico | 25 listeners · **12 citas falsas en 6 filas**: `aportes.aporte_cobrado`, `nucleo_financiero.aporte_aplicado`, `nucleo_financiero.aporte_no_aplicado` citan `ConsumidorDeAvisosDelCicloKafka.java:57,65,74` (escuchan respectivamente `aporte_cobrado`, `aporte_aplicado`, `aporte_no_aplicado`); `grupos.grupo_iniciado`, `grupos.sorteo_revelado`, `entregas.desembolso_acreditado` citan `ConsumidorDeHechosConsultadosKafka.java:45,53,60` (escuchan `grupo_iniciado`, `sorteo_revelado`, `desembolso_acreditado`). Patrones OK: `ConsumidorDeCambiosDeAccesoKafka.java:76` (`PATRON`) casa 28 filas y las 28 lo citan; `ConsumidorDeIndicadoresKafka.java:40` casa 8 y las 8 lo citan | Mismo defecto que la ronda 2 (una fila cita sitios que no son de ese tópico), ahora en consumidores. La ronda 2 no re-muestreó esta columna; la ronda 1 la dio 26/26 por muestra 1 de 13 y no cayó en estas filas. |
| **M1 consumidor omitido** | **FAIL** | `sed -n 33p\;42p ConsumidorDeAvisosDeAccesoKafka.java` · `grep -n TIPO_DEL_EVENTO AvisoDeAccesoDeOperador.java` · `grep aviso_de_acceso inventario/kafka.md` · `grep -c 'aviso_de_acceso_solicitado.DLT'` en la lista del broker | `TEMA = "aportaya." + AvisoDeAccesoDeOperador.TIPO_DEL_EVENTO` · `TIPO_DEL_EVENTO = "identidad.aviso_de_acceso_solicitado"` · `@KafkaListener(topics = TEMA, …)` (`:42`) · inventario `:180` → «ninguno (sin consumidor en el codigo)» · `.DLT` en el broker → `0` (la lista del broker en vivo también: 336 líneas, `IDENTICO` a la evidencia) | Falta un consumidor real (`notificaciones`). Además es un **hallazgo nuevo** que M1 debía registrar: el tópico se consume y no tiene `.DLT` provisionada; con `KAFKA_AUTO_CREATE_TOPICS_ENABLE: "false"` el `DefaultErrorHandler` no puede mandar ahí el mensaje fallido. «Tópicos con al menos un consumidor = 52» y «52 `.DLT` = una por tópico consumido» pasan a ser 53 vs 52. |
| M1 broker | PASS | `crear-topicos.sh aportaya-kafka` · `kafka-topics --list` · `diff` con `H5.S1.M1-kafka-topics-list.txt` | `rc=0, topicos aportaya.* existentes: 334 de 334` · `336` · `IDENTICO` | |
| M2 registro ×2 | PASS | `no_proxy='*' python3 scripts/registrar_esquemas.py registrar --registry http://172.18.0.3:8081` dos veces | `rc1=0`, `rc2=0` · `registrar: 224/224 subjects registrados con BACKWARD` ×2 · `diff <(grep ^OK 1) <(grep ^OK 2)` → `IDS_IDENTICOS` | Idempotente. |
| M2 config | PASS | `curl $R/subjects` · `curl $R/config` · `curl $R/config/<s>` ×224 | `224`, igual al disco `True` · `{"compatibilityLevel":"BACKWARD"}` · `BACKWARD=224` | |
| M2 3 niveles | PASS | `revg3_niveles.py` sobre **otro** subject que las rondas previas: `nucleo_financiero.retencion_ejecutada` (`{cuentaBilleteraId, monto}`, ambos requeridos), copia `prueba-revg3.…` | correcto: real `POST` mismo esquema → `{'id': 152}`, versiones `[1]` · límite (`nota_revg3` opcional): `is_compatible: True`, copia → `id 226`, `[1, 2]` · inválido a (quitar `cuentaBilleteraId`) → `HTTP 409 PROPERTY_REMOVED_FROM_CLOSED_CONTENT_MODEL` · inválido b (`cuentaBilleteraId`→integer) → `HTTP 409 … TYPE_CHANGED` · real después `[1]` · copia borrada (soft + `permanent=true`, `200`) | |
| Merge `nice-mayer` `012946ead` | PASS | `git merge-base --is-ancestor 012946ead HEAD` · `git merge-base HEAD origin/claude/nice-mayer-29szbv` | `ANCESTRO_OK` · merge-base = `012946ead` (= head de nice-mayer) | |
| Alcance | PASS | `git diff --name-only 012946ead HEAD` · `-- servicios plataforma apps \| wc -l` · binarios agregados · patrones de secreto en líneas `+` | 224 `contratos/esquemas-eventos/` + `base.yml`, `infra.yml`, ADR-064, `_Arquitectura.md`, `planes/00 Plan maestro.md`, `scripts/registrar_esquemas.py`, 17 en `docs/trabajo/…` (evidencia, inventario, entregas, pedidos, veredictos) · `0` · `0` · `0` | Nada en `servicios/` ni `comun-mensajeria`. |
| Lockfiles | PASS | blob de cada lockfile versionado HEAD vs `origin/claude/nice-mayer-29szbv` | `lockfiles=19 diferentes=0` | |
| Bóveda | PASS | `python3 scripts/verificar_boveda.py` | `TODO OK` rc=0 | |
| CI del head `355147763` | ver nota | `gh api repos/…/commits/<head>/check-runs` | 13 `success` (incluidos los dos OSV, Trivy, bóveda, contratos, PostgreSQL real, bootJar/docker) · 1 `skipped` (`Punta a punta financiero`) · **6 `cancelled`** (`Los cinco corredores`, `Frontend — Flutter y Angular`, `App — goldens`, `navegación iOS`, `Release iOS`, `Punta a punta — solo en main`): `completed_at` 15:09:48Z, 29 s después del push del veredicto (15:09:19Z) que abrió la corrida nueva → cancelados por concurrencia, no por fallo · 0 `failure` | Sin rojo en el head del ejecutor, pero **los 2 jobs largos no tienen conclusión** sobre `355147763`: se juzgan en la corrida del head nuevo (solo cambia este archivo). |

## Qué destraba el PASS (ronda 4)

1. **Consumidores por listener**: en `evidencia/H5.S1.M1-inventariar.py` (`consumidores_de`), cada fila cita **solo** el
   `@KafkaListener` que escucha ese tópico. Las 6 filas: `aporte_cobrado` → `ConsumidorDeAvisosDelCicloKafka.java:57`,
   `aporte_aplicado` → `:65`, `aporte_no_aplicado` → `:74`; `grupo_iniciado` → `ConsumidorDeHechosConsultadosKafka.java:45`,
   `sorteo_revelado` → `:53`, `desembolso_acreditado` → `:60` (más sus otros consumidores, que están bien).
2. **`aportaya.identidad.aviso_de_acceso_solicitado`**: agregar el consumidor `notificaciones`
   `ConsumidorDeAvisosDeAccesoKafka.java:42` (`topics = TEMA`, constante concatenada: el rastreo de consumidores tiene que
   resolver constantes `"aportaya." + X.CONSTANTE`, no solo literales). Registrar **G-5**: tópico consumido sin `.DLT` en el
   broker (con auto-create apagado) y su pedido al dueño de `scripts/listar_topicos.py`/`crear-topicos.sh` (fuera del
   lote). Corregir las cifras del resumen (53 consumidos / 52 `.DLT`).
3. **`--verificar` como contrato, no como formato**: (a) toda ocurrencia `servicios/…:N` / `plataforma/…:N` de la celda de
   emisión, con o sin backticks y con cualquier separador, es una cita a verificar; (b) una fila repetida es fallo;
   (c) verificar también las filas de `indicador_calculado` y `identidad.revocacion`; (d) verificar la columna de
   **consumidores** (cada cita es un listener de ese tópico y cada listener está en la fila de cada tópico que escucha);
   (e) dueño = servicio del sitio. Kill-tests mínimos: los mutantes `r1`, `r2`, `r3`, `r5`, `r7`, `r8` de esta ronda
   (descritos en la tabla) → exit 1.
4. No bloquea: O-1 (`_metodo_de_enum`: el `import` explícito desempata antes que el archivo homónimo) y O-2 («literal en»
   apuntando al inicio de la llamada: o se cita la línea del literal, o se rotula «llamada en»).

## No cubierto por el revisor

- Karapace en runtime y FAQ de `confluent.io` (mismos bloqueos de red que las rondas 1 y 2; no se reintentó).
- Los 50 `SIN_PAYLOAD_ESTABLE` se contaron (`extraer`), no se revisaron uno por uno contra el código.
- Listeners con `topics = { … }` múltiples (`ConsumidorDeAsientosKafka.java:45`) se revisaron a mano, no con el script.
- Mi rastreo de emisión es independiente del del ejecutor pero no es un parser Java completo: un sitio armado de una
  forma que ninguno de los dos lea quedaría fuera de ambos (el barrido de literales de la ronda 2 cubrió ese hueco con
  0 sobrantes; no lo repetí).

## Limpieza

`docker compose … --profile base --profile esquemas down -v` (red `aportaya-interna` removida, `docker ps` → 0);
subject `prueba-revg3.nucleo_financiero.retencion_ejecutada-value` borrado (soft + `permanent=true`, `200`); `dockerd`
de la sesión detenido al cerrar. El worktree del revisor (`/home/user/wt-g`) es local a la sesión.

---

# Ronda 4 — REV-G4

> **VEREDICTO: FAIL — 1 / 2 microtareas en PASS.** H5.S1.M2 **PASS** (regresión reproducida contra un registry real
> nuevo). H5.S1.M1 **FAIL**: el inventario ahora es **correcto** (mi rastreo independiente: 0 faltantes, 0 citas falsas en
> emisión y en consumo, `aviso_de_acceso_solicitado` con su consumidor, G-5) y los 8 mutantes r1…r8 mueren, pero
> `--verificar` **todavía no es el contrato pedido**: **7 de mis 16 mutantes nuevos quedan vivos** (exit 0) — filas
> duplicadas que el markdown sí muestra, citas `servicios/…:N` a un archivo no `.java`, con «…» en la ruta o con lista
> `57, 65`. Además la **CI del head tiene un job en rojo** (`Dependencias, secretos e imagen`, gitleaks).

- Fecha: 2026-12-03 · Rama revisada: `claude/kong-g-schema-registry` @ `3da3dd548` (último commit 15:26 UTC; revisión
  arrancada 16:10 UTC, >10 min sin commits) · PR #577 (draft, sin cambiar).
- Entorno: `dockerd` 29.9.3 local; `cp-schema-registry:7.7.1` de Docker Hub; `cp-kafka:7.7.1` de `mirror.gcr.io`
  (Docker Hub → 429) re-etiquetado; compose real `despliegue/compose/base.yml --profile base --profile esquemas`.
  Registry **vacío** al empezar (`[]`).
- No se tocó código de producto, scripts del ejecutor ni el inventario. Mis scripts (`revg4_mutantes.py`,
  `revg4_rastreo.py`, `revg4_niveles.py`) viven en el scratch de la sesión; abajo se describe cada mutación con su
  texto exacto para reproducirla.

## Tabla

| ID | Veredicto | Comando (revisor) | Salida recortada | Motivo |
|---|---|---|---|---|
| R3-1 consumidores por listener | PASS | `grep` de las 6 filas · `revg4_rastreo.py` (propio, no importa nada del ejecutor) | `aporte_cobrado` → `ConsumidorDeAvisosDelCicloKafka.java:57` + `ConsumidorDeAportesKafka.java:52`; `grupo_iniciado` → `ConsumidorDeHechosConsultadosKafka.java:45` + `ConsumidorDeGrupoIniciadoKafka.java:50`; resto igual; rastreo: 0 «NO escucha el topico», 0 «FALTA consumidor» | Cerrado. |
| R3-2 `aviso_de_acceso_solicitado` · G-5 · cifras | PASS | rastreo propio (resuelve `TEMA = "aportaya." + AvisoDeAccesoDeOperador.TIPO_DEL_EVENTO`) · `grep G-5 inventario/kafka.md` | fila → `notificaciones …/ConsumidorDeAvisosDeAccesoKafka.java:42`; `topicos consumidos=53 · DLT en broker=52 · consumidos sin DLT=['aportaya.identidad.aviso_de_acceso_solicitado']`; G-5 presente; resumen `52 para 53` | Cerrado. |
| R3-3 `--verificar` — mutantes r1…r8 (REV-G3, reconstruidos por mí desde la descripción de la ronda 3, independientes del `.sh` del ejecutor) | PASS | `python3 -I revg4_mutantes.py` (copia temporal; `--verificar <copia>`) | `r1` 2ª cita falsa tras `; ` → 1 · `r2` falsa sin backticks tras `<br>` → 1 · `r3` dup falsa antes → 1 (`fila REPETIDA`) · `r4` dup después → 1 · `r5` `PublicadorDeIndicadores.java:74→75` → 1 · `r6` `BitacoraDeAccesos.java:57→58` → 1 · `r7` consumidor `:39→:12` → 1 · `r8` dueño `aportes→entregas` → 1 | Los 6 vivos de la ronda 3 mueren. |
| R3-3 mutantes del ejecutor | PASS | `bash evidencia/H5.S1.M1-mutantes-verificar.sh` | `casos=26 (24 mutantes + 2 controles) vivos=0 invalidos=0` | Reproduce. |
| **R3-3 `--verificar` — 16 mutantes NUEVOS de REV-G4** | **FAIL** | `python3 -I revg4_mutantes.py` | **vivos (exit 0, esperado 1):** `n1` en `aporte_cobrado` `ConsumidorDeAvisosDelCicloKafka.java:57` → `…:57, 65` (65 escucha `aporte_aplicado`) · `n2` emisión de `aporte_cobrado` + `<br>\`servicios/aportes/src/main/resources/application.yml:12\` (literal)` · `n3` fila duplicada de `rol_asignado` con la cita falsa `BitacoraDeCuenta.java:94`, escrita `\|\`aportaya…` (sin espacio tras el pipe) · `n4` la misma con 2 espacios de sangría · `n5` la misma con el tópico sin backticks `\| aportaya.identidad.rol_asignado \|` · `n6` emisión de `rol_asignado` + `<br>\`servicios/identidad/…/BitacoraDeCuenta.java:94\` (enum)` (elipsis U+2026) · `n7` emisión de `rol_asignado` + `<br>\`…/BitacoraDeAccesos.java:57\` (literal)` (sitio real repetido con vía falsa: el chequeo de vía mira solo la 1ª ocurrencia). **muertos (exit 1):** `n8` cita en la columna dueño · `n9` listener en la columna emisión · `n10` sitio de emisión en consumidores · `n11` `LectorDeRevocaciones.java:139` en otra fila · `n12` «literal en» falso tras `; ` · `n13` `ConsumidorDeHechosConsultadosKafka.java:45,60` en `grupo_iniciado` · `n14` `ConsumidorDeAvisosDeAccesoKafka.java:42→41` · `n15` cita en fila SIN PRODUCTOR (`entregas.derecho_cedido`) · `n16` cita de listener en la celda de una `.DLT` · control `c1` (`<br>` → `, ` en consumidores) → 0 OK · `casos=25 vivos=7` | Causa, leída en `H5.S1.M1-inventariar.py`: (a) `_filas` solo reconoce líneas que empiezan **exactamente** con `` | `aportaya. `` — en GFM `\|x\|`, una sangría ≤3 o un tópico sin backticks siguen siendo filas de la tabla, así que una fila duplicada con citas falsas pasa (`n3`–`n5`); (b) `CITA` exige `[\w./-]+?\.java:` — una cita `servicios/…:N` a un archivo no `.java` o con un carácter fuera de esa clase en la ruta no se lee y por lo tanto no se verifica (`n2`, `n6`); (c) la lista `a,b,c` no admite espacio tras la coma (`n1`: el 65 se ignora); (d) la vía se valida con `re.search` sobre la 1ª aparición de la cita (`n7`). El contrato pedido: «toda cita `servicios/…:N` o `plataforma/…:N` de cada celda, con cualquier separador… y las filas duplicadas son error». |
| M1 rastreo propio — productores | PASS | `python3 -I revg4_rastreo.py`: blanqueo de comentarios propio, todo `new EventoDominio(` de `servicios/*/src/main` + `plataforma/*/src/main`; cruce con cada cita de emisión | `sitios new EventoDominio = 238` (237 + `PublicadorDeIndicadores.java:74`) · `sitios citados=238/238` · `literal en OK=73/73` · fantasmas `aportes.reversas`, `identidad.cuenta_servicio_`, `identidad.usuario_interno_` | 0 faltantes, 0 citas falsas. Las 14 marcas de mi script son artefactos propios revisados a mano: 4 ternarios (`"EXITO".equals(…) ? "organizador.tarea_completada"` en `CU96EjecutarTarea.java:185-187`, `"RECHAZADA".equals(…)` en `CU76PublicarResena.java:178-181`: el inventario está bien) y 8 `indicador_calculado` cuyo sitio está en `comun-mensajeria` (dueño = módulo del calculador, declarado). |
| M1 rastreo propio — consumidores | PASS | mismo script: los 26 `@KafkaListener` con `topics`/`topicPattern` resueltos (literales, constantes, `X.CONST`, `{…}`); otros mecanismos buscados: solo `LectorDeRevocaciones` (`KafkaConsumer` de `comun-web`) | `CONSUMIDORES @KafkaListener = 26` · patrones `ConsumidorDeCambiosDeAccesoKafka.java:76` e `ConsumidorDeIndicadoresKafka.java:40` · 0 citas de consumidor que no escuchan su tópico · 0 faltantes | Cerrado. |
| M1 generación reproducible | PASS | `python3 evidencia/H5.S1.M1-inventariar.py evidencia/H5.S1.M1-kafka-topics-list.txt` · `diff` de las filas con `inventario/kafka.md` | `… listeners=26 · topicos consumidos=53 · consumidos sin DLT=1 · descartes=0 · filas=340` · `TABLA_IDENTICA` | |
| R3-4 O-1 / O-2 (no bloqueaban) | PASS | `python3 evidencia/H5.S1.M1-enum-receptor.py` · rastreo propio | `PASS import_tapa_toplevel` · `casos=4 fallos=0` · `literal en OK=73/73` | Cerrados. |
| M2 `extraer --verificar` | PASS | `python3 scripts/registrar_esquemas.py extraer --verificar; echo $?` | `leidos=237 · resueltos=237 · descartes=0 · tipos sin payload estable=50` · `224 esquemas en el codigo, 224 en disco, 0 con deriva` · `rc=0`; árbol limpio | |
| M2 registro ×2 | PASS | `no_proxy='*' python3 scripts/registrar_esquemas.py registrar --registry http://172.18.0.3:8081` dos veces | `rc1=0` `rc2=0` · `registrar: 224/224 subjects registrados con BACKWARD` ×2 · `diff` de las líneas `OK` → `IDS_IDENTICOS` | Idempotente. |
| M2 config | PASS | `curl $R/subjects` · `$R/config` · `$R/config/<s>` ×224 | `224` · `{"compatibilityLevel":"BACKWARD"}` · `BACKWARD=224 otros=0` | |
| M2 3 niveles | PASS | `revg4_niveles.py` sobre un subject **no usado en rondas previas**: `auditoria.reporte_denegado` (`{reporte, solicitadoPor}`), copia `prueba-revg4.…` | correcto: mismo esquema al real → `{'id': 13}`, versiones `[1]` · límite (`nota_revg4` opcional): `is_compatible: True`, `id 225`, `[1, 2]` · inválido a (quitar `solicitadoPor`) → `409 PROPERTY_REMOVED_FROM_…` · inválido b (`solicitadoPor`→integer) → `409 TYPE_CHANGED` · real después `[1]` · copia borrada `200 200` | |
| Merge de dev | PASS | `git merge-base --is-ancestor fc627d869 HEAD` · `… origin/dev HEAD` | `ANCESTRO_fc627` · `DEV_HEAD_MERGEADO` (origin/dev = `fc627d869`) | |
| Alcance | PASS | `git diff --name-only origin/dev...HEAD` · `-- servicios plataforma apps \| wc -l` · binarios de captura añadidos · tests tocados · patrones de secreto en `+` | 224 `contratos/esquemas-eventos/` + `base.yml`, `infra.yml`, ADR-064, `_Arquitectura.md`, `planes/00 Plan maestro.md`, `scripts/registrar_esquemas.py`, 19 en `docs/trabajo/…` · `0` · `0` · `0` · `0` | Igual que las rondas previas. |
| Lockfiles | PASS | blob de cada lockfile versionado HEAD vs `origin/dev` | `lockfiles=19 diferentes=0` | |
| Bóveda | PASS | `python3 scripts/verificar_boveda.py` | `TODO OK` rc=0 | |
| **CI del head `3da3dd548`** | **FAIL** | `gh api …/commits/3da3dd548/check-runs` · `gh api …/actions/jobs/144368779574` y su log | 10 `success` (incl. **`Los cinco corredores`** 16:09Z, Trivy, bootJar/docker, bóveda, PostgreSQL real) · 8 `skipped` · **1 `failure`: `Dependencias, secretos e imagen`**, paso `19b · escaneo de secretos`: gitleaks `leaks found: 1`, `RuleID generic-api-key`, `File .gitleaksignore`, `Line 786`, `Commit 504d5e960` | Clase `ENVIRONMENT`/historia, no contenido del lote: `504d5e960` es la **copia linealizada** (por el `git pull --rebase` de la ronda 2, ver «Desvíos» de la entrega) del commit de dev `534da43a3`; el valor es una fixture **sintética** de `PatronDeLogTest` en un comentario (ya retirado en `67d7af120`); `.gitleaksignore` de dev ignora la huella de `534da43a3:.gitleaksignore:generic-api-key:786` (línea 790), no la de la copia. `git diff origin/dev HEAD -- .gitleaksignore` → 0. En los heads `355147763` y `7b3cc1de5` ese job dio `success`; aparece ahora porque el rango que escanea gitleaks (`649247d0e^..8b92cd4c7`) cambió con el merge de dev. Igual es rojo en el PR y bloquea el merge. No se re-corrió (determinista). |

## Qué destraba el PASS (ronda 5)

1. **`_filas`** reconoce toda línea que GFM muestra como fila de la tabla de tópicos (pipe inicial con o sin espacio,
   sangría ≤3, tópico con o sin backticks) y, si es de un `aportaya.*` ya visto, `fila REPETIDA`. Kill-tests: `n3`, `n4`,
   `n5` → exit 1.
2. **`CITA`**: toda ocurrencia que empiece con `servicios/` o `plataforma/` y termine en `:N` es una cita a verificar,
   cualquiera sea la extensión o los caracteres de la ruta; una cita que no resuelve a un archivo real del repo (o no
   es `.java`) es fallo. Lista `a,b,c` con o sin espacios tras la coma. Kill-tests: `n1`, `n2`, `n6` → exit 1.
3. **Vía**: validar la vía de **cada** aparición de una cita de emisión, no la primera. Kill-test: `n7` → exit 1.
4. Los mutantes `n1`–`n7` (texto exacto en la tabla) al `.sh` de mutantes, más un control que no sea mentira → exit 0.
5. **CI**: dejar verde `Dependencias, secretos e imagen` sin reescribir historia publicada — p. ej. agregar a
   `.gitleaksignore` la huella `504d5e960be4ecf4bb25928a7c9a31f69b853416:.gitleaksignore:generic-api-key:786` con su
   comentario (copia linealizada de `534da43a3`, fixture sintética). `.gitleaksignore` está fuera de la lista literal
   del lote: decisión del orquestador (o el mismo cambio en dev).
6. El inventario y M2 **no** necesitan cambios: no regenerar salvo que cambie el código.

## No cubierto por el revisor

- Karapace en runtime y FAQ de `confluent.io` (mismos bloqueos de red que rondas previas; no se reintentó).
- Los 50 `SIN_PAYLOAD_ESTABLE` se contaron (`extraer`), no se revisaron uno por uno.
- Mi rastreo de tipos lee solo el primer argumento literal; los 26 sitios no literales (ternarios, enum, parámetro,
  constante) se validan por «literal en» (73/73) y por el rastreo del ejecutor, no por un parser propio completo.
- No se verificó si gitleaks queda verde con la huella propuesta (no se puede correr el `pull_request` desde acá).
- Las citas de las tablas de hallazgos (G-1…G-5) fuera de la tabla de tópicos no las verifica `--verificar` ni se les
  exigió; las de G-5 (`ConsumidorDeAvisosDeAccesoKafka.java:42`) y G-2 (`:121`, `:42`) se revisaron a mano: correctas.

## Limpieza

`docker compose … --profile base --profile esquemas down -v` (red `aportaya-interna` removida, `docker ps -q` → 0);
subject `prueba-revg4.auditoria.reporte_denegado-value` borrado (soft + `permanent=true`, `200 200`).

---

# Ronda 5 — REV-G5

> **VEREDICTO: PASS — 2 / 2 microtareas en PASS.** H5.S1.M1 **PASS**: los 15 mutantes de REV-G3/REV-G4 (reconstruidos
> por mí) y mis **20 mutantes nuevos** mueren todos (exit 1), los controles dan exit 0, el `.sh` del ejecutor reproduce
> `casos=48 vivos=0` y la tabla es idéntica a la del generador. H5.S1.M2 **PASS** (regresión contra un registry real
> nuevo). **No bloquea** (ver O-5): la CI del head tiene **1 job en rojo**, `Los cinco corredores`, por un test **ajeno al
> lote** que falla al azar (`CU14ReversaConReembolsoSolicitadoTest`, UUID aleatorio que contiene «437») y que dev corrigió
> en `7a361c9eb` **después** del merge de la rama; hay que mergear dev otra vez antes de integrar.

- Fecha: 2026-12-03 · Rama revisada: `claude/kong-g-schema-registry` @ `4eb382d28` (último commit 17:02 UTC; revisión
  arrancada 17:27 UTC, >10 min sin commits) · PR #577 (draft, sin cambiar).
- Entorno: `dockerd` local; `cp-kafka:7.7.1` de `mirror.gcr.io` (Docker Hub → 429) re-etiquetado;
  `cp-schema-registry:7.7.1` en caché; compose real `despliegue/compose/base.yml` (`kafka` + `schema-registry`).
  Registry **vacío** al empezar (`[]`).
- No se tocó código de producto, scripts del ejecutor ni el inventario. Mis scripts (`revg5_mutantes.py`,
  `revg5_niveles.py`) viven en el scratch de la sesión; cada mutación se describe abajo con su texto para reproducirla.

## Tabla

| ID | Veredicto | Comando (revisor) | Salida recortada | Motivo |
|---|---|---|---|---|
| Control sano | PASS | `python3 evidencia/H5.S1.M1-inventariar.py --verificar inventario/kafka.md; echo rc=$?` | `274 tipos · 26 listeners · 340 filas · citas leidas=487 · faltantes=0 · fallos=0` · `rc=0` | |
| R4-1…4 · `.sh` del ejecutor | PASS | `bash evidencia/H5.S1.M1-mutantes-verificar.sh` | 44 mutantes (r1–r8, m1–m4, p1–p12, n1–n7, s1–s13) `exit=1`, c1–c4 `exit=0` · `casos=48 (44 mutantes + 4 controles) vivos=0 invalidos=0` | Reproduce. |
| R4-1…3 · r1–r8 y n1–n7 reconstruidos por mí | PASS | `python3 -I revg5_mutantes.py` (copias temporales; `--verificar <copia>`; reconstruidos desde las tablas de las rondas 3 y 4, no desde el `.sh`) | r1 `fallos` (cita falsa tras `; `) · r2 (sin backticks tras `<br>`) · r3/r4 `fila REPETIDA … (lineas 215 y 216)` · r5 `PublicadorDeIndicadores.java:75` · r6 `BitacoraDeAccesos.java:58` · r7 `:12 no es un @KafkaListener` · r8 `dueno «entregas» y el esperado es «aportes»` · n1 `:65 es un @KafkaListener de [aporte_aplicado]` · n2 `application.yml:12 no es una cita … legible` · n3/n4/n5 `fila REPETIDA` · n6 `…/BitacoraDeCuenta.java:94 no es una cita … legible` · n7 `mas veces que sus 1 origen(es) reales` — **15/15 rc=1** | Cerrados. |
| **Mutantes NUEVOS de REV-G5 (20)** | PASS | `python3 -I revg5_mutantes.py` | **todos rc=1**: x01 `CU73VerificarCadena.java:9999` en `cadena_rota` → `fuera del archivo (146 lineas)` · x02 `AvisoDeAporteCobrado.java:1` (archivo real, línea que no emite) → `ese sitio no emite el tipo` · x03 tópico `aportaya.transparencia.Cadena_Rota` → `FALTA la fila de …cadena_rota` · x04 fila de `rol_asignado` con 5ª celda con cita falsa → `fila mal formada (5 celdas)` · x05 fila de `aporte_cobrado` con 3 celdas → `fila mal formada (3 celdas)` · x06 `### Continuacion` antes de la línea de `rol_asignado` → `linea con pipe y topico que no es fila de ninguna tabla` · x07 `\| \`…BitacoraDeCuenta.java:94\`` en la celda → `ese sitio no emite` · x08 `<!-- \`…BitacoraDeCuenta.java:94\` -->` en la celda → idem · x09 fila duplicada falsa dentro de `<!-- … -->` → `fila … no reconocida («<!--»)` · x10 `[ver](servicios/…/BitacoraDeCuenta.java:94)` → `no emite` · x11 cita real como texto de enlace con destino falso → `declara via «?»` · x12 `…BitacoraDeCuenta.java#L94` → `no es una cita … legible` · x13 U+200B dentro de la ruta → `no es una cita … legible` · x14 ruta con `\` → `referencia archivo:linea que no es una cita` · x15 dup con tópico `_aportaya.identidad.rol_asignado_` → `no reconocida` · x16 dup con fin de línea CRLF → `fila REPETIDA` · x17 consumidor `ConsumidorDePeriodoRecaudadoKafka.java:39, 9999` → `fuera del archivo (66 lineas)` · x18 separadora `\|---\|---\|---\|` (3 columnas) → `linea con pipe y topico que no es fila` · x19 ruta con `&#47;` → `no es una cita` · x20 `./servicios/…:94` → `no emite`. Controles: k1 espacios al final de la fila → rc=0 · k2 `<br>`→`<br/>` en consumidores → rc=0. `casos=37 mutantes=35 controles=2 vivos=[] controles_mal=[]` | Ninguna mentira pasa. |
| R4-5 `.gitleaksignore` | PASS | `git diff origin/dev HEAD -- .gitleaksignore` · `git show 504d5e960:.gitleaksignore \| sed -n 786p` · `md5sum` vs `534da43a3` · `grep abcdef123456 PatronDeLogTest.java` · `git rev-parse 504d5e960` · `grep '\*' .gitleaksignore` | +3 líneas (2 comentario + `504d5e960be4ecf4bb25928a7c9a31f69b853416:.gitleaksignore:generic-api-key:786`); la línea 786 es el **comentario** `# Fixture sintética de PatronDeLogTest (B-41): "token: abcdef123456"…`, md5 `5ee458b2…` **igual** en los dos commits; el valor es el literal del test (`:91`, que afirma que se enmascara a `[PROTEGIDO]`): relleno secuencial, no un secreto; SHA completo de 40, regla y línea exactas, **sin comodín** (el único `*` del archivo está en un comentario, línea 106); `504d5e960` es ancestro de HEAD y no de dev · job `Dependencias, secretos e imagen` → **`success`** (17:07:53Z) | Cerrado. |
| M1 generación reproducible | PASS | `python3 evidencia/H5.S1.M1-inventariar.py evidencia/H5.S1.M1-kafka-topics-list.txt` · `cmp` del bloque de la tabla «Topico» generado vs `inventario/kafka.md` | `TOTAL broker aportaya.*=334 · DLT=52 · … listeners=26 · topicos consumidos=53 · consumidos sin DLT=1 · descartes=0 · filas=340` · 342 líneas vs 342 · `TABLA_IDENTICA` | |
| Inventario vs ronda 4 | PASS | `git diff 3da3dd548 HEAD -- inventario/kafka.md` · `git show 3da3dd548:…/kafka.md \| grep -A1 '^\| Topico'` | +5/−3: la línea `\|---\|---\|---\|---\|` y el párrafo de cifras de la verificación; en `3da3dd548` el encabezado (`:62`) iba seguido directo de la 1ª fila (sin separadora: GFM no la mostraba como tabla) | Justificado (desvío declarado en la entrega); las 340 filas no cambian. |
| M2 `extraer --verificar` | PASS | `python3 scripts/registrar_esquemas.py extraer --verificar; echo rc=$?` | `leidos=237 · resueltos=237 · descartes=0 · tipos sin payload estable=50` · `224 esquemas en el codigo, 224 en disco, 0 con deriva` · `rc=0`; árbol limpio | |
| M2 registro ×2 | PASS | `no_proxy='*' python3 scripts/registrar_esquemas.py registrar --registry http://172.18.0.3:8081` dos veces | `rc1=0` `rc2=0` · `registrar: 224/224 subjects registrados con BACKWARD` ×2 · `diff` de las líneas `OK` → `IDS_IDENTICOS` | Idempotente. |
| M2 config | PASS | `curl $R/subjects` · `$R/config` · `$R/config/<s>` ×224 | `224` · `{"compatibilityLevel":"BACKWARD"}` · `BACKWARD=224` | |
| M2 3 niveles | PASS | `revg5_niveles.py` sobre un subject **no usado en rondas previas**: `transparencia.cadena_rota` (6 propiedades requeridas, `additionalProperties:false`), copia `prueba-revg5.…` | correcto: mismo esquema al real → `{'id': 211}`, versiones `[1]` · límite (`nota_revg5` opcional): `is_compatible: True`, `id 225`, `[1, 2]` · inválido a (quitar `severidad`) → `409 PROPERTY_REMOVED_FROM_CLOSED_CONTENT_MODEL` · inválido b (`severidad`→integer) → `409 TYPE_CHANGED` · real después `[1]` · copia borrada `200 200` | |
| Merge de dev | PASS (ver O-5) | `git merge-base --is-ancestor 9f1a128e3 HEAD` · `git log HEAD..origin/dev` · `git merge-tree --write-tree HEAD origin/dev` | `DEV_9f1a_MERGEADO` · dev avanzó a `3f6d9028c` (17:26 UTC, **después** del merge de la rama a las 17:02): lote I y `claude/mvp-flaky-pii` (incluye `7a361c9eb`, `57d15c6a9`) · `MERGE_LIMPIO_CON_DEV_NUEVO` | El dev vigente al cerrar la entrega está mergeado. |
| Alcance | PASS | `git diff --name-only origin/dev...HEAD` · `-- servicios plataforma apps \| wc -l` · binarios de captura añadidos · tests tocados | 224 `contratos/esquemas-eventos/` + `.gitleaksignore` (decisión del orquestador), `base.yml`, `infra.yml`, ADR-064, `_Arquitectura.md`, `planes/00 Plan maestro.md`, `scripts/registrar_esquemas.py`, 20 en `docs/trabajo/…` · `0` · `0` · `0` | |
| Lockfiles | PASS | blob de cada lockfile versionado HEAD vs `9f1a128e3` y vs `origin/dev` actual | `lockfiles=19 diferentes=0` (ambos) | |
| Bóveda | PASS | `python3 scripts/verificar_boveda.py` | `TODO OK` rc=0 | |
| CI del head `4eb382d28` | **no bloquea (O-5)** | `gh api …/commits/4eb382d28/check-runs` · `gh api …/actions/jobs/144442419640/logs` | `success=9` (incl. `Dependencias, secretos e imagen`, Trivy, bootJar/docker, bóveda, PostgreSQL real) · `skipped=8` · **`failure=1`: `Los cinco corredores`**, paso `14 · integrationTest`: `CU14ReversaConReembolsoSolicitadoTest > rechaza · A4 … FAILED` · `Expecting actual: "{… "eventoId": "31f979ff-857c-4a0b-bcd3-4cd73343786b" …}" not to contain: "437"` · `271 tests completed, 1 failed` | Clase **flaky preexistente**, no del lote: el `eventoId` es un UUID aleatorio que contiene «437» (`"437" in uuid → True`, posición 30) y el test busca un importe por subcadena; el lote no toca `servicios/` ni tests (`0`); dev lo corrigió en `7a361c9eb` («CU14 sin PII ya no falla al azar por UUID con "437"»), que **no** está en HEAD. No se re-corrió. |

## Observaciones (no bloquean)

- **O-5 (antes de integrar)**: mergear `origin/dev` @ `3f6d9028c` (merge limpio, comprobado con `merge-tree`) para traer
  `7a361c9eb`/`57d15c6a9` y dejar `Los cinco corredores` en verde sobre el head nuevo. No cambia nada del lote.
- **O-6**: los 20 mutantes de esta ronda (x01–x20) no están en el `.sh` del ejecutor; si se quiere que queden como
  regresión del verificador, sumarlos (texto en la tabla).
- **O-7**: el fallo de x11 (cita real como texto de un enlace con destino falso) sale como `declara via «?»`, no como
  «destino falso»: mata el mutante, pero el mensaje no nombra la mentira. Cosmético.

## No cubierto por el revisor

- Karapace en runtime y FAQ de `confluent.io` (mismos bloqueos de red que rondas previas; no se reintentó).
- Los 50 `SIN_PAYLOAD_ESTABLE` se contaron (`extraer`), no se revisaron uno por uno.
- Esta ronda no repitió el rastreo independiente de productores/consumidores de la ronda 4: el código de `servicios/` y
  `plataforma/` no cambió desde entonces (`git diff --name-only origin/dev...HEAD -- servicios plataforma` → 0) y la
  tabla es idéntica al generador.
- Las citas de la tabla de hallazgos G-1…G-5 siguen sin verificación automática (igual que en la ronda 4).
- No re-corrí la CI ni el `integrationTest` de `aportes` localmente; la clasificación del rojo se basa en el log del job
  y en el commit de dev que lo corrige.

## Limpieza

`docker compose … --profile base --profile esquemas down -v` (red `aportaya-interna` removida, `docker ps -q` → 0);
subject `prueba-revg5.transparencia.cadena_rota-value` borrado (soft + `permanent=true`, `200 200`); `dockerd` de la
sesión detenido al cerrar.
