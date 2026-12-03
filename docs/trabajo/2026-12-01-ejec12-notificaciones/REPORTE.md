# Reporte — EJEC-12 · Notificaciones del ciclo central + traza y cola muerta de Kafka

> **AVANCE: 85 / 86 — 98,8 % (1 DESCARTADO con motivo: H6.S2.M4; 0 sin cerrar).** **QA en VERDE: 0 rojas.** (relevo i, nube 2026-12-03: REV-12 final FAIL por **R12-22** (Media) corregido — los avisos de D-16 (`AvisosConsultados`, `RecordatoriosDeAportes`) respetan la `cadena_respaldo` `PUSH>CORREO`: salen por IN_APP + el PRIMER externo viable, el siguiente queda de respaldo; reproducido en ROJO 3/5 y en verde 5/5 sin debilitar; R12-23/R12-24/R12-25 (Bajas) cerrados; regresión notificaciones 278/0 `--rerun-tasks`; `ci_pasos.sh` 15/15; `merge-tree` exit 0 contra nice-mayer 6cda1983c. Los avisos de D-16 siguen HECHO contra DOBLES y apagados por omisión.)

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec12-notificaciones` (base `dev` + merge de
  `claude/mvp-ejec9-grant-delete`, como pidió la orquestadora). Sin PR, sin merge.
- Peldaño de evidencia por área (regla 30; R12-11: ajustado a la evidencia, y bajado donde el código cambió DESPUÉS de la
  verificación):
  - B-28 traza en consumidores Kafka: **VERIFIED** en el stack local real (misma traza en aportes, nucleo-financiero y
    notificaciones; 0 `sin-traza`). R12-03 (traza validada en Kafka, outbox, sobre y log) cambió el interceptor
    DESPUÉS del stack: esa parte está **TESTED** (broker real + Postgres real), no re-verificada en el stack.
  - B-13 cola muerta: **TESTED** con broker real, incluido un broker SIN auto-create (como TEST) y un permiso real
    revocado en el proceso real de notificaciones. No se ejercitó en el stack ni en TEST; la alerta sigue pendiente.
    Antes de H7 era **FAIL en despliegue** (R12-01: sin las `.DLT` se detenía el **oyente entero** —todos los tópicos que escucha, no solo esa partición; corregido en H9 por R12-20—); con H7 las DLT salen de
    `crear-topicos.sh` (probado contra el Kafka del compose de TEST).
  - R5-12 `X-Request-Id` no UUID: **TESTED** (capa web real con `MockMvc`).
  - B-41 `%n` literal: **VERIFIED** en los contenedores del stack (0 líneas). R12-07 (excepción enmascarada, JSON
    válido) cambió el patrón después: **TESTED** con el patrón real del archivo.
  - B-42 avisos del ciclo: **TESTED** en el proceso real de notificaciones con Kafka y Postgres reales y rol
    `svc_notificaciones` (re-corrido tras H7). El recorrido del stack (3 aportes → 3 envíos) es de ANTES de H7: vale
    como antecedente, no como verificación del código actual. H8 (nube): el consumidor quedó **ENCENDIDO por omisión**
    (D-14) y el aviso solo sale si el cobro trae `grupoNombre`/`periodoNumero` (pacto v2, B-58): **TESTED contra el
    doble del pacto**, no contra aportes real; con el aportes de hoy (v1) no sale ningún aviso.
  - H8 (R12-14/15/16/17): **TESTED** (pruebas dirigidas con control rojo donde se pudo + regresión 269/0 + CI).
- **Alcance real de B-42:** solo `APORTE_ACREDITADO` produce avisos. Grupo iniciado/sorteo, cuota por vencer/vencida y
  entrega acreditada **no** se pueden avisar sin cambios en los productores (sus eventos no traen al usuario
  destinatario): quedan `BLOQUEADO (DECISION_REQUIRED)`, ver Pendiente y D-5.

## H14 — REV-12 final: R12-22 (Media) y Bajas (relevo i, nube 2026-12-03) — HECHO 6/6 (peldaño TESTED)

- **Qué pasaba (R12-22):** `AvisosConsultados.avisar` y `RecordatoriosDeAportes.avisar` llamaban `cu80.despacharEn` por
  CADA canal encendido y permitido. Con PUSH y CORREO verificados y proveedor activo, el mismo hecho salía por los dos
  (la cadena `PUSH>CORREO` de `sql/60_semillas/15-eventos-y-plantillas.sql:31,54` se ignoraba). Reproducido en rojo con
  `CU80CadenaDeRespaldoD16Test` (base: prueba temporal de la revisora, m4): externos `[CORREO, PUSH]` en GRUPO_COMPLETO
  y en el recordatorio; la fila de bandeja era la del CORREO (R12-23).
- **Corrección:** el mismo camino que `AvisosDelCiclo`: `prepararEn` por canal permitido + `confirmarEn(prefijoDelHecho)`
  en la MISMA transacción (`AvisosConsultados.java` ~l.196-222, `RecordatoriosDeAportes.java` ~l.158-176). `confirmarEn`
  ordena IN_APP primero y luego la cadena, y sale por el PRIMER externo que pasa las puertas; los demás quedan en `CREADA`
  y `RespaldoDeCanales` (CU-83) los suprime si el elegido se entrega o confirma el siguiente si va a la cola muerta.
  Idempotente: `prepararEn` devuelve la misma notificación por clave y `confirmarEn` solo toca `CREADA` (`FOR UPDATE`).
- **Tres niveles:** correcto (PUSH+CORREO ⇒ 1 externo PUSH, CORREO en `CREADA`; mismo evento ×2 y re-publicación sin
  efectos nuevos; recordatorio ×2 ⇒ 1 externo), límite (sin PUSH ⇒ sale CORREO; PUSH a la cola muerta ⇒ sale el CORREO
  de respaldo, bandeja 1 fila), inválido (sin externos ⇒ solo IN_APP).
- **Bajas:** R12-23 cerrado con R12-22 (fila de bandeja = IN_APP); R12-24: frase del PLAN H13.S1.M1 corregida (no hay
  candado propio; ver Riesgos); R12-25: comentario de `application.yml:43` dice ahora «CONFIRMADA por Pablo».

## H13 — D-15 «siempre en bandeja» (relevo h, nube 2026-12-03) — HECHO 5/5 (peldaño TESTED)

**Decisión D-15 (Pablo, 2026-12-03):** «Sí, siempre en bandeja»: todo aviso que sale —correo, push o ambos— deja también
su fila en la bandeja de la app (historial completo).

- H13.S1.M1 **HECHO**: `DespachoDeAviso.materializar` deja la fila de bandeja para TODO canal; en un hecho multicanal
  (clave `<hecho><CANAL>`) una sola fila por hecho y usuario (`NotificacionRepositorio.hayBandejaDelHecho`, con
  `startsWith` que escapa los comodines de `LIKE`). Idempotencia: el reintento del mismo aviso no llega a materializar
  (AP-CU80-04 / `pasar` desde `CREADA`) y la base sostiene una fila por notificación (`uq_bandeja_entrada_notificacion_id`).
  Sin PII en logs: el cambio no agrega ninguna línea de log. `CU80AvisoDeAccesoTest` 4/4 con la prueba SIN cambios
  (`evidencia/H13-S1-M1-bandeja-siempre.txt`). Peldaño TESTED (PostgreSQL real, rol `svc_notificaciones`).
- H13.S1.M2 **HECHO**: `CU80PuertasTest#pushVerificadoConProveedor` **ajustada al requisito decidido** (antes exigía 0
  filas para un aviso solo PUSH —regla de B-42 que D-15 reemplaza—; ahora exige 1 fila y que sea la de ESA notificación y
  ESE usuario). Nueva `CU80BandejaSiempreTest` 5/5 en 3 niveles (multicanal ⇒ 1 fila; solo CORREO ⇒ 1 fila; respaldo
  tras cola muerta ⇒ sigue 1; reintento ⇒ sigue 1; clave con `_` ⇒ prefijo literal). Control rojo: con el código anterior
  caen 5 pruebas (incluida la roja original); los mutantes «LIKE en vez de startsWith» y «sin dedupe por hecho» mueren
  (`evidencia/H13-S1-M2-pruebas-d15.txt`).
- H13.S2.M1 **HECHO**: regresión notificaciones **273 pruebas, 0 fallos** (test 89, webTest 47, integrationTest 135,
  testBarrido 2; `contractTest` y `sagaTest` NO-SOURCE en este servicio: no hay nada que correr) + comun-mensajeria 54/0
  (test 32, integrationTest 19, e2eTest 1, testBarrido 2) con `check` y cobertura de los dos módulos en verde
  (`evidencia/H13-S2-M1-regresion.txt`). Dos tropiezos propios, registrados: (1) dos gradle se pisaron por un `--stop`
  y un relanzamiento míos → fallos «ApplicationContext failure threshold» en webTest (ENVIRONMENT, causado por mí; se
  mataron todos los procesos y se corrió UNA vez); (2) cobertura de comun-mensajeria 0,58 < 0,64 en un primer intento
  parcial: faltaban los `.exec` de integrationTest/e2eTest; con el DoD completo pasa.
- Cierre de las heredadas: **H10.S1.M4** (D-15) HECHO; **H10.S2.M1, H11.S3.M1, H12.S3.M2** HECHO (su única roja era
  D-15; re-corridas en H13 sobre el árbol actual). H10, H11 y H12 pasan a HECHO.
- H13.S2.M2 **HECHO**: `ci_pasos.sh` 15/15 «FALLOS: ninguno» sobre el árbol commiteado `ab6a4f40f`
  (`evidencia/H13-S2-M2-ci-pasos.txt`); 6d (`verificar_criterios.py`) en verde con los 3 criterios D-15 agregados a
  `docs/CasosDeUso/CU-80 Despachar una notificación.md`.
- H13.S2.M3 **HECHO**: `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` exit 0; nice-mayer
  (`85c3d8e1f`) es ancestro (`evidencia/H13-S2-M3-merge-tree.txt`).

## H12 — Avisos con destinatario consultado al servicio dueño (relevo g, nube 2026-12-03) — HECHO 8/8 (la regresión se cerró en H13)

**Decisión D-16 (tomada por la ORQUESTADORA, técnica, no de negocio; CONFIRMADA por Pablo el 2026-12-03 — REPORTE del ciclo central en nice-mayer `85c3d8e1f`: «Destinatarios de avisos: notificaciones consulta por API al servicio dueño (grupos, aportes, entregas); no se cambian eventos ajenos (EJEC-12g)»):** no se cambian los eventos de
otros servicios; notificaciones consulta la API del dueño con tiempo máximo, reintento solo idempotente y degradación
declarada (98.2). Donde la API no existe, doble del contrato en 3 niveles (regla 65) y se anota el endpoint faltante.

- H6.S2.M4: **DESCARTADO** — `despliegue/alertas/reglas.yml:3` «Cada regla es DATO: un detector (SQL de solo lectura)»;
  `evaluar_alarmas.py:78-84` solo acepta SQL o `@outbox_detenido*`; `prometheus.yml` sin `rule_files`. Evidencia
  `evidencia/H12-H6-S2-M4-descartado.txt`.
- Descubrimiento: ninguna de las consultas necesarias existe para una credencial de servicio (detalle en PLAN · H12).
- H12.S1.M1 **HECHO**: `ClienteDelDueno` (credencial de servicio, tiempo máximo explícito, reintento solo GET con backoff+jitter, circuit breaker, degradación declarada) — 9/9 contra el doble `DuenoDeEnsayo` (`evidencia/H12-S1-M1-cliente-del-dueno.txt`). Peldaño TESTED contra doble.
- H12.S1.M2 **HECHO**: 4 adaptadores + 4 pactos PROPUESTOS en `contratos/pactos/` (grupos `destinatarios-de-avisos`, aportes `abiertas-por-vencimiento`, entregas `aviso`, nucleo-financiero `saldo-disponible`) — 9/9 contra el doble en 3 niveles (`evidencia/H12-S1-M2-adaptadores.txt`).
- H1.S4.M1 `GRUPO_COMPLETO`, M2 `SORTEO_REALIZADO`, M4 `ENTREGA_ACREDITADA` (`AvisosConsultados`) y M3 `APORTE_POR_VENCER`/`APORTE_VENCIDO` (`RecordatoriosDeAportes`, trabajo diario con ShedLock y la escalera de CU-81): **HECHO contra DOBLE** — 8/8 + 3/3 con PostgreSQL real y rol `svc_notificaciones` (`evidencia/H1-S4-avisos-consultados.txt`). Consulta al dueño FUERA de la transacción; marca de consumido + avisos en UNA transacción; dueño caído ⇒ reintentable sin marcar; dueño que contradice al evento ⇒ cola muerta; dato que la plantilla exige y falta ⇒ no sale (sin «(sin dato)»). Consumidor y trabajo **APAGADOS por omisión** hasta que existan los endpoints.
- H12.S3.M2 **A MEDIAS**: regresión 322 pruebas, 1 roja = D-15 (`evidencia/H12-S3-M2-regresion.txt`); las 35 nuevas en verde.
- H12.S3.M3 **HECHO**: ColaMuerta ×5 5/5 (`evidencia/H12-S3-M3-colamuerta-cinco.txt`).
- H12.S3.M4 **HECHO**: `ci_pasos.sh` 15/15 «FALLOS: ninguno» (`evidencia/H12-S3-M4-ci-pasos.txt`); la 1.ª corrida dio 12/15 por tres fallas de este relevo (constante `TOKEN` leída como secreto; 7 pruebas sin criterio en la bóveda; variables de la cuenta de servicio sin valor en `generar_compose.py`), corregidas: criterios Gherkin en `docs/CasosDeUso/CU-80`/`CU-81` (patrón B-06), pruebas partidas, variables fuera del yml, `docker-compose.coolify.yml` regenerado con el generador oficial (+5 `URL_*`).
- H12.S3.M5 **HECHO**: `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` exit 0 (`evidencia/H12-S3-M5-merge-tree.txt`).
- H12.S3.M1 **HECHO**: merge `--no-ff` de nice-mayer `85c3d8e1f` sin conflictos (`evidencia/H12-S3-M1-merge.txt`). Trae la decisión de Pablo sobre **D-15** («todo aviso deja fila en la bandeja… se implementa en EJEC-12 (tanda 2)»): por instrucción de este relevo **no se tocó**; la roja `CU80AvisoDeAccesoTest#avisoConCorreoVerificado` sigue hasta la tanda 2.
  - **Desvío (error propio, corregido sin force):** el `git pull --rebase` previo al push LINEALIZÓ el primer merge: los 3 commits de nice-mayer quedaron COPIADOS (`f65294e1b`, `2e900a9ea`, `0c136919e`, contenido idéntico) y nice-mayer dejó de ser ancestro. Se corrigió con un segundo `git merge --no-ff origin/claude/nice-mayer-29szbv` (diff vacío, solo devuelve la ascendencia). Las copias quedan en la historia (quitarlas exigiría force). Desde acá, antes de empujar un merge se hace `git fetch` + `merge-base --is-ancestor` (fast-forward) en vez de `pull --rebase`.
- H12.S2.M1 **HECHO**: `ConsumidorDeHechosConsultadosKafka` lee los eventos tal como los emiten HOY grupos (CU-69/CU-60) y entregas (CU-28) — 3/3 (`evidencia/H12-S2-M1-borde-kafka.txt`); las `.DLT` de los 3 tópicos ya las crea `crear-topicos.sh` vía `listar_topicos.py`.

## H11 — 2.º merge de nice-mayer y B-58 contra el productor real (relevo f, nube 2026-12-03)

`git merge --no-ff origin/claude/nice-mayer-29szbv` (punta `b5d216f85`) dentro de la rama (sin rebase ni force). nice-mayer
no trae semántica nueva en notificaciones: solo `8a65f4579` (formato) y `5109a2b59` (partición del barrido de tamaño del
MISMO CU-83 que yo había partido en H10.S1.M3). Por eso los 4 conflictos:

| Archivo | Resolución |
|---|---|
| `CU83DespacharLote.java` | Mi lado (con `RespaldoAlResolver` R12-15) con los nombres de nice-mayer: campo `marcado` de tipo `MarcadoDelEnvio`, `llamada.enviarConTiempoMaximo(...)` |
| `LlamadaAlProveedor.java` (add/add) | nice-mayer (misma lógica; solo cambia el nombre del método y el javadoc) |
| `MarcadoDelEnvio.java` (nuevo de nice-mayer) + `ResultadoDelEnvio.java` (mío) | Uno solo: `MarcadoDelEnvio` con las dos llamadas `respaldo.entregado`/`respaldo.fallido` de R12-15; `ResultadoDelEnvio` borrado (era el mismo código) |
| `CU83VenenoRolRealTest.java`, `CU83DespachoDeLaColaTest.java` | Pruebas de nice-mayer (`CU83VenenoRolRealTest` 3 + `CU83ReservaRolRealTest` 3 sobre `BaseDeDespachoConRolReal`), con el parámetro `RespaldoAlResolver.NINGUNO` en el constructor. Mis `BaseDeVenenoRolReal` y `CU83ReplicasRolRealTest` borrados: los 6 `@Test` y sus cuerpos son los mismos (comparación en la evidencia). Ninguna aserción tocada |

`docs/trabajo/2026-12-01-mvp-ciclo-central/*`: idéntico a nice-mayer (diff vacío).

## H10 — Fusión de `origin/claude/nice-mayer-29szbv` en esta rama (relevo e, nube 2026-12-02)

Motivo: la integración 17 (INTEG-4) falló: `git merge --no-ff` de esta rama (`735fa3136`) sobre nice-mayer dio CONFLICT
en 6 archivos de código. Se hizo al revés, como se pidió: `git merge --no-ff origin/claude/nice-mayer-29szbv` DENTRO de
esta rama (sin rebase, sin force). Causa común: esta rama partía de `86e6e903e` + EJEC-9 `5dd55cacd` (R9-02), y
nice-mayer trae después EJEC-9 R9-07/R9-09/R9-10 (`91442aadb`, `c10d8cde4`) y EJEC-2 B-06 (`fcb7e6168`).
`docs/trabajo/2026-12-01-mvp-ciclo-central/*`: no tuvo conflicto; queda idéntico a nice-mayer (`git diff --stat
origin/claude/nice-mayer-29szbv -- docs/trabajo/2026-12-01-mvp-ciclo-central` vacío).

| Archivo en conflicto | Lado nice-mayer | Lado EJEC-12 | Resolución (ambos comportamientos) |
|---|---|---|---|
| `notificaciones/.../aplicacion/CU83DespacharLote.java` (4 bloques) | R9-07/R9-09/R9-10: marca del lote, `reclamar` por envío, `TOMADO_POR_OTRA_REPLICA`, `tiempo-maximo-del-proveedor` validado al arrancar, llamada al proveedor con tiempo máximo en hilos virtuales | R12-15 (`0c30f53ce`): `RespaldoAlResolver` (campo, parámetro del constructor, interfaz con `NINGUNO`) y las 3 llamadas `respaldo.fallido` (sin proveedor, `aColaMuerta`) / `respaldo.entregado` (ENVIADO), dentro de la transacción que marca. El resto de mi lado era solo formato (spotless `47ed93a9d`) | Base = versión nice-mayer completa; re-aplicados los 4 cambios semánticos de R12-15 en los mismos tres puntos (ahora dentro de `registrar(...)`/`marcar(...)` de R9-07). El constructor queda con `tiempoMaximoDelProveedor` Y `respaldo` |
| `notificaciones/.../infraestructura/EnvioRepositorio.java` (1) | `reservarLote` solo pone la marca del lote; el intento se cuenta en `reclamar` (R9-07) | solo reformateo spotless del `reservar` viejo | Gana nice-mayer (mi lado no tenía semántica propia) |
| `notificaciones/.../infraestructura/NotificacionRepositorio.java` (1) | B-06 agrega `eventoPorTipo(dsl, tipo)` | B-42/R12-06/R12-21 agregan `lista`, `pagoVisto`, `eventoPorTipo(dsl, tipo)` (misma firma, misma consulta: activo + tipo), `pendientesDe`, … | Se conserva mi bloque entero y un solo `eventoPorTipo` (duplicar la firma no compila); el consumidor B-06 de nice-mayer lo usa sin cambios |
| `notificaciones/.../aplicacion/CU80DespacharNotificacion.java` (1) | B-06: `IDIOMA_POR_OMISION = "es-BO"` porque las semillas guardan `es-BO` | B-42: CU-80 ya no elige plantilla (lo hace `DespachoDeAviso` con `"es"`) y `PlantillaRepositorio` acepta `es` o `es-*`, la exacta gana | Se queda mi lado (la constante no tiene usos en CU-80 fusionado) + comentario que explica que `es-BO` sembrado se encuentra igual. Lo que B-06 corregía queda cubierto |
| `notificaciones/src/main/resources/application.yml` (2) | R9-09: `tiempo-maximo-del-proveedor: PT2S`; `tanda: 30` (4 × 30 × 2 s = 240 s < PT5M; 30 × 2 s < PT2M) | B-42: `max-intentos: 5`; B-58/D-14: `notificaciones.avisos-del-ciclo.habilitado: true` (mi lado mantenía `tanda: 50` = base) | Las tres claves: `max-intentos: 5`, `tiempo-maximo-del-proveedor: PT2S`, **`tanda: 30`** (la restricción de R9-09: con 50 `DespachoDeLaCola` no arranca, lo fija `laConfiguracionQuePermiteElDobleEnvioNoArranca`) y el bloque `avisos-del-ciclo` encendido |
| `notificaciones/src/test/.../CU83DespachoDeLaColaTest.java` (1) | R9-09: además afirma `lockAtMostFor = PT5M` | solo reformateo | Gana nice-mayer (aserción más fuerte, nada debilitado). Ajuste mínimo fuera del bloque: la sonda del constructor de R9-09 recibe además `RespaldoAlResolver.NINGUNO` (parámetro nuevo de R12-15); sin eso no compila. Sigue afirmando «debe superar» |

Auto-fusionados sin conflicto y revisados: `BaseDeNotificaciones` y `CU83VenenoRolRealTest` ya pasan `tiempoMaximo` y
`respaldo` al constructor.

**Verificación posterior al merge (H10.S2):**
- Regresión `{comun-mensajeria,notificaciones}:{spotlessCheck,check,test,webTest,integrationTest,contractTest,sagaTest,e2eTest,testBarrido,jacocoTestCoverageVerification} --rerun-tasks --continue`:
  1.ª ROJA (Spring no arrancaba: `found duplicate key notificaciones` en `application.yml` — B-06 había agregado
  `aportaya.notificaciones.aviso-de-acceso` arriba, auto-fusionado, y B-58 `aportaya.notificaciones.avisos-del-ciclo`
  abajo; PRODUCT_BUG del merge → un solo bloque con las dos claves; y spotless del CU-83 de nice-mayer → `spotlessApply`).
  2.ª ROJA (3): `CU80AvisoDeAccesoTest` ×2 — CU-80 devolvía `SUPRIMIDA` «No hay proveedor activo para el canal CORREO.»
  (B-42 pregunta la ruta ANTES de escribir; la semilla real deja `CORREO_SMTP` inactivo) → la prueba declara un proveedor
  de correo activo dentro de su transacción que se deshace (precondición, aserciones intactas); y `BarridoTest` tamaño
  (`CU83DespacharLote` 372, `CU83VenenoRolRealTest` 392; ya 335/381 en nice-mayer) → H10.S1.M3: `LlamadaAlProveedor` y
  `ResultadoDelEnvio` extraídos sin cambio de comportamiento (CU-83 280 líneas) y la prueba partida en
  `BaseDeVenenoRolReal` + `CU83VenenoRolRealTest` (4) + `CU83ReplicasRolRealTest` (2). 3.ª: **283 pruebas, 1 roja** (D-15).
- `ColaMuertaSinAutoCreateKafkaTest` ×5 con `--rerun-tasks`: 5/5 BUILD SUCCESSFUL.
- `ci_pasos.sh` (15 pasos de EJEC-7): 15/15 exit 0, «FALLOS: ninguno», sin diff en `sql/`, catálogo, Postman, k8s, Compose.
- Esquema ×2 (`psql -f sql/aplicar.sql` dos veces, Postgres 16): exit 0 y exit 0, 463 tablas (= integraciones 15/16).

**D-15 (la roja que queda).** Mismo caso, aserciones opuestas: un aviso obligatorio de SEGURIDAD despachado por CU-80 por
UN solo canal externo cuyo evento no tiene plantilla `IN_APP`. B-06 (`CU80AvisoDeAccesoTest:68`, CORREO) exige una fila
en `bandeja_entrada`; B-42 (`CU80PuertasTest:69-71`, PUSH) exige cero («la bandeja es solo del canal IN_APP», que es lo que
dice la skill `notificaciones-consentimiento`, tabla de canales). Se probó «despacho directo de un solo canal deja bandeja
siempre»: B-06 verde, `CU80PuertasTest` rojo (`expected: 0 but was: 1`) → revertido. Quedó la regla de B-42 (revisada
por REV-12 ×4 y alineada con la skill). Camino que la skill sugiere y que está fuera de este lote: plantilla `IN_APP` de
`ACCESO_DE_OPERADOR_CAMBIADO` en las semillas («los eventos tienen plantilla vigente en los tres canales») y que
`AvisoDeAccesoDeOperador` despache también `IN_APP`. Dueños: CU-80 / EJEC-2 (B-06) / Pablo.

## Completado

| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| H14.S1.M1 | R12-22/R12-23 reproducidos en rojo (3/5: externos `[CORREO, PUSH]`, bandeja en CORREO) | `./gradlew :servicios:notificaciones:integrationTest --tests '*CU80CadenaDeRespaldoD16Test*' --rerun-tasks` (código previo) | PASS (rojo esperado) → `evidencia/H14-S1-M1-rojo-r1222.txt` |
| H14.S1.M2 | Avisos de D-16 salen por IN_APP + el primer externo de la cadena; respaldo al fallar; idempotente | mismo comando | PASS 5/5 → `evidencia/H14-S1-M2-verde-r1222.txt` |
| H14.S2.M1 | R12-24 y R12-25 corregidos | `grep` | PASS → `evidencia/H14-S2-M1-bajas.txt` |
| H14.S3.M1 | Regresión notificaciones sin rojas | `./gradlew :servicios:notificaciones:{spotlessCheck,test,webTest,integrationTest,contractTest,sagaTest,testBarrido} --rerun-tasks --continue` | PASS 278/0 → `evidencia/H14-S3-M1-regresion.txt` |
| H14.S3.M2 | Réplica de CI sobre `a312e20c1` | `ci_pasos.sh` | PASS 15/15 «FALLOS: ninguno» → `evidencia/H14-S3-M2-ci-pasos.txt` |
| H14.S3.M3 | Sin conflictos contra nice-mayer `6cda1983c` | `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` | PASS exit 0 → `evidencia/H14-S3-M3-merge-tree.txt` |
| H13.S1.M1 | D-15: un aviso que sale solo por CORREO deja su fila en la bandeja (la roja de B-06 en verde, prueba sin tocar) | `./gradlew :servicios:notificaciones:integrationTest --tests '*CU80AvisoDeAccesoTest*' --rerun-tasks` | PASS 4/4 → `evidencia/H13-S1-M1-bandeja-siempre.txt` |
| H13.S1.M2 | D-15: una fila por hecho (multicanal, respaldo, reintento) y prefijo literal; `CU80PuertasTest` ajustada al requisito decidido | `--tests '*CU80PuertasTest*' --tests '*CU80BandejaSiempreTest*'` + control rojo + 2 mutantes | PASS 6/6 + 5/5; control rojo cae; mutantes muertos → `evidencia/H13-S1-M2-pruebas-d15.txt` |
| H13.S2.M1 | Regresión completa sin rojas (y H10.S2.M1, H11.S3.M1, H12.S3.M2, H10.S1.M4 cerradas) | `./gradlew :servicios:notificaciones:{spotlessCheck,test,webTest,integrationTest,contractTest,sagaTest,testBarrido}` + DoD de 10 corredores de comun-mensajeria `--rerun-tasks` | PASS 273/0 + 54/0, cobertura y check → `evidencia/H13-S2-M1-regresion.txt` |
| H13.S2.M2 | Réplica de CI sobre `ab6a4f40f` | `ci_pasos.sh` | PASS 15/15 «FALLOS: ninguno» → `evidencia/H13-S2-M2-ci-pasos.txt` |
| H13.S2.M3 | Sin conflictos contra nice-mayer | `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` | PASS exit 0 → `evidencia/H13-S2-M3-merge-tree.txt` |
| H11.S1.M1 | 2.º merge de nice-mayer (`b5d216f85`) con los 4 conflictos de CU-83 resueltos (tabla H11) | `grep` de marcadores + `./gradlew :servicios:notificaciones:spotlessCheck compileJava compileTestJava :plataforma:comun-mensajeria:compileTestJava` | PASS → `evidencia/H11-S1-M1-merge-y-compilacion.txt` |
| H11.S1.M2 | El merge inverso (rama sobre nice-mayer `b5d216f85`) no tiene conflictos | `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` | PASS exit 0 → `evidencia/H11-S1-M2-merge-inverso.txt` |
| H11.S2.M1 | B-58: el consumidor de notificaciones lee lo que el productor REAL de aportes (EJEC-8) escribe en su outbox —v2 con rótulo, v1 sin rótulo, recargo— y rechaza el rótulo roto. Ya no es solo contra el doble | `:servicios:aportes:integrationTest --tests "*CU21EventoDeAporteTest*"` (captura) + `:servicios:notificaciones:test --tests "*ConsumidorContraProductorRealTest*"` | PASS 7/7 productor, 4/4 + 26/26 consumidor, control rojo cae → `evidencia/H11-S2-M1-b58-productor-real.txt` |
| H11.S3.M3 | Réplica de CI sobre el árbol commiteado `69f55a2f3` | `bash …/ejec7-importe-con-moneda/evidencia/ci_pasos.sh` | PASS 15/15 «FALLOS: ninguno» → `evidencia/H11-S3-M3-ci-pasos.txt` |
| H11.S3.M2 | `ColaMuertaSinAutoCreateKafkaTest` determinista tras el 2.º merge | 5 × `:plataforma:comun-mensajeria:test --tests "*ColaMuertaSinAutoCreateKafkaTest*" --rerun-tasks` | PASS 5/5 → `evidencia/H11-S3-M2-colamuerta-cinco.txt` |
| H11.S3.M4 | Esquema ×2 sobre el árbol del 2.º merge | `psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql` ×2 | PASS exit 0 ×2, 463 tablas → `evidencia/H11-S3-M4-esquema-x2.txt` |
| H10.S1.M1 | Merge de nice-mayer en la rama con los 6 conflictos resueltos (tabla H10) | `grep` de marcadores + `git diff --check` + `compileJava compileTestJava` | PASS → `evidencia/H10-S1-M1-merge-y-compilacion.txt` |
| H10.S1.M2 | El merge inverso (rama sobre nice-mayer) no tiene conflictos, también con la punta nueva `d89dcaed1` | `git merge-tree --write-tree` | PASS exit 0 → `evidencia/H10-S1-M2-merge-inverso.txt` |
| H10.S1.M3 | Barrido de tamaño en verde tras partir CU-83 y su prueba sin cambiar comportamiento | `./gradlew :servicios:notificaciones:testBarrido --rerun-tasks` | PASS → `evidencia/H10-S1-M3-barrido.txt` |
| H10.S2.M2 | `ColaMuertaSinAutoCreateKafkaTest` determinista | 5 × `:plataforma:comun-mensajeria:test --tests "*ColaMuertaSinAutoCreateKafkaTest*" --rerun-tasks` | PASS 5/5 → `evidencia/H10-S2-M2-colamuerta-cinco.txt` |
| H10.S2.M3 | Réplica de CI | `ci_pasos.sh` | PASS 15/15 «FALLOS: ninguno» → `evidencia/H10-S2-M3-ci-pasos.txt` |
| H10.S2.M4 | Esquema ×2 sin deriva | `psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql` ×2 | PASS exit 0 ×2, 463 tablas → `evidencia/H10-S2-M4-esquema-x2.txt` |
| H9.S1.M1 | R12-18: `ColaMuertaSinAutoCreateKafkaTest` con un `@KafkaListener` (y `groupId`) por tópico: el tópico CON DLT avanza aunque el SIN DLT esté trabado, en cualquier orden de lote. Causa (INFORME REV-12 §3): un solo consumidor para los dos tópicos; cada fallo de publicación en la DLT inexistente re-buscaba TODAS las particiones del lote. Sin tocar timeouts, reintentos ni aserciones | `./gradlew :plataforma:comun-mensajeria:test --tests "*ColaMuertaSinAutoCreateKafkaTest*" --rerun-tasks` | PASS (`fb9a3ae79`) |
| H9.S1.M2 | 10 corridas seguidas con `--rerun-tasks` | bucle de 10 × el comando anterior | PASS 10/10, ~15 s cada una, 0 re-búsquedas de la partición CON DLT emparejadas con el SIN DLT → `evidencia/H9-S1-M2-r1218-diez-corridas.txt` |
| H9.S2.M1 | R12-20: el javadoc de `ConfiguracionMensajeria`/`VerificadorDeColasMuertas`/`AvisoDeColaMuerta`, el texto del ERROR y la descripción de la métrica dicen lo que pasa: sin la DLT de un tópico se detiene el OYENTE entero (todos sus tópicos o su patrón), no solo la partición. Sin cambio de comportamiento | `./gradlew :plataforma:comun-mensajeria:compileJava compileTestJava spotlessCheck` + `grep -rn "particion queda detenida\|DETIENE su" plataforma/comun-mensajeria/src` | PASS (exit 0; grep vacío) → `evidencia/H9-S2-M1-r1220-frase.txt` |
| H9.S3.M1 | R12-21a: un envío externo que va a la cola muerta deja su notificación `FALLIDA` también sin respaldo pendiente (antes quedaba `EN_COLA` para siempre y `externoEnCurso` la contaba) — `RespaldoDeCanales.fallido` | `./gradlew :servicios:notificaciones:integrationTest --tests "*CU80CanalesTest*" --rerun-tasks` | control rojo (`expected "FALLIDA" but was "EN_COLA"`) → PASS 7/7 → `evidencia/H9-S3-r1221-respaldo.txt` |
| H9.S3.M2 | R12-21b: los eventos de outbox del respaldo resuelto desde CU-83 (encolado/suprimido) llevan el `correlation_id` de la notificación (el del cobro), no la traza del lote | mismo | control rojo (traza del lote) → PASS 7/7 → misma evidencia |
| H9.S4.M1 | R12-19 registrado en Pendiente con dueño (EJEC-8 / integración) | `grep -n "R12-19" REPORTE.md` | PASS (fila en Pendiente) |
| H9.S5.M1 | Regresión `--rerun-tasks` de `comun-mensajeria` + `notificaciones`, todos los corredores + spotless + cobertura | `./gradlew {:plataforma:comun-mensajeria,:servicios:notificaciones}:{spotlessCheck,check,test,webTest,integrationTest,contractTest,sagaTest,e2eTest,testBarrido,jacocoTestCoverageVerification} --rerun-tasks --continue` | PASS 271/0/0 omitidas, 3 corridas (2 seguidas + 1 tras el renombre) → `evidencia/H9-S5-M1-regresion.txt` |
| H9.S5.M2 | Réplica de CI | `bash ci_pasos.sh` (de EJEC-7) sobre el árbol commiteado `9d56835f9` | 1.ª ROJA (`verificar_criterios`: nombres de las 2 pruebas nuevas, TEST_BUG de convención) → 2.ª «FALLOS: ninguno», 15 × exit=0 → `evidencia/H9-S5-M2-ci-pasos.txt` |
| H2.S1.M1 | Causa de B-28 demostrada: Spring Boot 3.5 pide `ObjectProvider<RecordInterceptor<Object,Object>>` y el bean era `<String,String>`; dentro del listener el MDC llegaba `null\|null` | `./gradlew :plataforma:comun-mensajeria:test --tests "*TrazaKafkaTest*"` (antes del fix) + `javap -v` de `KafkaAnnotationDrivenConfiguration` | FAIL esperado → `evidencia/H2-b28-traza-kafka.txt` |
| H2.S1.M2 | El `trace_id`/`correlation_id` del evento llega al MDC del hilo de todo `@KafkaListener` | `./gradlew :plataforma:comun-mensajeria:test --tests "*TrazaKafka*"` | PASS (3/3) → `evidencia/H2-b28-traza-kafka.txt` |
| H3.S1.M1 | Un mensaje que falla siempre termina en `<tópico>.DLT` con su `trace_id` y la cabecera `kafka_dlt-original-topic`, tras exactamente 1 + `maximo` intentos | `./gradlew :plataforma:comun-mensajeria:test --tests "*ColaMuertaKafkaTest*"` | PASS; rojo con el manejador viejo (DLT vacía) → `evidencia/H3-b13-cola-muerta.txt` |
| H3.S1.M2 | Lo ilegible (`IllegalArgumentException`) va a la DLT sin reintentos | mismo | PASS (1 intento) |
| H4.S1.M1 | Las líneas de log terminan en salto de línea real; causa demostrada (logback imprime literal el primer `%palabra` pegado al `)` de un conversor compuesto) | `./gradlew :plataforma:comun-web:test --tests "*PatronDeLogTest*"` | rojo (`...APLICADO%n`) → verde → `evidencia/H4-b41-patron-log.txt` |
| H1.S1.M1 | CU-80 encuentra la plantilla real `es-BO` pidiendo `es` (antes no encontraba NINGUNA plantilla real) | `./gradlew :servicios:notificaciones:integrationTest --tests "*CU80AvisosDelCicloTest*"` | rojo sin el fix (`No hay plantilla aprobada ... APORTE_ACREDITADO_IN_APP`) → verde → `evidencia/H1-S1-S2-cu80-avisos-del-ciclo.txt` |
| H1.S1.M2 | CU-80 deja `envio_notificacion` (clave `(evento, pago, canal)`, proveedor, costo con moneda) + `cola_envio` (partición por categoría); bandeja solo en `IN_APP` | `--tests "*CU80*"` (CU80Test, CU80PuertasTest) | PASS (CU80Test 10/10, CU80PuertasTest 6/6) |
| H1.S1.M3 | `preparar` / `confirmar` / `cancelar`: preparar no envía; confirmar dos veces deja 1 envío; cancelar deja 0 | `CU80AvisosDelCicloTest` | PASS 4/4 con `SET LOCAL ROLE svc_notificaciones` |
| H1.S2.M1 | `AvisosDelCiclo` idempotente por `event_id` (`evento_consumido`); aplicado antes que cobrado ⇒ excepción reintentable sin marcar consumido | `CU80AvisosDelCicloTest` | PASS |
| H1.S2.M2 | Proceso REAL de notificaciones + Kafka real + Postgres real + rol `svc_notificaciones`: cobrado → aplicado (×2 mismo id) → re-emitido ⇒ UN envío en `cola_envio`; log con `traza=<trace_id>`; el evento emitido lleva `metadatos.trace_id` | `./gradlew :servicios:notificaciones:integrationTest --tests "*CU80AvisosDelCicloKafkaTest*"` | PASS → `evidencia/H1-S2-M2-kafka-real-proceso.txt` |
| H1.S2.M3 | Tres pactos de consumo (`aportes-notificaciones-aporte-cobrado.json`, `nucleo-financiero-notificaciones-aporte-aplicado.json`, `…-aporte-no-aplicado.json`) leídos por el test del borde; inválidos rechazados | `./gradlew :servicios:notificaciones:test --tests "*ConsumidorDeAvisosDelCicloKafkaTest*"` | PASS 13/13 → `evidencia/H1-S2-M3-pactos.txt` |
| H1.S2.M4 | Eventos sin destinatario registrados con los campos faltantes (no se escribió consumidor especulativo) | revisión de este REPORTE (Pendiente / D-5) | registrado |
| H6.S1.M1 | R5-12: un `X-Request-Id` que no es UUID canónico (ni 32 hex de NGINX) se reemplaza por una traza nueva y no se propaga; antes era 500 AP-INT-01 en todo caso de uso que hace `UUID.fromString(traza)`; un UUID válido sí se propaga (en minúsculas) | `./gradlew :plataforma:comun-web:webTest --tests "*TrazaWebTest*"` | rojo 8/10 → verde 10/10 → `evidencia/H6-S1-r512-traza-no-uuid.txt` |
| H6.S2.M1 | Al ir a la DLT: WARN con tópico/partición/offset/`event_id`/clase del error (sin contenido) y contador `aportaya.kafka.cola_muerta{topico}` | `./gradlew :plataforma:comun-mensajeria:test` | PASS → `evidencia/H6-S2-cola-muerta-reprocesable.txt` |
| H6.S2.M2 | `ReprocesoDeColaMuerta` (bean de plataforma): republica `<tópico>.DLT` al tópico original con las cabeceras del evento, una vez por mensaje (grupo `reproceso-<tópico>`) | mismo (`ColaMuertaKafkaTest#fallaPorPermisoYSeRecuperaReprocesando`) | PASS: reproceso=1, aplicado 1 vez, 2.º reproceso=0 |
| H6.S2.M3 | Escenario REV-8 en el proceso real: `REVOKE INSERT ON notificaciones.notificacion FROM svc_notificaciones` → `PSQLException` → reintentos → DLT (0 filas a medias) → `GRANT` → reproceso → 3 avisos preparados, `evento_consumido`=1 | `./gradlew :servicios:notificaciones:integrationTest --tests "*KafkaTest*"` | PASS → `evidencia/H6-S2-cola-muerta-reprocesable.txt` |
| H7.S1.M1 | R12-01: `listar_topicos.py` agrega `<tópico>.DLT` por cada tópico que un `@KafkaListener` consume (literal, arreglo o `topicPattern`, también por constante); `crear-topicos.sh` las crea; `test_listar_topicos.py` falla si aparece un oyente ilegible o un consumido sin DLT | `python3 -I scripts/test_listar_topicos.py`; `crear-topicos.sh` contra el Kafka del compose de TEST (`auto.create=false`) | PASS: 19 oyentes, 48 consumidos, 48 DLT creadas, ninguna falta → `evidencia/H7-S1-M1-dlt-en-crear-topicos.txt` |
| H7.S1.M2 | R12-01: si publicar en la DLT falla → ERROR + `aportaya.kafka.cola_muerta.fallo_publicacion{topico}` (antes: 0, traba invisible); al arrancar, `VerificadorDeColasMuertas` nombra las DLT que faltan (literal y por patrón) y publica `aportaya.kafka.cola_muerta.faltante` | `./gradlew :plataforma:comun-mensajeria:test` (`ColaMuertaSinAutoCreateKafkaTest`, broker real sin auto-create) | PASS: con DLT el mensaje de atrás se procesa; sin DLT el contador sube y al crearla se destraba → `evidencia/H7-S1-plataforma-rev12.txt` |
| H7.S1.M3 | R12-12: el reproceso no pasa del offset final que encontró al empezar y cuenta reprocesos por mensaje (cabecera `aportaya_reprocesos`); al tope (3) queda ESTACIONADO, contado y logueado | `ReprocesoDeColaMuertaKafkaTest#elReprocesoNoEntraEnBucle` | PASS: 3 corridas × 1 republicación, la 4.ª estaciona; 4 intentos en total (antes 13 175 en 30 s) |
| H7.S1.M4 | R12-03/R12-13: una sola regla (`bo.aportaya.plataforma.dominio.Traza.canonico`) para `X-Request-Id`, `trace_id`/`correlation_id` de Kafka, metadatos del outbox, sobre del relevo y el `event_id` del WARN | `TrazaCanonicaTest`, `InterceptorDeTrazaKafkaTest` (inyección con saltos de línea y comillas), `OutboxTrazaRepositorioTest` (Postgres real), `TrazaWebTest` | PASS → `evidencia/H7-S1-plataforma-rev12.txt` |
| H7.S1.M5 | R12-04/R12-06: el cobro lee `tipo`; solo `APORTE_PERIODICO` (o sin tipo, eventos viejos) se avisa; `RECARGO_MORA` y otros se registran sin aviso; el aplicado decide por la marca «cobro de este pago visto», no por el conteo de avisos | `CU80AvisosDelCicloTest` (6, rol real) | PASS → `evidencia/H7-notificaciones-rev12.txt` |
| H7.S2.M1 | R12-02: punto de invocación del reproceso sin exponer HTTP (proceso de una vez con `aportaya.kafka.reproceso.topico`) + runbook `docs/operacion/reproceso-cola-muerta.md` | `ReprocesoPorArranqueTest` | PASS (el comando del runbook no se ejecutó contra un servicio real) |
| H7.S2.M2 | R12-05: un canal sin plantilla o con variable faltante queda `SUPRIMIDA` con su motivo; IN_APP sale igual | `CU80CanalesTest#unCanalSinPlantillaNoTumbaALosDemas` | PASS |
| H7.S2.M3 | R12-08: `canales_permitidos` del catálogo y `cadena_respaldo`: bandeja + UN solo canal externo, el primero viable de la cadena | `CU80CanalesTest#respetaLaCadenaDeRespaldo` | PASS (PUSH>CORREO: sale PUSH, CORREO «Respaldo no necesario») |
| H7.S2.M4 | R12-09: el consumidor de avisos queda APAGADO por omisión (`aportaya.notificaciones.avisos-del-ciclo.habilitado=false` en `application.yml`) mientras D-1 siga abierta | `ConsumidorDeAvisosDelCicloKafkaTest#apagadoPorOmision` | PASS |
| H7.S2.M5 | R12-07: la excepción pasa por `%maskPii` en los dos patrones (una sola vez); documento de identidad rotulado enmascarado; el JSON del appender ESTRUCTURADO se escapa (`%json`) y parsea | `PatronDeLogTest` (rojo 3/6 → verde 6/6) | PASS → `evidencia/H7-S2-M5-r1207-logs.txt` |
| H7.S2.M6 | R12-11: peldaños de este reporte ajustados a la evidencia; R12-10 registrado | revisión | hecho |
| H5.S1.M2 | Regresión `--rerun-tasks`: final tras H7 con plataforma + los 15 servicios (5 037 pruebas, 0 fallos); antes, los módulos tocados y los 7 servicios con `@KafkaListener` | ver `evidencia/H5-M2-regresion.txt` | PASS (0 fallos) |
| H1.S3.M1 | Stack local real (15 servicios + gateway + NGINX + Kafka): un aporte acreditado produce exactamente UNA fila en `cola_envio` (3 pagos → 3 envíos IN_APP `PENDIENTE`, partición TRANSACCIONAL); la traza `53754107-…` aparece en aportes, nucleo-financiero y notificaciones; re-publicar el `aporte_aplicado` (mismo `event_id` y re-emitido) no suma; con notificaciones apagado el evento espera en Kafka y al volver se procesa una vez; 0 líneas con `%n` literal en 5 contenedores | `bash despliegue/ensayos/ciclo_central_stack.sh` + `python3 scripts/ciclo_central_recorrido.py` (de la rama ejec5) + consultas SQL + `kafka-console-producer` | PASS → `evidencia/H1-S3-stack-local.txt`, `evidencia/H1-S3-recorrido-ejec5-recorrido-20261202-023628.txt` |
| H5.S1.M1 | Pasos de CI de EJEC-7 | `bash …/ejec7-importe-con-moneda/evidencia/ci_pasos.sh` | **FALLOS: ninguno** en la 2.ª, 3.ª (tras H6) y 4.ª corrida (tras H7) (1.ª: 2 rojos por mis pruebas, corregidos) → `evidencia/H5-M1-ci-pasos.txt` |
| H5.S1.M3 | Push a `claude/mvp-ejec12-notificaciones` y aviso a la orquestadora | `git log origin/claude/mvp-ejec12-notificaciones -1` | PASS |
| H8.S1.M1 | R12-17: `ColaMuertaSinAutoCreateKafkaTest` ya no cae por el tope de 5 s del corredor en el `@BeforeAll` (arranque del broker con su propio tope de 180 s; aserciones intactas) | `./gradlew :plataforma:comun-mensajeria:test --tests "*ColaMuertaSinAutoCreateKafkaTest*" --rerun-tasks` | rojo 2/2 antes → verde en frío (`tests=1 failures=0`) → `evidencia/H8-S1-M1-r1217-beforeall.txt` |
| H8.S2.M1 | R12-16: `listar_topicos.py` ya no lista nombres de consumidor ni marcas de `evento_consumido` (`aportaya.notificaciones.{aporte_cobrado,aporte_aplicado,aporte_no_aplicado,pago_cobrado_visto}`); los eventos reales siguen (280→276) | `python3 -I scripts/test_listar_topicos.py` | control sin filtro: 4 FALLAS (exit 1) → con filtro OK → `evidencia/H8-S2-M1-r1216-topicos-espurios.txt` |
| H8.S3.M1 | R12-14: `notificaciones` fija `spring.kafka.consumer.auto-offset-reset: earliest`; un cobro publicado con el consumidor apagado (grupos sin offsets) se avisa al encender. La base de pruebas ya no fuerza `earliest` (tapaba el `latest` real) y cierra su contexto por clase | `./gradlew :servicios:notificaciones:integrationTest --tests "*CU80EncendidoSinOffsetsKafkaTest*"` | rojo con `latest` (esperando los avisos) → verde con el archivo → `evidencia/H8-S3-M1-r1214-offset.txt` |
| H8.S4.M1 | B-58: pacto `aportes-notificaciones-aporte-cobrado.json` v2 (`grupoNombre` texto, `periodoNumero` entero ≥ 1, juntos u omitidos, espejo del v2 de EJEC-8); el borde lee el rótulo, sigue leyendo v1 y rechaza el rótulo mal formado. **Contra el doble** (ejemplo del pacto), no contra el productor real | `./gradlew :servicios:notificaciones:test --tests "*ConsumidorDeAvisosDelCicloKafkaTest*"` | PASS 26/26 → `evidencia/H8-S4-M1-pacto-v2.txt` |
| H8.S4.M2 | B-58/D-1: el aviso «aporte registrado» lleva el grupo y el periodo del evento (nunca «(sin dato)»); un cobro v1 sin rótulo no se avisa y su aplicado no se reintenta; el consumidor queda ENCENDIDO por omisión (D-14). **Contra el doble** del pacto v2 | `./gradlew :servicios:notificaciones:test :servicios:notificaciones:integrationTest --tests "*CU80*"` | PASS (unit 60/60, CU80* 36/36 con 3 clases de Kafka real) → `evidencia/H8-S4-M2-avisos-con-rotulo.txt` |
| H8.S5.M1 | R12-15: el respaldo de `cadena_respaldo` se decide al ENTREGAR: CU-80 encola el primer externo y deja el resto `CREADA`; CU-83, en la transacción que marca el envío, suprime el respaldo si el externo salió o confirma el siguiente si fue a la cola muerta (`RespaldoDeCanales`) | `./gradlew :servicios:notificaciones:integrationTest --tests "*CU80Canales*"` (+ `*CU80*`, `*CU83*`) | PASS 5/5 (y 15 clases CU80/CU83 verdes) → `evidencia/H8-S5-M1-r1215-respaldo-al-entregar.txt` |
| H8.S6.M1 | Regresión de los módulos tocados: 1.ª corrida roja por `BarridoTest` (`CU80AvisosDelCicloTest` 308 líneas, TEST_BUG de estructura) → partida en `BaseDeAvisosDelCiclo` + `CU80AvisosConRotuloTest` sin quitar pruebas; 2.ª verde | `./gradlew {comun-mensajeria,notificaciones}:{spotlessCheck,check,test,webTest,integrationTest,contractTest,sagaTest,e2eTest,testBarrido,jacocoTestCoverageVerification} --rerun-tasks --continue` | PASS: 269 pruebas, 0 fallos → `evidencia/H8-S6-M1-regresion.txt` |
| H12.S1.M1 | `ClienteDelDueno`: credencial de servicio, tiempo máximo explícito, reintento solo GET con backoff+jitter, circuit breaker, degradación declarada | `./gradlew :servicios:notificaciones:test --tests '*ClienteDelDuenoTest'` | PASS 9/9 contra doble — `evidencia/H12-S1-M1-cliente-del-dueno.txt` |
| H12.S1.M2 | 4 adaptadores + 4 pactos PROPUESTOS (grupos, aportes, entregas, nucleo-financiero) | `--tests '*ParaAvisosPorHttpTest'` | PASS 9/9 contra doble — `evidencia/H12-S1-M2-adaptadores.txt` |
| H1.S4.M1/M2/M4 | `GRUPO_COMPLETO`, `SORTEO_REALIZADO`, `ENTREGA_ACREDITADA` consultando al dueño (D-16) | `./gradlew :servicios:notificaciones:integrationTest --tests '*CU80AvisosConsultadosTest'` | PASS 10/10 contra DOBLE (Postgres real, rol real) — `evidencia/H1-S4-avisos-consultados.txt`, re-verificado en `evidencia/H12-S3-M4-reverificacion.txt` |
| H1.S4.M3 | `APORTE_POR_VENCER`/`APORTE_VENCIDO` por trabajo diario con la escalera de CU-81 | `--tests '*CU81RecordatoriosDeAportesTest'` | PASS 4/4 contra DOBLE — ídem |
| H12.S2.M1 | Borde Kafka de los 3 eventos tal como se emiten hoy | `--tests '*ConsumidorDeHechosConsultadosKafkaTest'` | PASS 3/3 — `evidencia/H12-S2-M1-borde-kafka.txt` |
| H6.S2.M4 | DESCARTADO (no suma): `reglas.yml` no admite un detector de métrica | citas en `evidencia/H12-H6-S2-M4-descartado.txt` | DESCARTADO |
| H12.S3.M1/M3/M4/M5 | merge nice-mayer · ColaMuerta ×5 · `ci_pasos.sh` 15/15 · `merge-tree` exit 0 | ver H12 | PASS |

## A medias

### H12.S3.M2 — Regresión del relevo g: 322 pruebas, 1 roja (D-15) — **CERRADA en H13 (relevo h): 0 rojas; queda como historial**
- **Qué anda:** 321/322 con `--rerun-tasks` en los 10 corredores de `comun-mensajeria` + `notificaciones` (spotless, barrido, cobertura, `check`), incluidas las 35 nuevas de H12 y `ArranqueTest` con la configuración nueva.
- **Qué no anda:** la misma roja heredada `CU80AvisoDeAccesoTest#avisoConCorreoVerificado:68` (D-15).
- **Qué falta exactamente:** implementar la decisión de Pablo sobre D-15 («todo aviso deja fila en la bandeja de la app, salga por correo, push o ambos»), agendada para EJEC-12 tanda 2 (`CU80PuertasTest:69-71` + `DespachoDeAviso.materializar`, opción (b) de H10.S2.M1); con eso, re-correr la regresión.
- **Dónde quedó:** `claude/mvp-ejec12-notificaciones`, compila; evidencia `evidencia/H12-S3-M2-regresion.txt`.

### H1 / H1.S4 contra los productores REALES
- **Qué anda:** los cuatro avisos funcionan contra DOBLES de los dueños en los 3 niveles, con Postgres real y rol real.
- **Qué no anda:** nada sale en un despliegue: consumidor (`avisos-consultados`) y trabajo (`recordatorios-de-aportes`) APAGADOS por omisión porque los endpoints que consultan no existen.
- **Qué falta exactamente:** los 6 puntos de «Endpoints FALTANTES» de H12 (productores + rol + escalera + compose); luego encender y correr el recorrido del stack con los productores reales.
- **Dónde quedó:** mismo lugar; las microtareas H1.S4.M1–M4 están HECHO **contra doble** (regla 65: el doble sustituye la espera, no la verificación final).

### H11.S3.M1 — Regresión tras el 2.º merge: 287 pruebas, 1 roja (D-15) — **CERRADA en H13 (relevo h); historial**
- **Qué anda:** 286/287 con `--rerun-tasks` en los 10 corredores de `comun-mensajeria` + `notificaciones` (spotless,
  barrido de tamaño, cobertura y `check` corridos); las 4 pruebas nuevas de B-58 contra el productor real, en verde.
- **Qué no anda:** la misma roja de H10.S2.M1: `CU80AvisoDeAccesoTest#avisoConCorreoVerificado:68` (D-15).
- **Qué falta exactamente:** la decisión D-15 (opciones (a)/(b) en H10.S2.M1 abajo); con ella, re-correr esta regresión.
  Ninguna de las dos pruebas se tocó.
- **Dónde quedó:** rama `claude/mvp-ejec12-notificaciones`, compila; evidencia `evidencia/H11-S3-M1-regresion.txt`.

### H10.S2.M1 — Regresión tras el merge: 283 pruebas, 1 roja (D-15) — **CERRADA en H13 (relevo h): se aplicó la opción (b), decidida por Pablo; historial**
- **Qué anda:** 282/283 en verde con `--rerun-tasks` en los 10 corredores de `comun-mensajeria` + `notificaciones`
  (incluidos spotless, barrido y cobertura); los dos lados conviven (R9-07/09/10 + R12-15/18/20/21 + B-06 + B-42/B-58).
- **Qué no anda:** `CU80AvisoDeAccesoTest#avisoConCorreoVerificado` (B-06) en la línea 68: no hay fila de bandeja para
  un aviso solo por CORREO. Contradice `CU80PuertasTest#pushVerificadoConProveedor` (B-42). No es un bug: es una
  decisión de producto (D-15).
- **Qué falta exactamente:** que el dueño de CU-80 / Pablo decidan D-15. (a) Si la bandeja es solo `IN_APP` (skill):
  sembrar la plantilla `IN_APP` de `ACCESO_DE_OPERADOR_CAMBIADO` y que `AvisoDeAccesoDeOperador` despache también
  `IN_APP` (semillas fuera de este lote). (b) Si todo aviso directo deja bandeja: cambiar `CU80PuertasTest:69-71` y
  `DespachoDeAviso.materializar` (la versión probada está descrita en `evidencia/H10-S2-M1-regresion.txt`).
- **Dónde quedó:** `claude/mvp-ejec12-notificaciones`, compila, todo empujado sin force.

### H8 — B-58 contra el productor real (lo único de H8 que no se cerró)
- **Qué anda:** las 8 microtareas de H8 están HECHO con salida pegada (ver Completado). El aviso «aporte registrado»
  se arma con `grupoNombre`/`periodoNumero` y el consumidor está encendido por omisión; probado contra el ejemplo del
  pacto v2 (doble declarado, regla 65) en los tres niveles (correcto, límite, inválido) y con Kafka + Postgres reales.
- **Qué no anda / no se verificó:** el productor REAL de esos campos (aportes en
  `origin/claude/mvp-ejec8-apertura-periodo`, `AvisoDeAporteCobrado.java`) no está en esta rama ni en `dev`: nadie
  publicó todavía un cobro v2 que notificaciones haya consumido. Con el aportes actual (v1), el consumidor encendido
  registra cada cobro y **no avisa nada** (`SIN_AVISO_SIN_ROTULO`).
- **Qué falta exactamente:** cuando EJEC-8 llegue a `dev`: (1) mergear `dev` en esta rama; (2) una prueba del lado
  productor en aportes que lea `contratos/pactos/aportes-notificaciones-aporte-cobrado.json` (hoy su prueba lee solo
  el pacto con núcleo); (3) el recorrido del stack (`ciclo_central_stack.sh` + `ciclo_central_recorrido.py`) con un
  cobro real que deje el aviso con grupo y periodo en `envio_notificacion.contenido_enviado`.
- **Dónde quedó:** rama `claude/mvp-ejec12-notificaciones`, compila, regresión de `comun-mensajeria` + `notificaciones`
  en verde (269/0) y `ci_pasos.sh` sin fallos.

### H1 — Avisos del ciclo central (hito)
- **Qué anda:** `APORTE_ACREDITADO` de punta a punta (cobrado → preparado; aplicado por el mayor → un envío en `cola_envio`; no aplicado → cancelado), idempotente, con el rol real, en el stack local real (ver Completado H1.S1–H1.S3).
- **Qué no anda:** ningún otro hecho del ciclo produce aviso: grupo iniciado/sorteo, cuota generada/por vencer/vencida, entrega acreditada.
- **Qué falta exactamente:** (1) que se decida de dónde sale el usuario destinatario de esos eventos (D-5) y que grupos, aportes y entregas lo publiquen; (2) con eso, un traductor por evento en `AvisosDelCiclo` + su pacto + sus pruebas (mismo patrón que el aporte). (3) Para recordatorios: un llamador de CU-81 que reciba de aportes las obligaciones del periodo. (4) D-1: `grupoNombre`/`periodoNumero` en `aportes.aporte_cobrado`.
- **Dónde quedó:** rama `claude/mvp-ejec12-notificaciones`, compila y la regresión está en verde. Microtareas H1.S4.M1–M4 en `BLOQUEADO (DECISION_REQUIRED)`.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H10.S1.M4 · D-15 bandeja de un aviso de un solo canal externo (B-06 × B-42) | **HECHO en H13** (Pablo decidió «siempre en bandeja»; ya no está pendiente) | — |
| B-42 · `GRUPO_COMPLETO` (grupo iniciado) | HECHO contra DOBLE (relevo g, D-16); real PENDIENTE | Que el productor publique su endpoint de consulta (H12 · «Endpoints FALTANTES») y se encienda `aportaya.notificaciones.avisos-consultados` / `recordatorios-de-aportes`. |
| B-42 · `SORTEO_REALIZADO` | HECHO contra DOBLE (relevo g, D-16); real PENDIENTE | Que el productor publique su endpoint de consulta (H12 · «Endpoints FALTANTES») y se encienda `aportaya.notificaciones.avisos-consultados` / `recordatorios-de-aportes`. |
| B-42 · cuota generada / `APORTE_POR_VENCER` / `APORTE_VENCIDO` | HECHO contra DOBLE (relevo g, D-16); real PENDIENTE | Que el productor publique su endpoint de consulta (H12 · «Endpoints FALTANTES») y se encienda `aportaya.notificaciones.avisos-consultados` / `recordatorios-de-aportes`. |
| B-42 · `ENTREGA_ACREDITADA` | HECHO contra DOBLE (relevo g, D-16); real PENDIENTE | Que el productor publique su endpoint de consulta (H12 · «Endpoints FALTANTES») y se encienda `aportaya.notificaciones.avisos-consultados` / `recordatorios-de-aportes`. |
| D-1 | **Resuelta con B-58 (pacto v2):** el grupo y el periodo vienen en `aportes.aporte_cobrado`; sin ellos NO se avisa (antes: «(sin dato)»). `comprobante` = `pagoId`; `monto` = importe + moneda | Pablo / dueño de aportes |
| H6.S2.M4 · alerta sobre la cola muerta | DESCARTADO (relevo g, instrucción de la orquestadora) | `reglas.yml:3` solo admite detectores SQL; `evaluar_alarmas.py:78-84`; `prometheus.yml` sin `rule_files`. Una alerta sobre `aportaya_kafka_cola_muerta_total` necesita otro evaluador (decisión de operaciones). |
| R12-10 | TODO | Avisos `CREADA` cuyo `aporte_aplicado` nunca llega quedan para siempre con el importe en `contexto`. Falta un barrido que los pase a `CANCELADA` tras un plazo y limpie `contexto` (el plazo es decisión del dueño de CU-80). |
| R12-19 (REV-12 3.ª, Baja) | TODO (fuera del lote: es de aportes) | El pacto `contratos/pactos/aportes-notificaciones-aporte-cobrado.json` v2 no tiene prueba del lado PRODUCTOR (regla 98.1.4): `CU21EventoDeAporteTest` (rama EJEC-8) valida contra el pacto de núcleo. Hoy los ejemplos coinciden salvo `tipo`. Lo destraba: EJEC-8 (dueño de aportes) agrega la prueba productora contra ESTE pacto, o se hace al integrar EJEC-8 en dev. Este lote no toca `servicios/aportes`. |
| D-16 · endpoints de consulta | TODO (productores: grupos, aportes, entregas, nucleo-financiero; identidad para el rol) | Ver H12 · «Endpoints FALTANTES»: cada productor publica la operación del pacto propuesto con su prueba del lado productor. |
| `test_listar_topicos.py` | TODO (preexistente, no se tocó) | FALLA sobre `ConsumidorDeAvisosDeAccesoKafka` (B-06, `fcb7e6168`): «@KafkaListener sin tópico ni patrón legible». No es parte de `ci_pasos.sh`. Dueño de B-06. |
| D-13 | DECISION_REQUIRED | R12-14: corte por antigüedad del cobro al encender tras un apagado largo (plazo N). Dueño de CU-80. |
| D-1 / R12-09 | Hecho (D-14) | El consumidor de avisos quedó ENCENDIDO por omisión; sin rótulo no sale nada. Confirmar D-14 con el dueño de CU-80. |
| Plataforma | TODO (fuera de alcance) | `buildSrc/.../aportaya.servicio.gradle.kts` fija `commons-compress:1.26.0`, cuyo `TarArchiveOutputStream` necesita `commons-codec`; ningún servicio (salvo identidad) puede arrancar un `KafkaContainer` en sus pruebas. Subir la restricción a ≥ 1.26.1 o agregar `commons-codec`. Aquí se resolvió solo para notificaciones (test). |

## Evidencia

**Relevo h (D-15):** `evidencia/H13-S1-M1-bandeja-siempre.txt` · `evidencia/H13-S1-M2-pruebas-d15.txt` (con controles rojos)
· `evidencia/H13-S2-M1-regresion.txt` · `evidencia/H13-S2-M2-ci-pasos.txt` · `evidencia/H13-S2-M3-merge-tree.txt`.
Entorno: `dockerd` local, `postgres:16` desde `mirror.gcr.io`, base de jOOQ en 127.0.0.1:5433 con `sql/aplicar.sql` (exit 0).

**Relevo g (H12):** `evidencia/H12-H6-S2-M4-descartado.txt` · `H12-S1-M1-cliente-del-dueno.txt` · `H12-S1-M2-adaptadores.txt` · `H1-S4-avisos-consultados.txt` · `H12-S2-M1-borde-kafka.txt` · `H12-S3-M1-merge.txt` · `H12-S3-M2-regresion.txt` · `H12-S3-M3-colamuerta-cinco.txt` · `H12-S3-M4-ci-pasos.txt` · `H12-S3-M4-reverificacion.txt` · `H12-S3-M5-merge-tree.txt`.

H10 (relevo e): `evidencia/H10-S1-M1-merge-y-compilacion.txt` · `H10-S1-M2-merge-inverso.txt` · `H10-S1-M3-barrido.txt` ·
`H10-S2-M1-regresion.txt` (3 corridas, la 3.ª 283/1) · `H10-S2-M2-colamuerta-cinco.txt` · `H10-S2-M3-ci-pasos.txt` ·
`H10-S2-M4-esquema-x2.txt`.

```text
$ ./gradlew {:plataforma:comun-mensajeria,:servicios:notificaciones}:{spotlessCheck,check,test,webTest,integrationTest,...,jacocoTestCoverageVerification} --rerun-tasks --continue   (3.ª)
  notificaciones     integrationTest  clases= 24 pruebas= 116 fallos=1 errores=0 omitidas=0
  TOTAL pruebas=283 fallos=1 errores=0 omitidas=0
$ bash ci_pasos.sh
FALLOS: ninguno
```

Índice de `evidencia/`:
- `H9-S1-M2-r1218-diez-corridas.txt` — R12-18: 10 corridas seguidas de `ColaMuertaSinAutoCreateKafkaTest` con `--rerun-tasks`, 10/10 verdes, con el conteo de re-búsquedas por partición.
- `H9-S2-M1-r1220-frase.txt` — R12-20: compilación + grep de la frase vieja (vacío) y de la nueva.
- `H9-S3-r1221-respaldo.txt` — R12-21 a/b: control rojo (`EN_COLA`; traza del lote) y verde 7/7.
- `H9-S5-M1-regresion.txt` — regresión 271/0 tres veces.
- `H9-S5-M2-ci-pasos.txt` — `ci_pasos.sh`: 1.ª roja (nombres), 2.ª «FALLOS: ninguno».
- `H2-b28-traza-kafka.txt` — rojo (`null|null`), firma real de Boot por `javap`, verde.
- `H3-b13-cola-muerta.txt` — rojo con el manejador viejo (DLT vacía), `TEST_BUG` del arnés, verde.
- `H4-b41-patron-log.txt` — rojo, experimento de causa con variantes del patrón, verde.
- `H1-S1-S2-cu80-avisos-del-ciclo.txt` — rojo sin el fix de idioma, verde de los 21 de CU-80.
- `H1-S2-M2-kafka-real-proceso.txt` — proceso real con Kafka real; líneas del consumidor con la traza.
- `H1-S2-M3-pactos.txt` — pactos y casos inválidos.
- `H5-M2-regresion.txt` — regresión con conteos por módulo y corredor, y la clase de cada rojo de la 1.ª corrida.
- `H6-S1-r512-traza-no-uuid.txt` — R5-12: rojo (500) y verde.
- `H6-S2-cola-muerta-reprocesable.txt` — métrica, reproceso y el escenario de permiso real.
- `H1-S3-stack-local.txt` — stack real: avisos por pago, traza en tres servicios, `%n`, duplicado y caída en el broker real.
- `H1-S3-recorrido-ejec5-recorrido-20261202-023628.txt` — salida completa del recorrido de EJEC-5 (datos personales enmascarados por el propio guion).
- `H5-M1-ci-pasos.txt` — las dos corridas de `ci_pasos.sh` (la 2.ª: «FALLOS: ninguno»).
- `H8-S1-M1-r1217-beforeall.txt` — R12-17: rojo en la Mac; en la nube, control rojo sin el tope y verde en frío.
- `H8-S2-M1-r1216-topicos-espurios.txt` — R12-16: diff 280→276, control rojo (4 FALLAS) y verde.
- `H8-S3-M1-r1214-offset.txt` — R12-14: rojo con `latest`, verde con el `earliest` del archivo.
- `H8-S4-M1-pacto-v2.txt` / `H8-S4-M2-avisos-con-rotulo.txt` — B-58 contra el doble del pacto v2, tres niveles.
- `H8-S5-M1-r1215-respaldo-al-entregar.txt` — R12-15: CU80CanalesTest 5/5 y CU80*/CU83* verdes.
- `H8-S6-M1-regresion.txt` — regresión: 1.ª roja (BarridoTest, 308 líneas) y 2.ª verde 269/0.
- `H8-S6-M2-ci-pasos.txt` — `ci_pasos.sh`: 15 pasos exit=0, «FALLOS: ninguno».

Fragmento (proceso real, Kafka real; identificadores sintéticos de la prueba):

```text
[kafka-1] INFO  b.a.n.c.ConsumidorDeAvisosDelCicloKafka [app=notificaciones traza=4260f4b8-… cu= usr=] - aporte cobrado 14dfee5c-… (pago 8132ef33-…) -> PREPARADO
[kafka-3] INFO  … [app=notificaciones traza=4260f4b8-…] - aporte aplicado 230ac4c9-… (pago 8132ef33-…) -> CONFIRMADO
[kafka-3] INFO  … [app=notificaciones traza=4260f4b8-…] - aporte aplicado 230ac4c9-… (pago 8132ef33-…) -> YA_PROCESADO
[kafka-3] INFO  … [app=notificaciones traza=4260f4b8-…] - aporte aplicado 0498b595-… (pago 8132ef33-…) -> CONFIRMADO   (re-emitido: sin envío nuevo)
```

## Saltos (regla 98.8.1)

**Relevo g (D-16), apagados por omisión:** (1) grupos → Kafka `grupo_iniciado`/`sorteo_revelado` → notificaciones; (2) notificaciones → HTTP `GET` a grupos (`destinatarios-de-avisos`) fuera de la transacción; (3) entregas → Kafka `desembolso_acreditado` → notificaciones → HTTP a entregas (`aviso`) y a nucleo-financiero (`saldo-disponible`); (4) trabajo diario de notificaciones → HTTP a aportes (`abiertas-por-vencimiento`) y a grupos. Ninguna cadena sincrónica supera dos saltos desde el consumidor; ninguna llamada mueve dinero (solo lecturas). Si falla en el medio: nada queda a medias (la marca de consumido y los avisos se confirman juntos después de las consultas).

1. aportes `CU21CobrarAporte` → outbox → `aportaya.aportes.aporte_cobrado` (ya existía; lo consumen nucleo-financiero y,
   ahora, notificaciones).
2. notificaciones `ConsumidorDeAvisosDelCicloKafka.alCobrarAporte` → `AvisosDelCiclo` → CU-80 `preparar`: 3
   `notificacion` `CREADA` (IN_APP, PUSH, CORREO) + `evento_consumido`, una transacción.
3. nucleo-financiero `ConsumoDeAportes` → `aportaya.nucleo_financiero.aporte_aplicado` (o `aporte_no_aplicado`).
4. notificaciones `alAplicarAporte` → CU-80 `confirmar`: puertas por canal; IN_APP → bandeja + `envio_notificacion` +
   `cola_envio` + `notificaciones.notificacion_encolada` en el outbox; PUSH/CORREO sin canal verificado →
   `SUPRIMIDA` + `notificaciones.notificacion_suprimida`. (`aporte_no_aplicado` → `CANCELADA`).
5. notificaciones `DespachoDeLaCola` (CU-83, encendido por despliegue) toma de `cola_envio`.

## No cubierto

**Relevo i (R12-22):** D-16 sigue contra los DOBLES de los dueños y apagado por omisión (los endpoints no existen); sin
recorrido en el stack. La regresión 278/0 corrió sobre `bc02ee45b`; después solo cambiaron el `DisplayName` de las 5
pruebas nuevas y la bóveda de CU-80 (re-corrida dirigida 5/5 y `verificar_criterios` en verde, sin cambio de código de
producción). SORTEO_REALIZADO y ENTREGA_ACREDITADA usan el mismo `avisar` que GRUPO_COMPLETO; no tienen un caso
PUSH+CORREO propio. Concurrencia real de dos réplicas sobre el mismo hecho: no ejercitada.

**Relevo h (D-15):** sin recorrido en el stack ni en TEST (peldaño TESTED con PostgreSQL real y rol `svc_notificaciones`);
sin prueba visual: no hay cambio de UI ni de contrato (la app lee la misma `bandeja_entrada`), pero no se observó la
bandeja con entradas de correo/push en el front; los avisos enviados ANTES de D-15 por un solo canal externo no tienen
fila (no hay relleno retroactivo: sería un cambio de datos con decisión propia); la carrera entre dos confirmaciones del
mismo hecho en réplicas distintas está cubierta por diseño (`pendientesDe ... FOR UPDATE` y únicos por clave), sin prueba
concurrente dirigida.

**Relevo g (H12 / D-16):**
- Ningún productor REAL: los 4 endpoints de consulta no existen; todo lo de H12 está verificado contra dobles (HTTP del JDK para los adaptadores, puertos en memoria para los casos de uso). Peldaño: **TESTED contra doble**.
- Kafka real para `grupo_iniciado`/`sorteo_revelado`/`desembolso_acreditado` con el consumidor encendido (solo el borde con `ConsumerRecord` y el caso de uso con Postgres real).
- El arranque con `avisos-consultados`/`recordatorios-de-aportes`/`consultas` ENCENDIDOS (con la cuenta de servicio y el login TOTP real contra identidad): solo se probó el arranque apagado.
- Las consultas al dueño FUERA de la transacción: en las pruebas el caso de uso corre dentro de la transacción de la prueba (para fijar el rol `svc_notificaciones`); el código usa `TransactionTemplate` corto, pero no hay prueba que mida que la llamada ocurra sin transacción abierta.
- Caída del dueño con el contenedor apagado (98.8.4): se simuló con el doble (`caido=true`, 500, tiempo máximo, circuito), no apagando un servicio real.
- Traza con `correlationId` cruzando servicios: el cliente manda `X-Request-Id` = `correlation_id` del evento (probado contra el doble), sin traza real de punta a punta.
- Escalera real de recordatorios: no hay `programacion_recordatorio` sembrada; la de la prueba es sintética.
- Prueba de control rojo (revertir el fix y ver la prueba fallar): no se hizo para H12.

- **(H11) B-58 en Kafka con los dos procesos vivos:** el consumidor se verificó contra lo que aportes REAL escribe en su
  outbox (que el relevo publica tal cual); el salto real aportes → Kafka → notificaciones en un stack con ambos procesos
  no se re-ejercitó en esta sesión. Tampoco el armado del aviso con esos payloads (la prueba llega hasta el borde
  `leerCobro`; del borde al aviso lo cubren `CU80AvisosConRotuloTest`/`CU80AvisosDelCicloKafkaTest` con el doble).

- **(H10)** El merge no se verificó en el stack local (14 servicios): solo Testcontainers + Postgres real + `ci_pasos.sh`.
  La interacción R9-07/R9-09 (marca del lote, tiempo máximo) × R12-15 (respaldo al resolver) se ejercita por las pruebas
  de CU-83 y `CU80CanalesTest` por separado; no hay una prueba que combine reserva vencida + respaldo. REV-12 debe revisar
  el merge (es código de CU-83 que ninguna revisión vio junto).

- **H9 (nube, relevo c):** R12-18 sin control rojo propio (la versión anterior es intermitente: el rojo lo demostró
  REV-12, INFORME §3, 40 re-búsquedas de la partición CON DLT). R12-20 se corrigió en el TEXTO (javadoc, ERROR, métrica):
  el comportamiento del producto (un oyente con varios tópicos se detiene entero si falta una DLT) no cambió ni tiene
  prueba propia, porque depende del orden del lote y no es determinista; lo mitigan `crear-topicos.sh` y
  `VerificadorDeColasMuertas`. R12-21 probado con superusuario (como el resto de `CU80CanalesTest`), no con
  `SET LOCAL ROLE svc_notificaciones`; R12-21a también marca `FALLIDA` un envío directo de CU-80 cuya clave termine en
  su canal (comportamiento deseado, sin prueba dedicada). Nada de H9 se ejercitó en el stack ni en TEST.
- **H8 (nube):** B-58 solo contra el doble del pacto v2 (sin aportes real, sin stack). R12-15 sin control rojo con el
  código anterior (las pruebas nuevas no compilan contra el CU-83 viejo; lo reprodujo REV-12, s4 caso D), sus pruebas
  corren como superusuario salvo `CU83RolRealTest`, y no cubren cadenas de 3+ externos ni `PROGRAMADA`. R12-14: no hay
  prueba que publique exactamente entre `Started` y `partitions assigned` (mismo mecanismo: grupo sin offsets →
  `earliest`). R12-16: `crear-topicos.sh` no se corrió contra un broker (la lista solo pierde 4 tópicos que nadie
  publica). Regresión de H8 limitada a los módulos tocados; los otros 14 servicios no se re-corrieron.

- **H7 en el stack o en TEST:** las correcciones de REV-12 se probaron con broker y Postgres reales en pruebas, no en el stack de 15 servicios; el recorrido del stack es anterior a H7.
- **Alerta** sobre las métricas de la cola muerta (DECISION_REQUIRED, H6.S2.M4) y **conmutación** al siguiente canal de la cadena si el envío falla en CU-83 (D-12).
- **Documento de identidad sin rótulo** en un log: no se enmascara (no se distingue de un número cualquiera).
- La CI E2E (`ci.yml`, broker con `auto.create=false`) no se tocó: sus pruebas crean sus propios tópicos.

- **Prueba de caída del dependido (98.8.4)** con el contenedor de aportes/nucleo apagado: no se ejercitó. Lo que sí:
  el aplicado sin cobro previo falla, no marca consumido y se reintenta (prueba con Postgres real); el agotamiento de
  reintentos termina en DLT (prueba de plataforma con broker real). No se probó el ciclo completo «aplicado llega,
  aportes caído 70 s, DLT, reproceso manual».
- **Reproceso desde la DLT**: `ReprocesoDeColaMuerta` existe como bean de plataforma y está probado, pero no hay endpoint ni runbook que lo dispare: hoy se invoca por código (consola/tarea). Exponerlo (actuator protegido o comando) es una decisión de operaciones y seguridad. No hay alerta (H6.S2.M4).
- **PUSH y CORREO reales**: nadie inserta `canal_vinculado` en `src/main` y los proveedores PUSH/CORREO están
  inactivos en la semilla; los avisos por esos canales salen `SUPRIMIDA` con motivo. Solo se probó con dobles en
  `CU80PuertasTest` (canal y proveedor de prueba).
- **Concurrencia real** de dos réplicas confirmando el mismo pago en paralelo: cubierto por `FOR UPDATE` +
  `pasar(... WHERE estado = 'CREADA')`, pero sin prueba con dos hilos.
- **Ventana de envío** para avisos no obligatorios preparados y confirmados de noche: el camino `PROGRAMADA` en
  `confirmar` no tiene prueba propia (APORTE_ACREDITADO es obligatorio y nunca espera).
- **Recorrido de EJEC-5:** dos FAIL preexistentes ajenos a este trabajo siguen en rojo (P4b·verificación pública del sorteo: `AP-DOM-01` en `GET /grupos/sorteos/{id}/paquete`; P7·periodo 2 nunca se abre, B1). El guion terminó con exit 1 porque «Traza» dio PASS cuando esperaba el FAIL B5 que este trabajo corrige.
- **CU-83 en el stack:** el trabajador `DespachoDeLaCola` está apagado por omisión (`aportaya.envios.despacho.habilitado=false`), así que en el stack los envíos quedaron `PENDIENTE`; el despacho de la cola lo cubren las pruebas de CU-83 (EJEC-9), no este recorrido.
- **Los scripts del stack y el ajuste de NGINX** son de la rama ejec5 y se usaron como copias temporales, sin commitear: el resultado del recorrido vale para esa combinación.

## Desvíos del plan

- **Relevo i:** (1) TEST_BUG propio: el caso «PUSH a la cola muerta» corría el lote en particiones TRANSACCIONAL/NORMAL;
  GRUPO_COMPLETO es COMERCIAL (`ParticionDeEnvio`) — con la partición mal pasaba sin ejercitar nada; se corrigió para
  correr la real. (2) 1.ª corrida de `ci_pasos.sh` roja en 6d (`verificar_criterios`: 4 pruebas sin criterio en la bóveda):
  se agregaron los 5 criterios a `docs/CasosDeUso/CU-80` y se quitaron los prefijos «límite ·/inválido ·» de los nombres
  (aserciones intactas). (3) El repo principal mostraba `gradlew.bat` modificado por normalización de fin de línea
  (`text=auto`) e impedía `git switch`; se trabajó en un worktree aparte (`/home/user/ejec12`) y el `gradlew.bat` quedó
  guardado en un `stash` del worktree principal, sin commitear.

- **Relevo h:** (1) se agregaron 5 microtareas (H13) para D-15; (2) dos corridas de gradle se pisaron por un `--stop` y un
  relanzamiento míos y dieron fallos de contexto en webTest (ENVIRONMENT, causado por mí): se descartó esa corrida y se
  re-corrió una sola vez; (3) el primer mutante «LIKE» no se aplicó (spotless había partido la línea) y pareció
  sobrevivir: se repitió sobre la línea correcta y muere; (4) 3 nombres de `CU80BandejaSiempreTest` se alinearon con los
  criterios Gherkin nuevos de CU-80 (y la prueba del comodín pasó a «rechaza…») para que `verificar_criterios.py` cuadre.

**Relevo g:**
- `git pull --rebase` (pedido antes de cada push) LINEALIZÓ el primer merge de nice-mayer: copió sus 3 commits (`f65294e1b`, `2e900a9ea`, `0c136919e`) en vez de conservar el merge. Corregido sin force con un 2.º `git merge --no-ff` (diff vacío, devuelve la ascendencia). Las copias quedan en la historia. Para empujar merges se usa `git fetch` + `merge-base --is-ancestor`.
- La 1.ª tanda de ColaMuerta ×5 usó el corredor equivocado (`integrationTest`: «No tests found»); se repitió con `test`.
- `RecordatoriosDeAportesTest` se renombró `CU81RecordatoriosDeAportesTest` (con base, va en `integrationTest`, no en el corredor atómico de 5 s); varias pruebas se partieron (una conducta por prueba) para que cada nombre sea un criterio de la bóveda.
- Fuera del lote estricto, mínimo y declarado: criterios Gherkin en `docs/CasosDeUso/CU-80` y `CU-81` (exigidos por `verificar_criterios.py`), `docker-compose.coolify.yml` REGENERADO con `scripts/generar_compose.py --coolify` (no editado a mano), 4 pactos nuevos en `contratos/pactos/`.
- Los IDs H12.S2.M1–M4 del primer borrador del plan se fusionaron con H1.S4.M1–M4 (los mismos avisos) para no contar dos veces.

- **(H11) `git pull --rebase` reemplazado por `git fetch` + `git merge-base --is-ancestor`** antes de cada push: con
  el merge local sin empujar, `pull --rebase` intentó linealizar la historia de nice-mayer (se abortó en el acto, sin
  efectos). La verificación de ancestro da la misma garantía (push fast-forward, sin force) sin rebasar nada.
- **(H11) Partición del barrido duplicada:** nice-mayer partió el mismo CU-83 por su cuenta (`5109a2b59`). Se adoptó la
  suya (es el destino) y se borró la mía (`ResultadoDelEnvio`, `BaseDeVenenoRolReal`, `CU83ReplicasRolRealTest`), tras
  comprobar que los 6 `@Test` y sus cuerpos son los mismos. R12-15 re-aplicado sobre `MarcadoDelEnvio`.
- **(H11) Captura del productor real:** para no tocar código de aportes (fuera del lote), se capturó el payload del
  `INSERT` del outbox desde el log de un PostgreSQL de Testcontainers con una imagen local derivada de `postgres:16`
  (`log_statement=mod`), usada SOLO para esa corrida y retirada antes de la regresión.

- **(H10) `git pull --rebase` sobre un merge:** el `git pull --rebase origin <rama>` previo al primer push intentó
  linealizar el merge recién hecho (se detuvo en `fcb7e6168` de nice-mayer). Se abortó con `git rebase --abort` en el
  acto; la rama local no se había movido y el push subió el merge `f6ab71e5d` intacto (comprobado con `git ls-remote`).
  Los pushes siguientes: `git fetch` + comprobar que el remoto no avanzó (fast-forward), sin rebase.
- **(H10) Trabajo agregado al plan:** H10.S1.M3 (barrido de tamaño, que ya estaba rojo en nice-mayer) y H10.S1.M4 (D-15).
- **(H10) Entorno:** el clon principal tenía `gradlew.bat` marcado como modificado por normalización de fin de línea
  (`.gitattributes`: `eol=crlf`) y no dejaba cambiar de rama; se trabajó en un worktree aparte
  (`git worktree add`), sin descartar nada.

- **H9 (nube, relevo c):** el checkout principal volvió a tener `gradlew.bat` sucio solo por fin de línea; se guardó en
  un `git stash` («eol gradlew.bat (solo CRLF)», no se descartó) y se trabajó en un worktree `../ejec12` de la rama.
  Docker Hub respondió 429 a `postgres:16`: se tomó la MISMA imagen oficial de `mirror.gcr.io/library/postgres:16` y se
  re-etiquetó localmente (no cambia ningún archivo del repo). La 1.ª réplica de CI salió roja por los nombres de las
  pruebas nuevas (convención de `verificar_criterios.py`); se renombraron y se re-corrió la regresión (regla 30.4).
- **H8 en la nube (2026-12-02):** el checkout principal tenía `gradlew.bat` sucio por fin de línea y no dejaba cambiar de
  rama sin forzar: se trabajó en un worktree (`.wt-ejec12`) de la rama, sin tocar ese archivo. Docker no corría: se
  arrancó `dockerd`; se levantó una PostgreSQL efímera en `127.0.0.1:5433` (`sql/aplicar.sql`) para jOOQ, como la CI.
- R12-16 no se resolvió como sugería REV-12 («limitar a `EventoDominio("…")`»): 78 tipos reales se emiten por constante,
  enum o en tiempo de ejecución y se habrían perdido; se restan los nombres de consumidor/marca de `evento_consumido`.
- `CU80AvisosDelCicloTest` se partió (`BaseDeAvisosDelCiclo` + `CU80AvisosConRotuloTest`) por `BarridoTest` (300 líneas).
- Se cambiaron dos aserciones existentes porque cambió el requisito, no para que pasen: `respetaLaCadenaDeRespaldo`
  (R12-15: CORREO queda `CREADA` en espera, ya no `SUPRIMIDA` al encolar) y el texto del aviso / `ParticionYVariablesTest`
  (D-1/B-58: grupo y periodo reales en vez de «(sin dato)»). `apagadoPorOmision` pasó a `encendidoPorOmision` (D-14).

- **H7 (REV-12, FAIL) se agregó en una tercera vuelta** por pedido de la orquestadora. Para cumplirlo se tocaron, con su autorización explícita, `scripts/listar_topicos.py`, `despliegue/host/crear-topicos.sh` (y su prueba nueva `scripts/test_listar_topicos.py`), `plataforma/comun-dominio` (la regla única de traza) y `docs/operacion/reproceso-cola-muerta.md`. `ColaMuertaKafkaTest` se partió (`ReprocesoDeColaMuertaKafkaTest`, `ColaMuertaSinAutoCreateKafkaTest`, `ColaMuertaKafkaTestLector`) por la regla de las 300 líneas.
- En H7 el daemon de Docker se cayó una vez a mitad de una corrida (`ENVIRONMENT`: «Could not find a valid Docker environment»); se relanzó y se repitió la corrida.

- **H6 se agregó durante el trabajo** por dos mensajes de la orquestadora (REV-5 R5-12/R5-16 y REV-8 sobre B-13). R5-16 es el mismo defecto que B-41 (ya corregido). Las pruebas Kafka de punta a punta se partieron en `BaseDeAvisosPorKafka` + dos clases por la regla de las 300 líneas.

- `AvisosDelCicloTest`/`AvisosDelCicloKafkaTest` se llamaron `CU80AvisosDelCicloTest`/`CU80AvisosDelCicloKafkaTest`:
  el build solo da contenedor y 120 s a las clases `CU*Test` (corredor `integrationTest`); con el nombre original
  caían en el corredor de 5 s.
- CU-80 se partió en `CU80DespacharNotificacion` (organismo) + `DespachoDeAviso` (puertas y materialización) por la
  regla de las 300 líneas (`BarridoTest`), y se sumó `EncoladoDeEnvio`.
- `spotlessApply` reformateó (solo orden de imports y cortes de línea, sin cambio de código) archivos de CU-83 que
  llegaron con el merge de EJEC-9 (`CU83DespacharLote`, `EnvioRepositorio`, `DespachoDeLaCola` y tres pruebas de CU-83):
  sin eso `spotlessCheck` del módulo falla en la CI.
- `servicios/notificaciones/build.gradle.kts` + `gradle.lockfile`: `testRuntimeOnly("commons-codec:commons-codec")`
  (1.18.0 del BOM, solo `testRuntimeClasspath`) para poder arrancar `KafkaContainer` (ver Pendiente «Plataforma»).
- Se agregaron pruebas no previstas para recuperar el piso de cobertura de ramas (0,80 → ≥ 0,82, sin tocar el piso):
  `CU80PuertasTest` (6) y `ParticionYVariablesTest` (7).
- `verificar_criterios.py` exige que cada prueba de un `CU80*Test` coincida con un criterio de la bóveda o use un prefijo admitido: los nombres de las pruebas nuevas usan esos prefijos (`evento duplicado`, `fuera de orden`, `compensa`, `rechaza …`, y `rls` solo donde la prueba corre con `SET LOCAL ROLE svc_notificaciones`). No se agregaron criterios a `docs/CasosDeUso/` (fuera de alcance).
- Los IDs de H2–H5 pasaron de dos niveles (`H2.M1`) a tres (`H2.S1.M1`) para cumplir la regla 20 y que `plan_status.py` los cuente.
- Para correr la regresión y el build se levantó una PostgreSQL efímera en `127.0.0.1:5433` (la que jOOQ introspecciona, como en la CI), y se bajó para el stack, que usa ese puerto.

## Riesgos residuales y deuda

- **Relevo i (R12-24):** «una fila de bandeja por hecho» y «un externo por hecho» se sostienen con un `SELECT` previo
  (`hayBandejaDelHecho`, `externoEnCurso`) dentro de la transacción del hecho + el `FOR UPDATE` de `pendientesDe` sobre
  las `CREADA` + la clave de deduplicación única; NO hay restricción en la base. Si D-20 («una por hecho») se confirma,
  conviene un índice o candado que la sostenga. `pendientesDe`/`externoEnCurso` usan `LIKE prefijo%` sin escapar (`_` de
  `GRUPO_COMPLETO`/`APORTE_POR_VENCER` actúa de comodín): colisión solo con otra clave de igual forma; no reproducida.

- **Relevo h:** el dedupe por hecho depende de la convención de clave `<hecho><CANAL>`. Un despachador multicanal nuevo
  con otra forma de clave dejaría una fila por canal (no se pierde nada, se duplica la entrada). Mitigación: javadoc de
  `DespachoDeAviso.hechoDe` + `CU80BandejaSiempreTest` (el mutante «sin dedupe» la tira).

**Relevo g:**
- Al encender `avisos-consultados`, el grupo de consumo nuevo lee desde el principio (R12-14): avisaría grupos iniciados, sorteos y desembolsos viejos. El corte por antigüedad es D-13 (dueño de CU-80).
- El trabajo de recordatorios consulta a grupos una vez por grupo y vuelta; con grupos caído reintenta en cada obligación del mismo grupo hasta que el circuito abre (acotado por el circuit breaker).
- Parámetros de resiliencia (`tiempo-maximo` PT2S, 3 intentos, espera 0,2 s, circuito 10/50 %/30 s) y el `cron` 08:15 son SINTÉTICOS.
- El saldo del aviso de entrega se muestra tal como lo da el mayor (sin redondear ni formatear: `0` y no `0.00` si así viene).
- Fechas en `dd/MM/aaaa` (convención boliviana) elegidas por este relevo para las plantillas con `date`: confirmar con el dueño de las plantillas.

- **(H10) Avisos de acceso de B-06 en producción:** con B-42 CU-80 no escribe un aviso sin proveedor activo del canal; la
  semilla deja `CORREO_SMTP` inactivo, así que hasta que operaciones lo encienda los avisos de acceso de operador quedan
  `SUPRIMIDA` con rastro `notificacion_suprimida` en el outbox (antes, con nice-mayer, se escribían y CU-83 los mandaba a
  la cola muerta por `SIN_PROVEEDOR_PARA_CANAL`). En ninguno de los dos casos llegaban; ahora no queda envío en la cola
  muerta. Dueño: operaciones / EJEC-2.

- **R12-20 (comportamiento, no solo texto):** en producción, si falta la DLT de UN tópico, el oyente que lo escucha se
  detiene en TODOS sus tópicos (`ConsumidorDeCambiosDeAccesoKafka`, `ConsumidorDeIndicadoresKafka` escuchan por patrón).
  Mitigado por `crear-topicos.sh` (DLT por tópico, también por patrón), el ERROR y la métrica de `VerificadorDeColasMuertas`
  al arrancar y el contador `fallo_publicacion`. Cambiar el comportamiento (p. ej. un contenedor por tópico) es decisión de
  plataforma, fuera de este lote.
- **R5-12 cambia la traza visible al cliente**: quien mandaba un `X-Request-Id` no UUID ahora recibe uno distinto en la respuesta (era el objetivo); un integrador que dependiera de su id libre deja de verlo.
- **DLT por tópico, no por consumidor:** dos servicios que consumen el mismo tópico comparten su DLT; reprocesar la reenvía a todos (seguro por idempotencia, pero hace trabajo de más). Una DLT por grupo de consumo sería más fina.
- **Sin DLT, cada intento de publicarla bloquea hasta `max.block.ms` del productor (60 s por omisión)** antes de contar el fallo: la traba se ve, pero tarda en verse.
- **Cambio de comportamiento en los 14 servicios (B-13):** un consumidor que antes descartaba tras ~10 s ahora reintenta
  hasta ~61 s y publica en `<tópico>.DLT`. Los tópicos DLT se crean solos si el broker lo permite
  (`auto.create.topics.enable`); si en TEST/producción está apagado, publicar en la DLT falla y el contenedor vuelve a
  intentar el registro (no lo pierde, pero bloquea la partición). Verificar la configuración del broker de TEST.
- Las cabeceras `kafka_dlt-exception-message/stacktrace` llevan el mensaje de la excepción: los consumidores de la casa
  no ponen datos de personas en sus mensajes (regla 90.2), pero un consumidor futuro podría.
- **B-28 cambia la traza de todos los consumidores**: ahora el MDC tiene `trazaId` del evento, y `Outbox.emitir`
  guarda ese `trace_id` en los eventos que emiten los consumidores (antes, el `correlation_id`). Es lo buscado; afecta
  a cualquier tablero que agrupara por el valor viejo.
- Un aviso preparado cuyo `aporte_aplicado` nunca llega queda en `CREADA` para siempre (no sale; no molesta), sin
  barrido que lo cierre.
- D-4: el costo del envío se registra en `BOB` porque `proveedor_mensajeria` no modela moneda.

## Decisiones y ambigüedades

**Relevo h:**
- **D-15 implementada** tal como la decidió Pablo («Sí, siempre en bandeja»). `CU80PuertasTest#pushVerificadoConProveedor`
  exigía lo contrario (0 filas para un aviso solo PUSH, regla de B-42): se ajustó al requisito decidido, dejándolo escrito
  en la prueba, y quedó MÁS estricta (exige la fila de esa notificación y ese usuario).
- **D-20 (supuesto de este relevo, confirmar con Pablo / dueño de CU-80):** «una fila por hecho y destinatario». Si el
  mismo hecho sale por IN_APP y por PUSH, o por un externo y luego por su respaldo, la bandeja muestra UNA entrada (la del
  primer canal que salió), no una por canal. Se leyó «la bandeja es el historial completo» como historial de AVISOS, no
  de envíos. El hecho se identifica por la convención de clave `<hecho><CANAL>` que ya usan los tres despachadores
  multicanal (`DespachoDeAviso.hechoDe`).
- **Ambigüedad registrada (fuente a corregir, fuera del lote):** la skill `notificaciones-consentimiento` (tabla de
  canales) dice «bandeja = IN_APP»; contradice D-15. Gana la decisión de negocio; la skill hay que corregirla (dueño de
  las skills / Pablo) para que un relevo futuro no «arregle» D-15 volviendo atrás.

**Relevo g:**
- **D-16** — tomada por la ORQUESTADORA (técnica, no de negocio) y **CONFIRMADA por Pablo** el 2026-12-03 (REPORTE del ciclo central en nice-mayer `85c3d8e1f`): no se cambian eventos ajenos; notificaciones consulta la API del dueño. Implementada contra dobles; los productores deben publicar los endpoints.
- **D-15** — Pablo decidió el 2026-12-03: «todo aviso deja fila en la bandeja de la app, salga por correo, push o ambos», a implementar en EJEC-12 tanda 2. Por instrucción de este relevo NO se tocó.
- **D-17 (supuesto de este relevo, confirmar con el dueño de CU-80):** si falta un dato que la plantilla aprobada exige (fecha de sorteo, saldo, grupo inexistente), el evento se marca consumido y NO sale aviso (mismo criterio que B-58, sin «(sin dato)»); si el dueño contradice al evento (cupos, titular sin turno, neto ≠ monto), cola muerta sin reintento.
- **D-18 (supuesto, confirmar con el dueño de CU-81):** tipo de recordatorio por escalón de CU-81: PREVIO/VENCIMIENTO → `APORTE_POR_VENCER`; GRACIA/POST_GRACIA → `APORTE_VENCIDO`; un aviso por obligación, escalón y canal. Sin escalera sembrada no sale nada.
- **D-19 (supuesto):** 401/403/429 del dueño se tratan como «no disponible» (reintentable → cola muerta reprocesable), no como «no existe»: una credencial mal configurada no debe silenciar avisos.

| # | Decisión tomada (supuesto) | Confirmar con |
|---|---|---|
| D-1 | (R12-09: el consumidor quedó APAGADO por omisión hasta resolver esto.) Variables que el evento no trae (`grupo`, `periodo`) → «(sin dato)», en un solo lugar (`VariablesDelAviso`); `comprobante` = `pagoId`; `monto` = importe + moneda | Pablo / dueño de aportes |
| D-2 | Partición de `cola_envio` por categoría: SEGURIDAD/REGULATORIA → OBLIGATORIO; TRANSACCIONAL/COBRANZA → TRANSACCIONAL; resto → COMERCIAL | dueño de CU-83 |
| D-3 | `IN_APP` se encola con el proveedor `BANDEJA_INTERNA` y no exige `canal_vinculado` (la bandeja es la cuenta); la baja se mira sobre todos los canales del usuario, como el trigger | dueño de CU-80 |
| D-4 | `envio_notificacion.moneda = 'BOB'` para el costo del proveedor (el modelo no tiene la moneda del costo) | dueño del modelo 05 |
| D-5 | No se avisan eventos cuyo productor no publica al usuario destinatario; no se lee ninguna base ajena ni se consulta otro servicio | Pablo / dueños de grupos, entregas, aportes |
| D-6 | El aviso «acreditado» se dispara con `nucleo_financiero.aporte_aplicado` (el mayor ya movió el dinero) y no con `aportes.aporte_cobrado` (regla 91.3) | dueño de CU-80 |
| D-7 | `aportaya.envios.max-intentos: 5` (intentos de CU-83 por envío) — política operativa, no regulatoria | dueño de CU-83 |
| D-11 | R12-04: solo `APORTE_PERIODICO` (y el cobro sin `tipo`) se avisa con «aporte registrado»; los demás tipos no se avisan (no hay plantilla aprobada para ellos) | dueño de CU-80 |
| D-12 | R12-08/R12-15: un solo canal externo a la vez (el primero viable de `cadena_respaldo`); si ese envío va a la cola muerta de CU-83 se confirma el siguiente (con sus puertas de ese momento); si sale, el resto se suprime. Un envío que queda reintentándose mantiene el respaldo en espera hasta resolverse | dueño de CU-80/CU-83 |
| D-9 | R5-12: lo que no es UUID canónico se reemplaza (no se intenta «arreglar»); un UUID en mayúsculas se propaga en minúsculas | dueño de plataforma |
| D-10 | El reproceso de la DLT no se dispara solo: lo invoca operaciones cuando la causa está corregida (reprocesar sin corregir solo la devuelve a la DLT) | operaciones |
| D-8 | Backoff de Kafka: 6 reintentos, 1 s inicial, ×2, techo 30 s (≈ 61 s) — configurable por `aportaya.kafka.reintentos.*` | operaciones |
| D-13 | R12-14: al encender (o tras vencer offsets) se releen TODOS los cobros retenidos por Kafka; no hay corte por antigüedad (no se inventa el plazo N). Un apagado largo puede producir avisos «aporte registrado» tardíos | dueño de CU-80 |
| D-14 | B-58: consumidor de avisos ENCENDIDO por omisión (`habilitado: true`, `matchIfMissing=true`), por la orden de la orquestadora («Encendé los avisos contra ese contrato»). Seguro con aportes v1: sin rótulo no sale nada. El comentario previo del yml decía que encenderlo era decisión del dueño de CU-80 | dueño de CU-80 / Pablo |
| D-15 | Fusión B-06 × B-42: la bandeja. Se mantiene «bandeja = aviso `IN_APP`» (B-42, skill `notificaciones-consentimiento`); por eso el aviso de acceso de B-06, que solo tiene plantilla CORREO, no deja fila de bandeja y su prueba queda roja. No se debilitó ninguna de las dos pruebas | dueño de CU-80 / EJEC-2 / Pablo |
| D-16 | Fusión, `application.yml`: `tanda: 30` (R9-09, la vuelta 4 × 30 × 2 s cabe en el candado PT5M; con 50 `DespachoDeLaCola` no arranca) en vez del 50 de esta rama; `max-intentos: 5` (B-42) y `avisos-del-ciclo.habilitado: true` (B-58/D-14) se conservan | dueño de CU-83 |
| D-15 | R12-21a: un envío externo en la cola muerta deja su notificación `FALLIDA` SIEMPRE (haya o no respaldo); antes solo si había respaldo pendiente. Supuesto: `FALLIDA` es el estado terminal correcto de una notificación cuyo único envío murió (lo que ya hacía el caso con respaldo). | Dueño de CU-80/CU-83 |
| D-16 | R12-21b: el respaldo resuelto desde CU-83 actúa con el MISMO actor del lote pero con la traza (`correlation_id`) de la notificación; si la fila no la tiene, la del lote. | Dueño de CU-83 / observabilidad |

## Gate de seguridad y datos (regla 90.6)

**Relevo h (D-15):** amenaza: que la fila de bandeja exponga un aviso a quien no es su destinatario, o que un reintento
la duplique. Controles: la fila se escribe con `entrada.destinatarioId()` (el mismo destinatario del envío) bajo RLS de
titular (`bandeja_entrada` en `visibles_por_titular`, `restricciones.sql:1710`); `uq_bandeja_entrada_notificacion_id` +
dedupe por hecho (`NotificacionRepositorio.hayBandejaDelHecho`, `startsWith` con escape); el texto es el cuerpo ya
aprobado y enviado a esa misma persona; sin líneas de log nuevas (sin PII). Pruebas: `CU80PuertasTest` (rol real),
`CU80BandejaSiempreTest` 5/5, `CU80AvisoDeAccesoTest` 4/4 con `svc_notificaciones`. Riesgo residual: ninguno nuevo de
datos; el de la convención de clave está en «Riesgos».

**Relevo g (D-16):** amenaza: que un consumidor sin persona detrás lea datos ajenos o que un dueño caído/malicioso haga avisar algo falso. Controles: credencial de SERVICIO (`SERVICIO_NOTIFICACIONES`) sin la cual no sale ninguna consulta (`ClienteDelDueno.java`, prueba `sinCredencial`); respuesta mínima en los pactos (sin teléfono, correo ni documento); validación estricta de lo que contesta el dueño (`LecturaDelPacto`, `*ParaAvisosPorHttp`: importes ≥ 0 con 2 decimales y moneda operada, ids que coinciden con lo pedido, neto = monto del evento); logs solo con identificadores, destino, ruta sin valores y estado HTTP (nunca cuerpo ni token; prueba `cincoCientosPersistente`); sin secretos con valor por omisión (la cuenta de servicio no está en el yml y su ausencia con las consultas encendidas impide arrancar). Pruebas: `ClienteDelDuenoTest` 9/9, `GruposYAportes…` 6/6, `EntregasYSaldo…` 3/3, `CU80AvisosConsultadosTest` 10/10. Riesgo residual: los productores todavía no existen (su autorización por función y objeto la prueban ellos); el rol `SERVICIO_NOTIFICACIONES` no está sembrado.

- **Amenaza:** un aviso «acreditado» de un pago que el mayor rechazó (promesa sin cobro); duplicados por reentrega;
  datos personales en logs/payload; avisos a un canal no verificado.
- **Controles:** confirmación con `aporte_aplicado` (`AvisosDelCiclo.java`); `evento_consumido` + `uq_notificacion_clave_deduplicacion` + `uq_envio_idempotencia`; logs con identificadores solamente (`ConsumidorDeAvisosDelCicloKafka.java`); puerta de canal verificado salvo IN_APP (`DespachoDeAviso.java`); rol real `svc_notificaciones` en las pruebas.
- **Pruebas:** `CU80AvisosDelCicloTest#unAporteNoAplicadoNoAvisaAcreditado`, `#elMismoEventoDosVecesDejaUnSoloAviso`, `CU80AvisosDelCicloKafkaTest`, `CU80PuertasTest#sinProveedorNoSale`.
- **Riesgo residual:** el cuerpo del aviso lleva el importe (lo pide la plantilla aprobada); el destinatario del envío
  PUSH/CORREO es el identificador del canal (diseño del modelo).
