# Entrega — Lote G (Kafka y Schema Registry, H5.S1) — EJEC-G / EJEC-G2 / EJEC-G3 / EJEC-G4 / EJEC-G5

> **AVANCE: 2 / 2 — 100 %.** Ronda 5 (EJEC-G5): cierra los puntos 1 a 5 de «Qué destraba el PASS (ronda 5)» de
> REV-G4 (`sesiones/veredictos/G.md`, «Ronda 4»). `--verificar`: n1…n7 de REV-G4 y 13 mutantes propios nuevos → exit 1
> (44 mutantes en total, 0 vivos), 4 controles de solo formato → exit 0. Hallazgo propio: la tabla de
> `inventario/kafka.md` había perdido su línea `|---|` en la ronda 4 (GFM no la mostraba como tabla): repuesta.
> `.gitleaksignore`: huella de `504d5e960` agregada (decisión del orquestador). Pendiente de revisión 5.

- Fecha: 2026-12-03 · Rama: `claude/kong-g-schema-registry` desde `origin/claude/nice-mayer-29szbv` @ `cdf551fbb`; las
  bases nuevas se trajeron siempre con `git merge` (última: `nice-mayer` @ `012946ead`, ronda 3). M1 y M2 se re-ejecutaron en la
  ronda 2 sobre un broker y un registry **nuevos y vacíos** (regla 30.4), después del último cambio de código.
- Ronda 3: M1 vuelve a **VERIFIED** (cambió el rastreo y el inventario: se re-ejecutó `--verificar`, mutantes y
  `extraer --verificar` sobre el código final). M2 conserva la evidencia de registry de la ronda 2: los 224 esquemas
  quedaron **byte a byte** iguales (`extraer` → `git status --porcelain contratos/` = 0).
- Ronda 4: M1 vuelve a **VERIFIED** sobre el código final (cambiaron el inventario, `--verificar` y `_metodo_de_enum`:
  se re-ejecutaron `--verificar`, los 24 mutantes, los 4 casos del enum y `extraer --verificar`). M2: los 224 esquemas
  siguen byte a byte iguales (`git status --porcelain contratos/` = 0) y `tipos` idéntico (289 pares).
- Ronda 5: M1 vuelve a **VERIFIED** sobre el código final (cambiaron `--verificar`, el `.sh` de mutantes y una línea
  del inventario: se re-ejecutaron `--verificar`, los 44 mutantes + 4 controles y la generación, `TABLA_IDENTICA`).
  M2 no cambió (punto 6 de REV-G4): ni `scripts/registrar_esquemas.py` ni `contratos/` se tocaron.
- Peldaño alcanzado: **VERIFIED** en las dos microtareas (broker y registro reales del compose, persistencia real en
  `_schemas`, idempotencia ejercitada, kill-test de la verificación automática). No `REGRESSION_VERIFIED`: falta el
  veredicto del revisor sobre la ronda 2.

## Microtareas

| ID | Microtarea | Estado | Comando de verificación | Evidencia | Peldaño |
|---|---|---|---|---|---|
| H5.S1.M1 | Inventario de topics, productores y consumidores con dueño | HECHO | **Ronda 5**: `--verificar inventario/kafka.md` → `340 filas · citas leidas=487 · faltantes=0 · fallos=0`, exit 0; contra el inventario de `b4544d4f2` (sin `\|---\|`) → `0 filas · fallos=680`, exit 1; `bash evidencia/H5.S1.M1-mutantes-verificar.sh` → `casos=48 (44 mutantes + 4 controles) vivos=0 invalidos=0`, exit 0; generación → `TABLA_IDENTICA` · **Ronda 4**: `python3 evidencia/H5.S1.M1-inventariar.py <lista>` → `listeners=26 · topicos consumidos=53 · consumidos sin DLT=1 · descartes=0 · filas=340`; `--verificar inventario/kafka.md` → `26 listeners · 340 filas · citas leidas=487 · fallos=0`, exit 0; contra el inventario de la ronda 3 → `fallos=79`, exit 1; `bash evidencia/H5.S1.M1-mutantes-verificar.sh` → `casos=26 (24 mutantes + 2 controles) vivos=0 invalidos=0`, exit 0 · Rondas previas: `bash despliegue/host/crear-topicos.sh aportaya-kafka` → `334 de 334` · `kafka-topics --list` (336, idéntica) · `python3 evidencia/H5.S1.M1-inventariar.py <lista>` (`emitidos sin topico=6 · sin productor=2 · fantasmas=3 · descartes del rastreo=0 · filas=340`) · **`python3 evidencia/H5.S1.M1-inventariar.py --verificar inventario/kafka.md`** → `faltantes=0 · fallos=0`, exit 0 (kill-tests: sin la fila de `plan.vencido` → exit 1; `aportes.reversas` con productor → exit 1; **ronda 3**: 4 mutantes con citas de emisión falsas → exit 1, 0 vivos) | `evidencia/H5.S1.M1.txt` (sección «Ronda 2»), `H5.S1.M1-verificar.txt`, `H5.S1.M1-ronda3-verificar.txt`, `H5.S1.M1-mutantes-verificar.sh`, `H5.S1.M1-enum-receptor.{py,txt}`, `H5.S1.M1-kafka-topics-list.txt`, `inventario/kafka.md` (340 filas), `H5.S1.M1-ronda4-verificar.txt`, **`H5.S1.M1-ronda5-verificar.txt`** | VERIFIED |
| H5.S1.M2 | Schema Registry en infra + esquemas existentes con BACKWARD + 3 niveles | HECHO | `extraer --verificar` → `leidos=237 · resueltos=237 · descartes=0` y `224 en el codigo, 224 en disco, 0 con deriva`, exit 0 · `registrar` ×2 → `224/224` y `IDS_IDENTICOS` · `GET /subjects` 224 = disco · `GET /config/<s>` `BACKWARD=224 otros=0` · `H5.S1.M2-niveles.sh` sobre `entregas.cuenta_destino_registrada`: mismo id 49 y versiones `[1]` · opcional nuevo → `[1,2]` · obligatorio quitado → `HTTP 409 PROPERTY_REMOVED_FROM_CLOSED_CONTENT_MODEL` · tipo cambiado → `HTTP 409 TYPE_CHANGED` · real intacto `[1]` | `evidencia/H5.S1.M2.txt`, `H5.S1.M2-subjects.json`, `H5.S1.M2-niveles.sh` (autocontenido), `H5.S1.M2-sin-payload-estable.txt`, `H5.S1.M2-ronda3-extraer.txt` | VERIFIED |

## Ronda 2 — «Qué destraba el PASS» de REV-G, punto por punto

| # REV-G | Qué pedía | Qué quedó | Evidencia |
|---|---|---|---|
| 1 | M1: las 6 filas de `cumplimiento`, dueño correcto, marca «sin tópico», G-4 + pedido | El inventario ya **no** busca literales con prefijo de servicio: toma los productores del rastreo de `scripts/registrar_esquemas.py` (`sitios()`), que resuelve **los 237 `new EventoDominio(`** (incluidos los de tipo en varias líneas, ternarios, `switch`, parámetro de un método emisor y enum) a **274 tipos**, 0 descartes. Dueño = servicio donde está el sitio. Las 6 filas (`plan.vencido`, `riesgo.evento_registrado`, `seguridad.incidente_detectado`, `seguridad.incidente_reportado`, `seguridad.plazo_reporte_vencido`, `seguridad.titulares_notificados`) salen con su `archivo:línea`, dueño `cumplimiento` y `SIN TOPICO EN EL BROKER (G-4)`. G-4 en `inventario/kafka.md`; PG-5 en `pedidos/G.md`. **Verificación automática** `--verificar` (0 faltantes) con kill-tests. | `H5.S1.M1.txt`, `H5.S1.M1-verificar.txt` |
| 2 | M1: `aportes.reversas` fantasma, G-2 y PG-2 | Fila `FANTASMA` con el motivo leído del código («nombre de metrica en `ConsumidorDeTransaccionesReversadasKafka.java:42`»); G-2 con 3 fantasmas; PG-2 extendido. `--verificar` falla si una fila vuelve a atribuirle productor (kill-test 2). | `inventario/kafka.md`, `H5.S1.M1-verificar.txt` |
| 3 | M2: ningún `continue` mudo; comentarios fuera; re-correr todo | `_blanquear_comentarios` (respeta textos, bloques `"""` y caracteres) antes de leer; `_argumentos` maneja literales de carácter. Todo sitio que no se puede leer, no tiene 5 argumentos, no resuelve su tipo o da un tipo inválido sale como `DESCARTE <archivo:línea>: <motivo>`; `extraer` y `tipos` salen 1 y `--verificar` falla si hay alguno. Invariante impresa: `leidos = resueltos + descartes`. `entregas.cuenta_destino_registrada` (`{entidad, numeroEnmascarado, usuarioId}`) e `identidad.factor_enrolado` (`{usuarioId}`) salen **con esquema**, igual que otros 12 que el comentario rompía. Los 21 sitios «(tipo calculado)» se resuelven a 67 tipos (65 que solo se emiten ahí): **32** de ellos salen con esquema y el resto queda como hallazgo con su cita. Registry real re-ejecutado: ×2, deriva 0, 3 niveles. | `H5.S1.M2.txt` |
| 4 | Corregir «48 tipos» | Ya no hay sitios sin tipo: **274 tipos emitidos = 224 con esquema + 50 sin payload estable** (carga no literal en algún sitio, o claves distintas según el sitio). Corregido en entrega, ADR-064 y PG-4. | `H5.S1.M2-sin-payload-estable.txt` |
| 5 | ADR-064: licencia como decisión de Pablo; `ADR-060` → `ADR-064` en `infra.yml` | Hecho (ADR: «Decisión de Pablo del 2026-12-03 13:20 UTC», sección «Licencia — decisión tomada», Karapace como reemplazo sin asumir sus textos de error; `infra.yml` y `base.yml` → ADR-064). `verificar_boveda.py` → `TODO OK`. | ADR-064 |

**Hallazgo nuevo de la ronda 2 (M2)**: dos esquemas que la primera corrida registró eran **incorrectos**.
`nucleo_financiero.retiro_rechazado` se emite con `{cuentaBilleteraId, motivo}` en `ResolucionDeRetiro.java:162` y con
`{cuentaBilleteraId, aprobadaPor, solicitadaPor}` en el ternario de `ResolucionDeRetiro.java:281`;
`inversiones.orden_rechazada` con `{motivo}` en `CU122ConfirmarPosicion.java:261` y con `{id}` vía el parámetro de
`AplicadorDeInstrucciones.evento(...)` (`:93` → `:219`). Con `additionalProperties: false`, el esquema de un solo sitio
rechazaría los eventos reales del otro. Ahora son `SIN_PAYLOAD_ESTABLE` y no se registran (180 viejos − 2 incorrectos + 14
recuperados del comentario + 32 de tipo calculado = 224). En un registro compartido habría que borrar esos dos subjects: en este lote el registro es local y efímero.

## Qué se entregó

- `despliegue/compose/base.yml`: servicio `schema-registry` (`confluentinc/cp-schema-registry:7.7.1`, perfil
  `esquemas`/`todo`, se levanta con `--profile base --profile esquemas`, sin puerto publicado, `_schemas` con RF 1,
  BACKWARD global, healthcheck).
- `despliegue/infra.yml`: bloque `mensajeria.schema_registry` (qa/prod: 2 réplicas, RF 3, BACKWARD, subject strategy).
  `generar_k8s.py` no lo lee todavía (declarado en el bloque).
- `contratos/esquemas-eventos/` (**directorio nuevo**, 224 JSON Schema): junto a `contratos/pactos/`, porque es la
  carpeta donde el repo ya guarda los contratos de mensajes entre servicios; los pactos son el lado consumidor y estos
  esquemas el lado productor.
- `scripts/registrar_esquemas.py`: `extraer` (código → esquemas), `extraer --verificar` (deriva o descarte → sale
  1), `tipos` (cada tipo emitido con su sitio: fuente del inventario M1) y `registrar` (BACKWARD por subject + registro idempotente). Solo biblioteca estándar.
- `docs/Arquitectura/ADR-064 Registro de esquemas de eventos.md` (060 reservado por el lote B; 061–063 son del lote D).
- `inventario/kafka.md`, `sesiones/pedidos/G.md`, `evidencia/H5.S1.*`.

## Ronda 3 — «Qué destraba el PASS (ronda 3)» de REV-G2, punto por punto

| # REV-G2 | Qué pedía | Qué quedó | Evidencia |
|---|---|---|---|
| 1 | `_metodo_de_enum`: el enum del **tipo del receptor**, no la unión; si no se determina, DESCARTE | `scripts/registrar_esquemas.py`: `x.metodo()` lee el **tipo declarado** de `x` (`_tipo_declarado`: parámetro o local del método que contiene el sitio; si no, campo del archivo; `var` → no se adivina) y toma solo el `enum <Tipo>` cuyo cuerpo declara `String metodo()`: calificado `Externa.Accion` → el anidado en `Externa.java`; sin calificar → el del propio archivo, o `Accion.java`, o el importado. 0 o más de 1 candidato → `DESCARTE` con motivo. Las constantes se leen **solo dentro del cuerpo de ese enum**. Real: `BitacoraDeAccesos.java:57` → 9 tipos de `HechoDeAcceso.Accion` (`HechoDeAcceso.java:59-67`); `BitacoraDeCuenta.java:94` → 9 de `BitacoraDeCuenta.Accion` (`:45-53`). `tipos`: 307 → 289 pares (las 18 citas cruzadas desaparecen), el resto **idéntico** (`diff` vacío). Tres niveles con fuentes Java **sintéticas**: correcto (local calificado; parámetro con enum del propio archivo), límite (campo con `import Externa.Accion`), inválido (`Accion` ambiguo entre 2 enums y `var` → 2 DESCARTE, nunca la unión): `casos=3 fallos=0`. | `H5.S1.M1-enum-receptor.py`, `.txt` |
| 2 | Regenerar `inventario/kafka.md`: las 18 filas `identidad.rol_*` / `usuario_interno_*` con un sitio, el correcto | Tabla regenerada con `H5.S1.M1-inventariar.py` sobre la misma lista del broker (`H5.S1.M1-kafka-topics-list.txt`): `filas=340 · descartes=0`; `git diff` del inventario = **exactamente esas 18 filas** (0 filas más). Ej.: `aportaya.identidad.rol_asignado` → solo `BitacoraDeAccesos.java:57 (enum; literal en …HechoDeAcceso.java:59)`. | `inventario/kafka.md` |
| 3 | `--verificar`: fallar si **alguna** cita de emisión no emite el tipo; kill-test con la cita `BitacoraDeCuenta.java:94` en `rol_asignado` | `_citas_ajenas`: cada segmento de la columna de emisión que cita `servicios/…:N` tiene que ser un sitio real de ese tipo, y su «literal en» el origen de ese tipo en ese sitio. Contra el inventario **viejo**: `fallos=18`, exit 1 (las 18 filas). Contra el regenerado: `fallos=0`, exit 0. Mutantes (copia temporal): m1 el kill-test pedido → exit 1; m2 cita real reemplazada → exit 1; m3 «literal en» de otro tipo → exit 1; m4 cita de otro tipo en `transparencia` → exit 1. `mutantes vivos=0`. | `H5.S1.M1-ronda3-verificar.txt`, `H5.S1.M1-mutantes-verificar.sh` |
| 4 | Re-correr `extraer --verificar` (224, deriva 0) | `leidos=237 · resueltos=237 · descartes=0 · tipos sin payload estable=50` · `224 esquemas en el codigo, 224 en disco, 0 con deriva` · exit 0; `extraer` no reescribe nada (`git status --porcelain contratos/` → 0). Los mismos 50 `SIN_PAYLOAD_ESTABLE`; en su evidencia cambian solo las 18 citas de `identidad` (ahora un sitio). | `H5.S1.M2-ronda3-extraer.txt`, `H5.S1.M2-sin-payload-estable.txt` |
| 5 (orquestador) | Traer `nice-mayer` (head `012946ead`) con `git merge` | Ver «Desvíos»: `012946ead` es ancestro de la rama (`git merge-base --is-ancestor` → OK), árbol sin cambios respecto del merge. | `git log --graph` |

## Ronda 4 — «Qué destraba el PASS (ronda 4)» de REV-G3, punto por punto

| # REV-G3 | Qué pedía | Qué quedó | Evidencia |
|---|---|---|---|
| 1 | Consumidores por listener: cada fila cita solo el `@KafkaListener` que escucha ese tópico (12 citas falsas en 6 filas) | `H5.S1.M1-inventariar.py` ya no usa `listar_topicos.oyentes()` (agrupaba por archivo): lee cada `@KafkaListener(` de `servicios/*/src/main` y `plataforma/*/src/main` fuera de comentarios, con su propia línea, y resuelve `topics` (uno o `{…}`) / `topicPattern` como expresión Java (`_Resolutor`: literales, constantes del archivo, `X.CONST` por import o paquete, concatenación con `+`; `${…}` o lo que no se resuelve → DESCARTE, exit 1). 26 listeners, 0 descartes. Las 6 filas: `aporte_cobrado` → `ConsumidorDeAvisosDelCicloKafka.java:57`, `aporte_aplicado` → `:65`, `aporte_no_aplicado` → `:74`, `grupo_iniciado` → `ConsumidorDeHechosConsultadosKafka.java:45`, `sorteo_revelado` → `:53`, `desembolso_acreditado` → `:60` (más sus otros consumidores). `git diff` del inventario: esas 6 filas, la del punto 2, `identidad.revocacion` (ahora cita `LectorDeRevocaciones.java:139`, el `KafkaConsumer` de `comun-web`) y las 32 «literal en» del punto 4. | `inventario/kafka.md`, `H5.S1.M1-ronda4-verificar.txt` |
| 2 | `aviso_de_acceso_solicitado` con su consumidor `notificaciones`; G-5; cifras 53 / 52 | Fila: `notificaciones ConsumidorDeAvisosDeAccesoKafka.java:42` (`topics = TEMA`, `TEMA = "aportaya." + AvisoDeAccesoDeOperador.TIPO_DEL_EVENTO`, resuelta por `_Resolutor`). **G-5** en `inventario/kafka.md`: tópico consumido sin `.DLT` en el broker con auto-create apagado; la causa es que `scripts/listar_topicos.py` devuelve `topicos: []` para ese listener (comprobado), así que `crear-topicos.sh` no crea la `.DLT`. **PG-6** en `pedidos/G.md`. Resumen: 53 tópicos consumidos, 52 `.DLT`. | `inventario/kafka.md` (G-5), `pedidos/G.md` (PG-6) |
| 3 | `--verificar` como contrato: toda cita con cualquier separador; filas repetidas; indicador y revocación; consumidores; dueño. Kill-tests r1, r2, r3, r5, r7, r8 | `--verificar` lee **cada fila** y **toda** cita `servicios/…:N` / `plataforma/…:N` (regex sobre la celda, con o sin backticks, `<br>`, `; `, `a,b,c` expandido) y compara contra el modelo calculado del código + la lista del broker: fila repetida / faltante / sobrante; dueño exacto; emisión (cada cita es sitio de ESE tipo, ningún sitio real falta, la vía coincide, cada «literal en» es la línea del literal para ese sitio); `indicador_calculado`, `revocacion`, `.DLT` y FANTASMA contra su sitio **localizado** en el código (no fijado a mano); consumo (cada cita es un listener de ESE tópico, ninguno falta, servicio rotulado = el del listener; conteo de la `.DLT`); tópico consumido sin `.DLT` declarado en G-5; descartes. **24 mutantes → exit 1** (r1..r8 de REV-G3 reconstruidos desde su descripción, m1..m4 de la ronda 3, p1..p12 propios) y **2 controles** que solo cambian el separador → exit 0 (el contrato no depende del formato). Contra el inventario de la ronda 3: `fallos=79` (las 12 citas falsas, el consumidor omitido, `LectorDeRevocaciones`, G-5 y las 32 «literal en» imprecisas). | `H5.S1.M1-mutantes-verificar.sh`, `H5.S1.M1-ronda4-verificar.txt` |
| 4 (no bloqueaba) | O-1: el `import` explícito desempata antes que el archivo homónimo. O-2: «literal en» en la línea del literal | O-1: `scripts/registrar_esquemas.py` `_metodo_de_enum`: orden propio archivo → import de tipo simple → homónimo del paquete (JLS 6.4.1). Caso nuevo `import_tapa_toplevel` en `H5.S1.M1-enum-receptor.py`: **FAIL antes del fix**, PASS después (`casos=4 fallos=0`). Sin efecto en el código real: `tipos` idéntico (289 pares), `extraer --verificar` 237/237, 224 esquemas, 0 deriva. O-2: el inventario busca el literal desde la línea del rastreo hasta 8 abajo; **73/73** «literal en» contienen `"<tipo>"` en su línea (antes 41), 0 «llamada en». | `H5.S1.M1-enum-receptor.{py,txt}`, `H5.S1.M2-ronda4-extraer.txt`, `H5.S1.M1-ronda4-verificar.txt` |
| orquestador | Traer `origin/dev` (tanda 2, `fc627d869`) con `git merge` | Merge hecho (sin cambios de árbol: el contenido ya estaba). Un `git pull --rebase` linealizó el primer merge antes del push; se rehízo como merge nuevo (`7ae5c8d1b`), sin reescribir historia publicada. `git merge-base --is-ancestor fc627d869 origin/claude/kong-g-schema-registry` → OK. | `git log --graph` |

## Ronda 5 — «Qué destraba el PASS (ronda 5)» de REV-G4, punto por punto

| # REV-G4 | Qué pedía | Qué quedó | Evidencia |
|---|---|---|---|
| 1 | `_filas` reconoce toda línea que GFM muestra como fila; fila de un tópico ya visto → `fila REPETIDA` (n3, n4, n5) | `_filas` ya no busca `\| \`aportaya.`: arma las tablas como GFM (encabezado + separadora con igual número de celdas; filas hasta línea en blanco, título, `>` o cerca de código; cercas de código excluidas), parte celdas como GFM (pipe inicial/final opcional, sangría libre, `\\\|` no separa) y normaliza la 1ª celda (backticks, HTML, `**`, escapes, entidades). En la tabla «Topico» toda fila tiene que ser un `aportaya.*` con 4 celdas; un tópico como 1ª celda de otra tabla, una línea con pipe y `aportaya.` que no es fila de ninguna tabla, o una fila HTML `<tr>/<td>` con tópico → FALLO. n3 / n4 / n5 → `fila REPETIDA … (lineas 214 y 215)`, exit 1. | `H5.S1.M1-inventariar.py` (`_filas`, `_celdas_gfm`, `_topico_de`), `H5.S1.M1-ronda5-verificar.txt` |
| 2 | `CITA`: toda ocurrencia `servicios/`·`plataforma/` … `:N` es cita; no resuelve o no es `.java` → fallo; lista con o sin espacios (n1, n2, n6) | `INICIO_CITA`: cada `servicios/` o `plataforma/` de la celda tiene que ser el comienzo (o estar dentro) de una cita `…/Archivo.java:N` con segmentos `[A-Za-z0-9_-]`; si no (otra extensión, `…`, espacio, `..`), FALLO «no es una cita legible». La cita tiene que resolver a un archivo del repo y a una línea dentro de él. Lista `N, M` / `N ,M` (con o sin espacios) se expande y cada línea se verifica. Además: una referencia `archivo.ext:N` sin prefijo (`…/X.java:57`, `application.yml:12`) o un número colgado tras una cita (`:57 y :65`) → FALLO. n1 → `:65 es un @KafkaListener de [nucleo_financiero…]`; n2 → `application.yml:12 no es una cita legible`; n6 → `…/BitacoraDeCuenta.java:94 no es una cita legible`; exit 1. | `H5.S1.M1-inventariar.py` (`_formato_de_citas`), mismo `.txt` |
| 3 | Vía de **cada** aparición (n7) | `_ocurrencias` devuelve la posición de cada cita; la vía se lee en el texto que sigue a **esa** aparición. Un sitio no puede aparecer más veces que sus orígenes reales (los sitios con parámetro y 2 literales, p. ej. `CU13RetenerSaldo.java:244`, aparecen 2 veces legítimamente). n7 → `declara via «literal» y el rastreo dice «enum»` + `mas veces que sus 1 origen(es) reales`; s9 (2ª aparición de `CU13RetenerSaldo.java:244` con vía cambiada, sin exceso de apariciones) aísla el chequeo por aparición → exit 1. | mismo `.txt` |
| 4 | n1…n7 al `.sh` + un control que no mienta → exit 0 | n1…n7 con el texto de la tabla de REV-G4 (n7 con la ruta completa). **13 propios nuevos** (s1…s13): fila sin pipes inicial ni final; tópico en `<code>`; tópico con escape `\\_`; ruta con espacio; extensión `.kt`; cita falsa dentro de `<code>`; lista `:57 ,65`; lista `:57 y :65`; vía distinta en la 2ª aparición; ruta con `..`; consumidor a archivo inexistente; fila de tópico en la tabla de hallazgos; consumidor falso en `<span>` tras `<br/>`. Controles (formato sin mentira): c1 `; `, c2 sin backticks, **c3** fila real con sangría, pipe pegado y tópico sin backticks, **c4** celda dueño con relleno de espacios. `casos=48 (44 mutantes + 4 controles) vivos=0 invalidos=0`. | `H5.S1.M1-mutantes-verificar.sh`, `H5.S1.M1-ronda5-verificar.txt` |
| 5 | CI `Dependencias, secretos e imagen` verde sin reescribir historia | Verificado antes: la línea 786 de `.gitleaksignore` en `504d5e960` es un **comentario** que cita la fixture `token: abcdef123456` de `PatronDeLogTest` (valor de relleno secuencial, sintético), byte a byte igual a la de `534da43a3` (mismo `md5sum`). Agregada la huella `504d5e960be4ecf4bb25928a7c9a31f69b853416:.gitleaksignore:generic-api-key:786` con su comentario. Sin rebase ni force-push. Resultado de la CI: ver el comentario «EJECUTOR: listo para revisión 5». | `.gitleaksignore` (3 líneas al final) |
| 6 | Inventario y M2 sin cambios | M2 intacto. Inventario: **una** línea agregada (la separadora `\|---\|---\|---\|---\|`, perdida en `d87d0a835`, ver «Desvíos») y la descripción de la verificación (cifras de mutantes); las 340 filas no cambian (`TABLA_IDENTICA` contra el generador, que siempre imprimió la separadora). | `git diff b4544d4f2 -- inventario/kafka.md` |

## Desvíos del lote

- **Ronda 5, inventario**: el punto 6 de REV-G4 decía no tocarlo, pero el `_filas` nuevo (que lee como GFM) mostró
  que desde `d87d0a835` (ronda 4) la tabla **no tenía línea separadora**: GFM la mostraba como un párrafo, no como
  tabla, y el `diff` de filas de las rondas previas no lo podía ver. Se repuso esa única línea (es la que imprime el
  generador); no se regeneró nada más. `--verificar` contra el inventario anterior: `0 filas`, exit 1.
- **Ronda 5, `.gitleaksignore`**: fuera de la lista literal del lote; lo autorizó el orquestador (punto 5).
- **Ronda 5, merge de `origin/dev` @ `9f1a128e3` (lote D)**: tras el push, el PR quedó `mergeable_state: dirty` y la CI
  del `pull_request` no arrancaba (0 check-runs en 12 min). Conflicto en `_Arquitectura.md` (filas 061–063 de D + 064
  de G, se conservan las cuatro) y `planes/00 Plan maestro.md` (cifra → «61 ADR», la que da `verificar_boveda.py`:
  `TODO OK`). `git merge`, sin rebase. dev no trajo cambios en `servicios/` ni `plataforma/`: después del merge
  `--verificar` → `fallos=0` y `extraer --verificar` → `224/224, 0 con deriva`, exit 0.
- **Ronda 5, entorno**: el clon principal tenía `gradlew.bat` marcado modificado sin cambio de contenido (CRLF vs
  `.gitattributes`) y bloqueaba el checkout; se trabajó en un `git worktree` aparte, sin descartar nada.

- **Ronda 3, otra vez el `git pull --rebase`**: el `git pull --rebase` que pide la consigna antes del primer push
  linealizó el merge de `nice-mayer` en 4 commits copiados (`d90da828b` y anteriores, publicados por fast-forward, sin
  force). Para que `012946ead` quede como ancestro, como pide «con `git merge`», se hizo un segundo `git merge` de
  `origin/claude/nice-mayer-29szbv` encima (`b94528bf2`, árbol idéntico: `git diff` vacío). Desde ahí,
  `git pull --rebase=merges`. Los 4 commits copiados quedan en el historial (no se reescribe lo publicado).

- **Dos ejecutores en paralelo sobre la misma rama (ronda 2)**: mientras EJEC-G2 trabajaba, otra sesión empujó sus
  propias correcciones de REV-G (`b6aa73e18`, `b65b9b324`: 194 esquemas, 21 sitios de tipo calculado sin resolver,
  inventario por literales). Se integraron con `git merge` (sin rebase ni force-push): las piezas equivalentes
  coincidieron byte a byte (los 14 esquemas recuperados por comentarios), se conservaron su ADR, `base.yml`/`infra.yml`
  y pedidos, y prevalecieron el extractor con rastreo de tipos y el inventario desde ese rastreo (superconjunto: resuelve
  los 21 sitios y detecta los 2 esquemas incorrectos). La evidencia de 194 quedó superada; sigue en el historial.
  Regla 70.4.9: dos agentes sobre los mismos archivos es un defecto del reparto, a corregir en el orquestador.
- El `git pull --rebase` previo al primer push de la ronda 2 linealizó el merge local de `nice-mayer` en 6 commits
  copiados (fast-forward sobre lo publicado, sin force; árbol idéntico al del merge: `git diff` vacío). Desde ahí se
  usó `git pull --rebase=merges`, que conserva los merges.

- **Dos archivos fuera de la lista literal del lote**: `docs/Arquitectura/_Arquitectura.md` (una fila para ADR-064) y
  `planes/00 Plan maestro.md` (cifra «57 ADR» → «58 ADR»). Motivo: la CI del PR #577 falló en
  `scripts/verificar_boveda.py` («toda decisión está en el índice ['ADR-064']», «6 secciones», «estado válido» y
  «dice 57 ADR, son 58»): un ADR nuevo no pasa la bóveda sin esas dos líneas. Es el mismo patrón que usó el lote D
  para ADR-061..063 (REV-G lo dio por PASS en «Alcance»). Los dos archivos los toca también el lote D: conflicto
  trivial de cifra al integrar (el número correcto es el que dé `verificar_boveda.py` sobre el resultado).

## Puntos de 98.8

El lote no cambia ninguna llamada ni ningún mensaje entre servicios (no toca `servicios/**` ni `comun-mensajeria`):
agrega infraestructura y contratos del lado productor. **Saltos, duplicado en consumidor, caída del dependido y
traza: no aplican** a este cambio. Lo que sí aplica y se ejercitó: prueba de contrato del lado productor contra el
registro real (3 niveles) y el duplicado del registro (segunda corrida, mismo id). Si el registro está caído, **nada
del camino de usuario se afecta**: ningún servicio lo consulta para publicar ni consumir (ADR-064); solo falla
`registrar`.

## Decisiones y ambigüedades

1. **Licencia — decidida por Pablo (2026-12-03 13:20 UTC)**: Confluent Schema Registry 7.7.1 (Confluent Community
   License 1.0, no OSI; uso interno permitido). Karapace 6.2.4 (Apache-2.0) documentado como reemplazo en el ADR-064;
   no se pudo ejecutar en esta sesión (blobs de `ghcr.io` bloqueados por la red).
2. **JSON Schema** y no Avro: el cuerpo ya es JSON; cambiar el formato tocaría `comun-mensajeria` y los 15 servicios.
3. **Modelo cerrado** (`additionalProperties: false`): fiel a `Map.of`; con BACKWARD permite agregar campos
   opcionales y prohíbe quitar campos (409 `PROPERTY_REMOVED_FROM_CLOSED_CONTENT_MODEL`).
4. **Tipos de campo**: solo los que el código dice sin ambigüedad (339 de 628 campos; el resto `{}`): no se adivinan
   tipos por el nombre de la variable. Afinar un `{}` a un tipo concreto sobre un subject ya registrado es un cambio
   NO compatible (el registro lo rechazó con 409, ver `H5.S1.M2.txt` «Guardia en acción»).
5. **G-4** abre una decisión para el dueño de `cumplimiento`: crear tópicos para `plan.*`/`riesgo.*`/`seguridad.*` o
   renombrar esos tipos a `cumplimiento.*` (cambio de contrato). Registrado en PG-5; no se resolvió acá.

## No cubierto

- Ronda 5: gitleaks no se corrió localmente (no hay binario en la sesión); la huella se valida en la CI del PR.
- Ronda 5: `_filas` corta la tabla en línea en blanco, título, `>` o cerca; otros bloques que en GFM interrumpen una
  tabla (p. ej. una lista) se tratan como fila → fallo (estricto: puede dar falso FALLO, nunca falso PASS). Las tablas
  dentro de un `>` o de una lista no se leen como tablas; una línea con pipe y tópico ahí → FALLO.
- Ronda 5: las citas de la tabla de hallazgos G-1…G-5 (fuera de la tabla de tópicos) siguen sin verificarse
  automáticamente (igual que en la ronda 4; no se exigió).

- Ronda 4: broker y registry **no** se re-levantaron: la lista del broker es la misma (`H5.S1.M1-kafka-topics-list.txt`)
  y los 224 esquemas no cambiaron (deriva 0). `--verificar` y los mutantes corren contra el código y esa lista.
- Ronda 4: los mutantes r1..r8 se reconstruyeron desde la descripción del veredicto (el `revg3_mutantes.sh` del revisor
  vivía en su scratch y no está en el repo); pueden diferir en el texto exacto de la mentira, no en su clase.
- Ronda 4: `_Resolutor` resuelve `X.CONST` con `X` de primer nivel; una constante de una clase anidada
  (`A.B.CONST`) o un `${propiedad}` sale DESCARTE (exit 1), no se adivina. Hoy no hay ninguno.
- Ronda 3: el registry real **no** se re-ejecutó: el cambio de la ronda 3 no altera ningún esquema (224 archivos
  idénticos, deriva 0), así que la evidencia de registro ×2 / BACKWARD / 3 niveles de la ronda 2 sigue aplicando a los
  mismos bytes. El broker tampoco (la lista de tópicos es la misma de la ronda 2).
- Ronda 3: `_tipo_declarado` no resuelve receptores `var` (sale DESCARTE, no la unión) y un tipo calificado con
  paquete (`bo.x.Accion`) lo lee como `Accion` sin calificar (desempata por archivo propio, `Accion.java` o import; si
  sigue ambiguo, DESCARTE). Hoy no hay ninguno de esos casos en los sitios por enum (los dos reales resuelven).

- Karapace (reemplazo documentado) no se ejecutó: si se cambia, se repiten los tres niveles contra ella.
- `docs.confluent.io` no fue alcanzable: la API y la configuración se verificaron contra la fuente del tag v7.7.1 en
  GitHub y los scripts dentro de la imagen.
- **50 tipos sin payload estable** + **2 consumidos
  sin productor** (G-1) + `aportaya.identidad.revocacion` (fuera del outbox) + las 52 `.DLT`: sin esquema registrado.
- Los 6 tipos de G-4 **tienen esquema** pero **no tienen tópico**: no se ejercitó su publicación.
- Los productores **no** validan contra el registro al publicar (no usan el serializador de Confluent): el registro
  protege solo si `extraer --verificar` y `registrar` corren en la CI (pedido PG-3). Hoy la protección es manual.
- Pactos del consumidor (`contratos/pactos/`) no se cruzaron automáticamente con los esquemas (a mano solo
  `periodo_recaudado`: los 4 campos del pacto coinciden con los del esquema extraído).
- qa/prod: el bloque de `infra.yml` no genera manifiestos k8s; registro con 3 brokers y 2 réplicas no ejercitado.
- CI del PR: OSV-Scanner rojo por `yarn.lock` (no lo toca este PR; comentado en #577) y un E2E del backoffice
  (`apps/`, no tocado). Estado por job en el comentario «EJECUTOR: listo para revisión».

## Hallazgos y pedidos

`inventario/kafka.md` (G-1 a G-5) y `sesiones/pedidos/G.md` (PG-1 a PG-6). G-5 / PG-6 (ronda 4): `aportaya.identidad.aviso_de_acceso_solicitado` se consume y no tiene `.DLT` en el broker.
