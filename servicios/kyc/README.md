# Servicio `kyc`

Expediente de identidad que sale de `identidad` (trabajo `2026-12-02-kong-capturas-microservicios`, H4.S3).
El límite exacto —qué pasa y qué se queda— está en
[`inventario/limite-kyc.md`](../../docs/trabajo/2026-12-02-kong-capturas-microservicios/inventario/limite-kyc.md).

> **Este README enlaza, no repite.** La especificacion esta en `docs/CasosDeUso/`;
> un dato en dos lugares diverge.

> **Estado: esqueleto (H4.S3.M2).** Arranca y expone solo `/actuator/health/liveness` y
> `/actuator/health/readiness`. No tiene ruta de negocio, ni tablas de negocio, ni contrato todavia:
> ninguna clase salio de `identidad`. Su esquema tiene solo la infraestructura de mensajeria
> (`evento_dominio`, `evento_consumido`, `shedlock`; ADR-027). Cada pieza llega con su microtarea:
> tablas del expediente en H4.S3.M3 (con `aportaya.jooq`), contrato en H4.S3.M4 (con `aportaya.openapi`).

| | |
| --- | --- |
| **Esquema** | `kyc` (solo infraestructura de mensajeria hasta H4.S3.M3) |
| **Rol de base** | `svc_kyc` |
| **Prefijos de ruta** | — (H4.S3.M4) |
| **Contrato** | — (H4.S3.M4) |
| **Paquete** | `bo.aportaya.kyc` |
| **Nivel** | N2 ([`descriptor.yml`](descriptor.yml), ADR-037) |

## Casos de uso

| CU | Nombre | Estado |
| --- | --- | --- |
| | *(los llena `nuevo_cu.py`)* | |

## Eventos que emite

| Tema | Cuando |
| --- | --- |
| | |

## Eventos que consume

| Tema | De quien | Efecto |
| --- | --- | --- |
| | | |

## Trabajos programados

| Bloqueo | Cron | Que hace |
| --- | --- | --- |
| | | |

## Lo que este servicio NO puede hacer

- Leer el esquema de otro servicio. No tiene `GRANT`, y jOOQ no le genero las
  clases (invariante 11).
- Escribir el libro contable, salvo que sea `nucleo-financiero` (invariante 12).
- Usar JPA (ADR-016).
- Publicar a Kafka dentro de una transaccion: para eso esta el outbox (ADR-018).

## Como se trabaja acá

```bash
./gradlew :servicios:kyc:build -x test
./gradlew :servicios:kyc:integrationTest --tests '*ArranqueTest'   # Testcontainers
```

Skills: `arrancar-carril` primero, despues las diecinueve de todo carril de backend.
