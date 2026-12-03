# Entrega — Lote G (Kafka y Schema Registry, H5.S1) — EJEC-G

> **AVANCE: 2 / 2 — 100 %.** Ronda 2: corrige los FAIL de REV-G (`sesiones/veredictos/G.md`); pendiente de re-revisión.
> El PR mergea DESPUÉS del merge de la tanda 2 del MVP.

- Fecha: 2026-12-03 · Rama: `claude/kong-g-schema-registry` desde `origin/claude/nice-mayer-29szbv` @ `cdf551fbb`; las
  bases nuevas se trajeron siempre con `git merge` (sin rebase). M1 y M2 se re-verificaron en la ronda 2 sobre un
  broker y un registry **nuevos** (regla 30.4).
- Peldaño alcanzado: **VERIFIED** en las dos microtareas (broker y registro reales del compose, persistencia real en
  `_schemas`, idempotencia ejercitada). No `REGRESSION_VERIFIED`: falta el veredicto del revisor sobre la ronda 2.

## Microtareas

| ID | Microtarea | Estado | Comando de verificación | Evidencia | Peldaño |
|---|---|---|---|---|---|
| H5.S1.M1 | Inventario de topics, productores y consumidores con dueño | HECHO | `docker exec aportaya-kafka kafka-topics --bootstrap-server kafka:9092 --list` (tras `despliegue/host/crear-topicos.sh`) + `python3 evidencia/H5.S1.M1-inventariar.py evidencia/H5.S1.M1-kafka-topics-list.txt` + control de completitud (todo tipo emitido tiene fila: `sin_fila=[]`) | `evidencia/H5.S1.M1.txt`, `evidencia/H5.S1.M1-kafka-topics-list.txt`, `inventario/kafka.md` (340 filas: 334 del broker + 6 emitidos sin tópico; dueño por emisión; 3 fantasmas marcados) | VERIFIED |
| H5.S1.M2 | Schema Registry en infra + esquemas existentes con BACKWARD + 3 niveles | HECHO | `extraer --verificar` (0 deriva, 0 descartes mudos; 237 sitios = 197 con esquema + 40 en hallazgo) · `curl :8081/subjects` (194) · `GET /config/<subject>` (194/194 BACKWARD) · `registrar` ×2 (ids idénticos) · niveles: compatible → mismo id · opcional nuevo → v2 · obligatorio quitado → 409 · tipo cambiado → 409 | `evidencia/H5.S1.M2.txt`, `H5.S1.M2-subjects.json`, `H5.S1.M2-niveles.sh`, `H5.S1.M2-sin-payload-estable.txt` | VERIFIED |

## Ronda 2 — qué se corrigió del veredicto REV-G

| FAIL de REV-G | Corrección | Evidencia |
|---|---|---|
| M1 completitud: 6 tipos de `cumplimiento` (`plan.*`, `riesgo.*`, `seguridad.*`) sin fila | El inventario agrega toda emisión de tipo literal/constante que el broker no tiene, marcada `SIN TOPICO EN EL BROKER`; dueño = servicio que emite, no el prefijo. Hallazgo **G-4** + pedido **PG-5** (con `auto.create=false` esos eventos terminan `FALLIDO`). | `H5.S1.M1.txt`: `emitidos=209 sin_fila=[]`, `SIN_TOPICO` ×6 |
| M1 fantasma `aportes.reversas` (métrica) atribuido como productor | Citas `(metrica)` y `(prefijo)` (`startsWith`) → fila `FANTASMA`; los `(literal)` solo cuentan en el servicio del prefijo. G-2 ahora lista 3 fantasmas; PG-2 ampliado. | `H5.S1.M1.txt`: `FANTASMA` ×3 |
| M2 descartes mudos (`entregas.cuenta_destino_registrada`, `identidad.factor_enrolado`) | `_argumentos` ignora comentarios `//` y `/* */` y literales de carácter; todo `continue` va a hallazgo con su cita; contabilidad final: un sitio sin esquema ni hallazgo se marca y hace fallar `--verificar`. Salieron los 2 esquemas y **12 más** que caían como hallazgo falso por el mismo comentario (p. ej. `nucleo_financiero.aporte_aplicado`, cuyo `// garantia lo lee…` se pegaba a la clave `destino`). 180 → 194 esquemas. | `H5.S1.M2.txt`: `237 sitios … = 197 con esquema + 40 en hallazgo`, `0 descartes sin motivo` |
| «48 tipos» impreciso | Ahora: **36 hallazgos = 15 tipos nombrados + 21 sitios con tipo no literal** (los tipos detrás de esos 21 sitios no se enumeran). Corregido en entrega, ADR y pedidos. | `H5.S1.M2-sin-payload-estable.txt` |
| ADR-064 «pendiente» y `ADR-060` en `infra.yml` | ADR registra la **decisión de Pablo 2026-12-03 13:20 UTC** (Confluent 7.7.1; Karapace reemplazo documentado, sin asumir sus textos de error); fila del índice actualizada; comentarios de `infra.yml` y `base.yml` → ADR-064. | `verificar_boveda.py` → `TODO OK` |

## Qué se entregó

- `despliegue/compose/base.yml`: servicio `schema-registry` (`confluentinc/cp-schema-registry:7.7.1`, perfil
  `esquemas`/`todo`, se levanta con `--profile base --profile esquemas`, sin puerto publicado, `_schemas` con RF 1,
  BACKWARD global, healthcheck).
- `despliegue/infra.yml`: bloque `mensajeria.schema_registry` (qa/prod: 2 réplicas, RF 3, BACKWARD, subject strategy).
  `generar_k8s.py` no lo lee todavía (declarado en el bloque).
- `contratos/esquemas-eventos/` (**directorio nuevo**, 194 JSON Schema): junto a `contratos/pactos/`, porque es la
  carpeta donde el repo ya guarda los contratos de mensajes entre servicios; los pactos son el lado consumidor y estos
  esquemas el lado productor.
- `scripts/registrar_esquemas.py`: `extraer` (código → esquemas), `extraer --verificar` (deriva o descarte mudo → sale
  1) y `registrar` (BACKWARD por subject + registro idempotente). Solo biblioteca estándar.
- `docs/Arquitectura/ADR-064 Registro de esquemas de eventos.md` (060 reservado por el lote B; 061–063 son del lote D).
- `inventario/kafka.md`, `sesiones/pedidos/G.md`, `evidencia/H5.S1.*`.

## Desvíos del lote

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
4. **Tipos de campo**: solo los que el código dice sin ambigüedad (300 de 563 campos; el resto `{}`): no se adivinan
   tipos por el nombre de la variable. Afinar un `{}` a un tipo concreto sobre un subject ya registrado es un cambio
   NO compatible (el registro lo rechazó con 409, ver `H5.S1.M2.txt` «Guardia en acción»).
5. **G-4** abre una decisión para el dueño de `cumplimiento`: crear tópicos para `plan.*`/`riesgo.*`/`seguridad.*` o
   renombrar esos tipos a `cumplimiento.*` (cambio de contrato). Registrado en PG-5; no se resolvió acá.

## No cubierto

- Karapace (reemplazo documentado) no se ejecutó: si se cambia, se repiten los tres niveles contra ella.
- `docs.confluent.io` no fue alcanzable: la API y la configuración se verificaron contra la fuente del tag v7.7.1 en
  GitHub y los scripts dentro de la imagen.
- **36 hallazgos sin payload estable** (15 tipos + 21 sitios con tipo no literal, tipos no enumerados) + **2 consumidos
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

`inventario/kafka.md` (G-1 a G-4) y `sesiones/pedidos/G.md` (PG-1 a PG-5).
