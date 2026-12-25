# Servicio `kyc`

Expediente de identidad que sale de `identidad` (trabajo `2026-12-02-kong-capturas-microservicios`, H4.S3).
El límite exacto —qué pasa y qué se queda— está en
[`inventario/limite-kyc.md`](../../docs/trabajo/2026-12-02-kong-capturas-microservicios/inventario/limite-kyc.md).

> **Este README enlaza, no repite.** La especificacion esta en `docs/CasosDeUso/`;
> un dato en dos lugares diverge.

> **Estado: corte de código (H4.S3.M4).** Tiene el expediente de identidad: las tablas `documento_identidad`,
> `verificacion_kyc` y `borrador_onboarding` (H4.S3.M3), las rutas del expediente, el borrador del alta y la decisión
> del backoffice. Las rutas públicas son las mismas que tenía `identidad`: Kong envía a `kyc` las subrutas más
> específicas. Los datos del titular (nombre y contacto) **no se copian**: se le piden a `identidad` por API, con
> credencial de servicio, timeout y circuit breaker (AMB-F10).

| | |
| --- | --- |
| **Esquema** | `kyc` |
| **Rol de base** | `svc_kyc` |
| **Prefijos de ruta** | `/kyc`, `/identidad/verificaciones`, `/usuarios/{id}/documentos`, `/usuarios/{id}/verificacion`, `/usuarios/{id}/documento/fecha-expiracion`, `/usuarios/{id}/titularidad/verificacion`, `/usuarios/verificaciones/correo/{id}/borrador` (`scripts/modelo.py` `PREFIJOS`) |
| **Contrato** | [`openapi/kyc.yaml`](src/main/resources/openapi/kyc.yaml) |
| **Paquete** | `bo.aportaya.kyc` |
| **Nivel** | N2 ([`descriptor.yml`](descriptor.yml), ADR-037) |

## Casos de uso

| CU | Nombre | Estado |
| --- | --- | --- |
| CU-01 | Registro y apertura de billetera: la parte del expediente (documento, fotos, verificación, borrador del alta). El alta en sí sigue en `identidad` | **Implementado** (parte del expediente) |
| CU-02 | Revisar el expediente de identidad (decisión del backoffice) | **Implementado** |

## Eventos que emite

| Tema | Cuando |
| --- | --- |
| `kyc.verificacion_iniciada` | Se abrió la verificación de una persona (pacto `contratos/pactos/kyc-identidad-verificacion-iniciada.json`) |
| `kyc.verificacion_resuelta` | El backoffice aprobó o rechazó un expediente (pacto `contratos/pactos/kyc-identidad-verificacion-resuelta.json`) |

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
