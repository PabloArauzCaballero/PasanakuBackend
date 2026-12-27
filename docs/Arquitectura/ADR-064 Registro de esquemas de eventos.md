---
tags:
  - arquitectura
  - adr
  - mensajeria
  - kafka
  - contratos
titulo: "ADR-064 — Registro de esquemas de los eventos: Confluent Schema Registry 7.7.1, JSON Schema, BACKWARD por subject"
estado: aceptada
fecha: 2026-12-03
---

# ADR-064 — Registro de esquemas de los eventos de dominio

> Los eventos que el relevo del outbox publica en `aportaya.<tipo>` tienen su esquema **versionado** en un registro,
> con compatibilidad **BACKWARD por subject**. El registro es `confluentinc/cp-schema-registry:7.7.1`, la misma
> línea de plataforma que el broker (`cp-kafka:7.7.1`). Los esquemas son **JSON Schema** extraídos del código
> (`contratos/esquemas-eventos/`), salvo los que el código no dice enteros, que se escriben a mano (decisión 5).

> **Constancia (veraz).** Redactado por el ejecutor del lote G (H5.S1 del trabajo
> [`2026-12-02-kong-capturas-microservicios`](../trabajo/2026-12-02-kong-capturas-microservicios/sesiones/entregas/G.md)).
> **Decisión de Pablo del 2026-12-03 13:20 UTC** (`sesiones/lote-G.md`, rama del orquestador): Confluent Schema
> Registry 7.7.1, uso interno permitido por su licencia; Karapace queda documentado como reemplazo. Número 064 para no chocar con 060 (reservado por el lote B) ni 061–063 (lote D).

## Contexto

- El cuerpo de cada mensaje es `evento_dominio.payload`, el JSON de `EventoDominio.carga` (un `Map<String,Object>`)
  serializado por Jackson (`plataforma/comun-mensajeria/.../Outbox.java:59` y `:70`). No hay clases de payload: el
  contrato real está en los `Map.of(...)` de cada emisión.
- El inventario del broker real (`inventario/kafka.md`, H5.S1.M1) da 334 tópicos `aportaya.*`: 282 de negocio y 52
  colas muertas.
- Ya existen pactos dirigidos por el consumidor en `contratos/pactos/` (24): describen lo que cada consumidor exige,
  no el esquema completo del productor. El registro no los reemplaza; los complementa del lado productor.

## Decisión

1. **Registro**: `confluentinc/cp-schema-registry:7.7.1`, servicio `schema-registry` en
   `despliegue/compose/base.yml` (perfil `esquemas` y `todo`, sin puerto publicado, ADR-025) y bloque
   `mensajeria.schema_registry` en `despliegue/infra.yml` para qa/prod (2 réplicas, `_schemas` con RF 3).
2. **Formato**: JSON Schema draft-07 (`schemaType: JSON`), porque el cuerpo ya es JSON y cambiarlo a Avro/Protobuf
   tocaría `comun-mensajeria` y los 15 servicios (fuera de alcance, y de EJEC-12).
3. **Subject**: `aportaya.<tipo>-value` (TopicNameStrategy, el default del serializador).
4. **Compatibilidad**: `BACKWARD` fijada **en cada subject** (`PUT /config/<subject>`), además del global.
5. **Fuente de verdad**: el código. `scripts/registrar_esquemas.py extraer` arma un esquema por cada tipo cuyo payload
   es un `Map.of(...)` literal: claves = `properties` y `required` (`Map.of` no admite nulos: la clave siempre está);
   tipo solo si el código lo dice sin ambigüedad (`toString()`, `name()`, `String.valueOf`, literal); el resto queda
   sin restricción de tipo; `additionalProperties: false`. Los comentarios `//` y `/* */` se blanquean antes de leer.
   El **tipo** de cada sitio se rastrea hasta sus literales (literal, constante, ternario, `switch`, variable local,
   parámetro de un método emisor, enum): los **237** sitios `new EventoDominio(` de `servicios/*/src/main` se resuelven
   a **274 tipos**, con **0 descartes**; un sitio que no se pudiera resolver sale como `DESCARTE <archivo:línea>` y
   `extraer --verificar` falla (igual que ante deriva código ↔ esquemas). Un tipo emitido desde varios sitios —incluidos
   los de tipo calculado— con claves distintas, o con carga no literal en algún sitio, **no** se registra: hoy
   **224 tipos con esquema + 50 tipos sin payload estable** = 274 (`evidencia/H5.S1.M2-sin-payload-estable.txt`).
   Entre esos 50 están `inversiones.orden_rechazada` y `nucleo_financiero.retiro_rechazado`, que la primera corrida
   registró con las claves de un solo sitio: el otro sitio (tipo calculado) emite claves distintas, así que el esquema
   cerrado rechazaría eventos reales. Se retiraron.
   **Desde el 2026-12-25:** un tipo sin payload estable puede tener su esquema **escrito a mano**, y `extraer` lo conserva
   mientras alguien lo emita (antes lo borraba, y así se iban a perder los de `desembolso_acreditado` y `retencion_liberada`).
   Se comprueba contra las claves que el código sí dice. `extraer --verificar` corre en CI y `extraer`, en `regenerar.sh`:
   sin eso, 36 de los 242 esquemas habían quedado viejos. Al nacer el control eran 246, cuatro de ellos a mano.
   **Desde el 2026-12-26:** también lee un aviso que se **vuelve a publicar** (`e.tipo()` y la carga original más lo que se le
   agrega): lo sigue hasta cada aviso original, y si uno solo no se lee es `DESCARTE`. Un método del mismo nombre de otra
   clase del servicio ya no se toma por una llamada al propio. Hoy son 274 esquemas y 292 sitios, con 0 descartes.
   **Qué no comprueba:** que haya esquema no quiere decir que cada evento cumpla el suyo. De 6 esquemas escritos a mano el
   código no dice ni las claves, y de 9 datos no dice el tipo: ahí vale lo escrito y nadie lo confirma. De los otros
   esquemas a mano se comparan las claves, no los tipos. Están uno por uno en
   `docs/auditoria-produccion/esquemas-sin-confirmar.json`, con un tope que solo baja; uno nuevo es falla.
6. **Fuera del registro**: `aportaya.identidad.revocacion` (no pasa por el outbox, GU-15) y las `.DLT` (copian el
   mensaje original con cabeceras de error).

## Motivo

- **Misma línea de plataforma que el broker** (7.7.1): compatibilidad de versión sin matriz que mantener, misma
  imagen base y mismo mecanismo de configuración (`SCHEMA_REGISTRY_*`).
- **La API que el plan pide** (`GET :8081/subjects`, `PUT /config/<subject>`, 409 ante un esquema incompatible) es la
  nativa de este registro; las alternativas open source la emulan.
- **JSON Schema** porque el cuerpo ya es JSON y no hay clases de payload: el contrato real vive en los `Map.of`.
- **Extraído y no escrito a mano**: un esquema escrito a mano diverge del código el día que alguien agrega un campo;
  `extraer --verificar` convierte esa divergencia en una salida distinta de cero.

### Qué significa BACKWARD con modelo cerrado (verificado contra el registro real)

| Cambio | Resultado | Evidencia |
|---|---|---|
| Mismo esquema | compatible, mismo id | `evidencia/H5.S1.M2.txt` nivel correcto |
| Campo **opcional** nuevo | compatible → versión 2 | nivel límite |
| Campo obligatorio quitado | **409** `PROPERTY_REMOVED_FROM_CLOSED_CONTENT_MODEL` | nivel inválido a |
| Tipo cambiado | **409** `TYPE_CHANGED` | nivel inválido b |

Consecuencia operativa: quitar un campo de un evento exige primero dejar de leerlo en los consumidores y luego un
subject nuevo o un cambio de compatibilidad registrado (expandir → migrar → contraer, regla 97.3.5).

## Alternativas descartadas

| Opción | Licencia | Por qué no |
|---|---|---|
| **Karapace 6.2.4** (`ghcr.io/aiven-open/karapace`) | Apache-2.0 (verificado en `LICENSE` del tag) | Es la opción **open source** estricta y es compatible con la API de Confluent en `:8081`. No se pudo **ejecutar** en la sesión del ejecutor: los blobs de `ghcr.io` están bloqueados por la red de la sesión y la construcción desde la fuente exigía rodear ese bloqueo. Sin ejecutarla no se adopta (regla 00 §1.3). **Reemplazo documentado** (decisión de Pablo): según su README, «compatible with Schema Registry 6.1.1 on API level», con JSON Schema y BACKWARD — cubre las tres llamadas de `registrar_esquemas.py`. Los textos de error (`PROPERTY_REMOVED_FROM_CLOSED_CONTENT_MODEL`, `TYPE_CHANGED`) son de Confluent y **no** se asumen en Karapace: si se cambia, se repiten los tres niveles contra ella. |
| Apicurio Registry | Apache-2.0 | API compatible bajo `/apis/ccompat/v7`, no en `/subjects`; más pieza de la necesaria. |
| Sin registro (solo pactos) | — | Los pactos cubren al consumidor que existe; no detienen un cambio incompatible del productor antes del deploy. |

## Licencia — decisión tomada

El registro de Confluent se distribuye bajo **Confluent Community License 1.0** (texto en la imagen:
`/usr/share/doc/schema-registry/LICENSE-ConfluentCommunity`; README del tag v7.7.1: «licensed under the Confluent
Community License, except for the client-* and avro-* libs»). Permite usarlo y modificarlo; excluye ofrecerlo como
SaaS que compita con Confluent («Excluded Purpose», §1). **No es una licencia OSI.** El lote pedía «open source» y a
la vez nombraba esta opción; la ambigüedad la resolvió **Pablo el 2026-12-03 13:20 UTC**: se usa Confluent 7.7.1
porque el uso interno de AportaYa (el registro no se ofrece como servicio a terceros) no cae en el «Excluded Purpose».
Karapace queda como reemplazo documentado.

## Consecuencias

- Agregar un campo **opcional** a un evento es libre; quitar un campo o cambiar su tipo exige el camino expandir →
  migrar → contraer, con subject o compatibilidad nuevos registrados en un ADR.
- Afinar un campo sin tipo (`{}`) a un tipo concreto sobre un subject ya registrado **también** es incompatible (el
  registro lo rechazó con 409 en la evidencia): conviene que los emisores pasen a `Map.of` con tipos explícitos antes
  del primer registro en un entorno compartido.
- Los productores **no** validan contra el registro al publicar: la protección existe solo si `extraer --verificar`
  y `registrar` corren en la CI (pedido PG-3 del lote G).
- 50 tipos sin payload estable, 2 tópicos consumidos sin productor, `aportaya.identidad.revocacion` y las `.DLT`
  quedan fuera del registro hasta que su emisión se vuelva literal.
- Un registro caído no afecta el camino de usuario: ningún servicio lo consulta para publicar ni consumir.

## Cómo se verifica

```
docker compose -f despliegue/compose/base.yml --profile base --profile esquemas up -d --wait kafka schema-registry
python3 scripts/registrar_esquemas.py extraer --verificar      # 0 con deriva
python3 scripts/registrar_esquemas.py registrar --registry http://schema-registry:8081   # desde la red interna
curl -s http://schema-registry:8081/subjects                    # 224 subjects
curl -s http://schema-registry:8081/config/<subject>            # {"compatibilityLevel":"BACKWARD"}
```

Evidencia literal, con los tres niveles del contrato: `docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H5.S1.M2.txt`.

## Referencias

- Fuente: https://github.com/confluentinc/schema-registry/tree/v7.7.1 (commit `5aa20fa51e27`, 2024-09-06):
  `core/src/main/java/io/confluent/kafka/schemaregistry/rest/SchemaRegistryConfig.java` (`host.name`,
  `kafkastore.bootstrap.servers`, `kafkastore.topic`, `kafkastore.topic.replication.factor` default 3,
  `schema.compatibility.level` default `backward`, `leader.eligibility`).
- Mapeo de variables: `/etc/confluent/docker/configure` y `schema-registry.properties.template` dentro de la imagen
  (`env_to_props('SCHEMA_REGISTRY_', '')`, exige `SCHEMA_REGISTRY_HOST_NAME` y bootstrap).
- `docs.confluent.io` no fue alcanzable desde la sesión del ejecutor; la verificación se hizo contra la fuente y la
  imagen. Karapace: https://github.com/Aiven-Open/karapace/tree/6.2.4 (README, `container/compose.yml`).
- `Map.of` sin nulos: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Map.html#unmodifiable

## Disparadores de revisión

- Confluent cambia la licencia o AportaYa pasa a ofrecer el registro como servicio a terceros («Excluded Purpose») →
  Karapace (repetir los tres niveles contra él: sus mensajes de error no son los de Confluent).
- Un servicio empieza a serializar con el serializador de Confluent (validación en el productor) → revisar subject
  strategy y el `version: "1"` fijo del envelope (`EnvelopeDeEvento.java:44`).
- Los 50 tipos sin payload estable pasan a `Map.of` literal o a records → se registran solos en la próxima corrida.
