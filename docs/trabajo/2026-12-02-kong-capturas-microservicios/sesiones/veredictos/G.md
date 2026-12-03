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
