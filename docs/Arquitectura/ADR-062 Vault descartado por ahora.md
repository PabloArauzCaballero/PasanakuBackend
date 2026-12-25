---
tags:
  - arquitectura
  - adr
  - seguridad
  - secretos
titulo: "ADR-062 — Vault / OpenBao descartado por ahora: secretos en el gestor de Coolify hasta el paso a producción"
estado: aceptada
fecha: 2026-12-03
---

# ADR-062 — Vault / OpenBao descartado por ahora

> No se agrega HashiCorp Vault ni OpenBao. Los secretos siguen en las variables de entorno que el gestor de
> Coolify inyecta en `docker-compose.coolify.yml`, con validación al arrancar y rotación ensayada. La decisión
> **vence**: se revisa obligatoriamente antes de operar con dinero real o al pasar a más de un host, y antes si
> ocurre cualquier disparador de la sección final.

> **Constancia (veraz).** Redactado por el ejecutor del lote D (H5.S3.M2 del trabajo
> [`2026-12-02-kong-capturas-microservicios`](../trabajo/2026-12-02-kong-capturas-microservicios/PLAN.md)), a partir
> de la tabla «Decisiones técnicas tomadas» de ese plan («Un solo VPS con secretos en Coolify; el unseal es operación
> nueva sin dueño. Se revisa al pasar a producción»). **Pendiente de la confirmación de Pablo** en el PR del lote D (#572); hasta entonces rige como la decisión tomada en el plan.

## Contexto

Hechos del repositorio (verificados el 2026-12-03):

- **Un solo host.** TEST corre en un VPS con Coolify; la infraestructura (PostgreSQL, PgBouncer, MinIO, Redis,
  Kafka) vive fuera de Coolify en el mismo VPS (`despliegue/TEST.md`).
- **Inyección por entorno.** `docker-compose.coolify.yml` (generado por `scripts/generar_compose.py --coolify`, no se
  edita a mano) toma cada secreto como `${VARIABLE}` del entorno de Coolify: `JWT_CLAVE_FIRMA`, `SEGURIDAD_PIMIENTA`,
  `MFA_LLAVES`, `BD_CLAVE`, `APORTES_WEBHOOK_SECRETO`, `ENTREGAS_LLAVE_CIFRADO_CUENTAS`, las claves de las cuentas de
  servicio (`GARANTIA_SERVICIO_CLAVE`, `ENTREGAS_SERVICIO_CLAVE`, `GRUPOS_SERVICIO_CLAVE`, `INVERSIONES_SERVICIO_CLAVE`)
  y otros. Ninguno tiene valor en el repositorio.
- **Fallo al arrancar.** Cada servicio valida su configuración y no levanta si falta un secreto obligatorio
  ([Entornos y despliegue](./Entornos%20y%20despliegue.md), sección Configuración; regla 90.3.4).
- **Inventario y rotación ensayada.** [`docs/operacion/rotacion-de-secretos-ensayada.md`](../operacion/rotacion-de-secretos-ensayada.md)
  lista cada secreto, quién lo usa, su clase y el costo de rotarlo; `RotacionDeSecretosContratoTest` falla si aparece
  un secreto nuevo sin fila en ese inventario. La firma de JWT tiene ventana de dos claves (`JWT_CLAVE_FIRMA_ANTERIOR`).

## Decisión

**No se adopta Vault/OpenBao por ahora.** El gestor de secretos son las variables de entorno de la aplicación en
Coolify, con el inventario y el procedimiento de rotación ya existentes.

## Motivo

1. **El *unseal* es una operación nueva sin dueño.** Un Vault autoalojado arranca sellado después de cada reinicio
   del VPS: alguien con las llaves tiene que abrirlo, o hay que configurar *auto-unseal* contra un KMS externo que hoy
   no existe. En un solo VPS, un Vault sellado deja a los quince servicios sin arrancar: se cambia un riesgo de
   confidencialidad por uno de disponibilidad total.
2. **En un solo host no aísla más.** Vault y los servicios comparten la máquina y el usuario de Docker; quien
   compromete el host lee los secretos en memoria de los procesos igual que hoy lee el entorno. La ganancia real de
   Vault (secretos dinámicos de corta vida, auditoría de lectura, políticas por servicio) pide además cambiar cada
   servicio para leer de Vault, no del entorno.
3. **Respaldo y recuperación nuevos.** El almacenamiento de Vault es un dato crítico más que respaldar, cifrar y
   ensayar restaurando (regla 97.3.6, skill `backup-restore-dr`); sin ese ensayo, perder el VPS es perder los secretos.
4. **Lo que hoy se exige ya se cumple** sin Vault: nada en el repositorio ni en la imagen (90.3.1-3), validación al
   arrancar (90.3.4), rotación documentada y ensayada (90.3.5).

## Consecuencias

- Positivas: ninguna pieza nueva que operar; el procedimiento de rotación existente sigue siendo la fuente.
- Negativas (riesgo residual aceptado **solo** mientras no haya dinero real):
  - No hay auditoría de **lectura** de secretos por servicio ni por persona.
  - Las credenciales son estáticas (no hay credenciales de base de datos de corta vida).
  - Rotar exige reiniciar el servicio que la usa (no hay recarga en caliente).
  - Quien administra Coolify ve todos los secretos de todos los servicios.

## Disparadores de revisión (este ADR vence)

Se reabre y se decide de nuevo, con propuesta escrita, ante **cualquiera** de estos:

1. **Antes de operar con dinero real** (paso a producción, P-14). Revisión obligatoria aunque no haya otro disparador.
2. **Más de un host** o el paso a Kubernetes (ADR-037): los secretos dejan de poder vivir en el entorno de una sola
   aplicación de Coolify.
3. Un requisito regulatorio o de auditoría que exija **registro de acceso de lectura** a secretos o separación de
   funciones sobre ellos.
4. Un **incidente** de exposición de un secreto, o una rotación ensayada que no se pueda completar sin corte.
5. La necesidad de **credenciales de base dinámicas** por servicio (por ejemplo, para reducir el impacto de una
   credencial `svc_*` filtrada).

## Alternativas descartadas

| Alternativa | Por qué no ahora |
|---|---|
| Vault/OpenBao autoalojado en el mismo VPS | *Unseal* sin dueño, misma superficie que el host, respaldo nuevo (arriba) |
| Gestor de secretos de una nube (KMS + Secrets Manager) | Agrega un proveedor y su contrato (ADR-058) para un solo VPS; se evalúa junto con el disparador 1 o 2 |
| SOPS/age con secretos cifrados en el repositorio | Pone material de secretos en el historial de git; rotar exige reescribir y redistribuir llaves |

## Cómo se verifica

- `RotacionDeSecretosContratoTest` (plataforma/comun-pruebas) falla si aparece un secreto sin fila en el inventario de
  `docs/operacion/rotacion-de-secretos-ensayada.md`.
- Ningún secreto con valor en el repositorio: `docker-compose.coolify.yml` solo trae `${VARIABLE}`.
- Revisión obligatoria registrada como disparador 1 antes de operar con dinero real.
