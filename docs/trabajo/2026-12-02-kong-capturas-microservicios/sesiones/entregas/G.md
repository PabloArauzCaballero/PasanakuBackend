# Entrega — Lote G (Kafka y Schema Registry, H5.S1) — EJEC-G

> **AVANCE: 2 / 2 — 100 %.** (pendiente del veredicto del revisor; el PR mergea DESPUÉS del merge de la tanda 2 del MVP)

- Fecha: 2026-12-03 · Rama: `claude/kong-g-schema-registry` desde `origin/claude/nice-mayer-29szbv` @ `cdf551fbb`,
  con `nice-mayer` @ `9845599c6` traído por `git merge` (sin rebase) a mitad del trabajo; M1 y M2 se re-verificaron
  después del merge (regla 30.4).
- Peldaño alcanzado: **VERIFIED** en las dos microtareas (broker y registro reales del compose, persistencia real en
  `_schemas`, idempotencia ejercitada). No `REGRESSION_VERIFIED`: falta el veredicto del revisor y la CI del PR.

## Microtareas

| ID | Microtarea | Estado | Comando de verificación | Evidencia | Peldaño |
|---|---|---|---|---|---|
| H5.S1.M1 | Inventario de topics, productores y consumidores con dueño | HECHO | `docker exec aportaya-kafka kafka-topics --bootstrap-server kafka:9092 --list` (tras `despliegue/host/crear-topicos.sh`) + `python3 evidencia/H5.S1.M1-inventariar.py evidencia/H5.S1.M1-kafka-topics-list.txt` | `evidencia/H5.S1.M1.txt`, `evidencia/H5.S1.M1-kafka-topics-list.txt`, `inventario/kafka.md` (334 filas, una por tópico, con dueño y `archivo:línea`) | VERIFIED |
| H5.S1.M2 | Schema Registry en infra + esquemas existentes con BACKWARD + 3 niveles | HECHO | `curl :8081/subjects` (180), `GET /config/<subject>` (180/180 BACKWARD), `registrar` ×2 (ids idénticos), niveles: compatible → mismo id · opcional nuevo → v2 · obligatorio quitado → 409 · tipo cambiado → 409 | `evidencia/H5.S1.M2.txt`, `H5.S1.M2-subjects.json`, `H5.S1.M2-niveles.sh`, `H5.S1.M2-sin-payload-estable.txt` | VERIFIED |

## Qué se entregó

- `despliegue/compose/base.yml`: servicio `schema-registry` (`confluentinc/cp-schema-registry:7.7.1`, perfil
  `esquemas`/`todo`, se levanta con `--profile base --profile esquemas`, sin puerto publicado, `_schemas` con RF 1,
  BACKWARD global, healthcheck).
- `despliegue/infra.yml`: bloque `mensajeria.schema_registry` (qa/prod: 2 réplicas, RF 3, BACKWARD, subject strategy).
  `generar_k8s.py` no lo lee todavía (declarado en el bloque).
- `contratos/esquemas-eventos/` (**directorio nuevo**, 180 JSON Schema): junto a `contratos/pactos/`, porque es la
  carpeta donde el repo ya guarda los contratos de mensajes entre servicios; los pactos son el lado consumidor y estos
  esquemas el lado productor.
- `scripts/registrar_esquemas.py`: `extraer` (código → esquemas), `extraer --verificar` (deriva; sale 1 si difiere) y
  `registrar` (BACKWARD por subject + registro idempotente). Solo biblioteca estándar.
- `docs/Arquitectura/ADR-064 Registro de esquemas de eventos.md` (060 reservado por el lote B; 061–063 son del lote D).
- `inventario/kafka.md`, `sesiones/pedidos/G.md`, `evidencia/H5.S1.*`.

## Desvíos del lote

- **Dos archivos fuera de la lista literal del lote**: `docs/Arquitectura/_Arquitectura.md` (una fila para ADR-064) y
  `planes/00 Plan maestro.md` (cifra «57 ADR» → «58 ADR»). Motivo: la CI del PR #577 falló en
  `scripts/verificar_boveda.py` («toda decisión está en el índice ['ADR-064']», «6 secciones», «estado válido» y
  «dice 57 ADR, son 58»): un ADR nuevo no pasa la bóveda sin esas dos líneas. Es el mismo patrón que usó el lote D
  para ADR-061..063. Cambio mínimo; los dos archivos los toca también el lote D, así que habrá conflicto trivial de
  cifra al integrar (el número correcto es el que dé `verificar_boveda.py` sobre el resultado).
- El ADR pasó a `estado: aceptada` (único estado válido para la bóveda además de rechazada/superada) con la constancia
  de «pendiente de confirmación de Pablo», como ADR-061..063.

## Puntos de 98.8

El lote no cambia ninguna llamada ni ningún mensaje entre servicios (no toca `servicios/**` ni `comun-mensajeria`):
agrega infraestructura y contratos del lado productor. **Saltos, duplicado en consumidor, caída del dependido y
traza: no aplican** a este cambio. Lo que sí aplica y se ejercitó: prueba de contrato del lado productor contra el
registro real (3 niveles) y el duplicado del registro (segunda corrida, mismo id). Si el registro está caído, **nada
del camino de usuario se afecta**: ningún servicio lo consulta para publicar ni consumir (ADR-064); solo falla
`registrar`.

## Decisiones y ambigüedades (para Pablo)

1. **Licencia**: el lote pedía «open source» y nombraba Confluent. Confluent Community License 1.0 **no es OSI**
   (texto verificado dentro de la imagen). Supuesto: el uso interno no cae en su «Excluded Purpose». Alternativa
   open source estricta: Karapace 6.2.4 (Apache-2.0, misma API): **no se pudo ejecutar** en esta sesión (blobs de
   `ghcr.io` bloqueados por la red de la sesión; construirla desde la fuente exigía rodear ese bloqueo y se abandonó).
   Confirmar.
2. **JSON Schema** y no Avro: el cuerpo ya es JSON; cambiar el formato tocaría `comun-mensajeria` y los 15 servicios.
3. **Modelo cerrado** (`additionalProperties: false`): fiel a `Map.of`; con BACKWARD permite agregar campos
   opcionales y prohíbe quitar campos (409 `PROPERTY_REMOVED_FROM_CLOSED_CONTENT_MODEL`).
4. **Tipos de campo**: solo los que el código dice sin ambigüedad (269 de 505 campos; el resto `{}`): no se adivinan
   tipos por el nombre de la variable. Afinar un `{}` a un tipo concreto sobre un subject ya registrado es un cambio
   NO compatible (el registro lo rechazó con 409, ver `H5.S1.M2.txt` «Guardia en acción»).

## No cubierto

- Karapace (alternativa open source) no se ejecutó: hay que repetir los tres niveles contra ella si se elige.
- `docs.confluent.io` no fue alcanzable: la API y la configuración se verificaron contra la fuente del tag v7.7.1 en
  GitHub y los scripts dentro de la imagen.
- **48 tipos sin payload estable** (carga armada en variable/método o tipo calculado) + **2 consumidos sin productor**
  (G-1) + `aportaya.identidad.revocacion` (fuera del outbox) + las 52 `.DLT`: sin esquema registrado.
- Los productores **no** validan contra el registro al publicar (no usan el serializador de Confluent): el registro
  protege solo si `extraer --verificar` y `registrar` corren en la CI (pedido PG-3). Hoy la protección es manual.
- Pactos del consumidor (`contratos/pactos/`) no se cruzaron automáticamente con los esquemas (a mano solo
  `periodo_recaudado`: los 4 campos del pacto coinciden con los del esquema extraído).
- qa/prod: el bloque de `infra.yml` no genera manifiestos k8s; registro con 3 brokers y 2 réplicas no ejercitado.
- La CI del PR: ver el comentario «EJECUTOR: listo para revisión».

## Hallazgos y pedidos

`inventario/kafka.md` (G-1 a G-3) y `sesiones/pedidos/G.md` (PG-1 a PG-4).
