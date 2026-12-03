# Entregas — Lote D (observabilidad y decisiones registradas)

> **AVANCE: 6 / 6 — 100 %** por DoD ejecutado con salida pegada, **pendiente de la revisión 2**. En la ronda 1 el
> revisor dio PASS a 4 / 6 (H5.S2.M2 y H5.S3.M3 en FAIL); esta ronda rehízo esas dos. 1 de las 6 sigue cerrada contra un
> doble declarado (H5.S2.M3, regla 65). H5.S2.M2 ya **no** usa doble: corrió contra el Kong y el kong.yml reales del lote B.

- Rama: `claude/kong-d-observabilidad` (desde `origin/pablo/plataforma/kong-capturas-microservicios`) · PR #572 (draft)
- Sesión: EJEC-D2, ejecutor de nube, 2026-12-03 ~05:15–05:50 UTC · dockerd local de la sesión
- **Peldaño del lote: WRITTEN** (regla 30.5, el más bajo de sus áreas: el ADR-062, que es un documento). Por área en la
  tabla. Ninguna área está en REGRESSION_VERIFIED: falta la revisión 2, la regresión del módulo y el VPS TEST.

| ID | Microtarea | Estado | DoD (comando) | Evidencia | Peldaño |
|---|---|---|---|---|---|
| H5.S2.M1 | Tempo + Loki + Grafana y exporters del Collector | HECHO | `docker compose -f despliegue/compose/base.yml -f despliegue/observabilidad/compose.yml --profile observabilidad up -d --wait` + `/ready`, `/api/health`, health de los 3 datasources + script de log reproducible (3 / 3) | `evidencia/H5.S2.M1.txt` (ronda 2 al final) | VERIFIED (local) |
| H5.S2.M2 | Traza de punta a punta con span de Kong | HECHO | Kong 3.9.1 + `kong.yml` del lote B @50279262d (service.name=kong) → identidad real → Tempo; `GET tempo:3200/api/v2/traces/<id>`; niveles límite (sampled=01 / 00) e inválido (traceparent basura, Collector apagado con `docker stop`) | `evidencia/H5.S2.M2.txt` (ronda 2 arriba; ronda 1 conservada y marcada SUPERADA) | VERIFIED (local, contra la rama de B sin mergear) |
| H5.S2.M3 | Logs sin PII en Loki | HECHO (contra doble del formato de log, declarado) | consulta Loki por `trazaId` con resultado + grep de 5 patrones de PII = 0, en 3 niveles | `evidencia/H5.S2.M3.txt` | VERIFIED contra doble (revisor ronda 1: PASS) |
| H5.S3.M1 | ADR Debezium descartado | HECHO | `docs/Arquitectura/ADR-061 Debezium descartado.md` + `./gradlew --no-daemon -q :plataforma:comun-mensajeria:e2eTest --tests 'bo.aportaya.plataforma.mensajeria.OutboxE2ETest'` → exit=0, 1 test, 0 fallos (re-ejecutado sobre el ADR vigente) | `evidencia/H5.S3.M1.txt` (ronda 2 al final) | TESTED |
| H5.S3.M2 | ADR Vault descartado por ahora | HECHO | `docs/Arquitectura/ADR-062 Vault descartado por ahora.md` (5 disparadores); sin cambios desde la ronda 1 | `evidencia/H5.S3.M2.txt` | WRITTEN (documento; revisor ronda 1: PASS) |
| H5.S3.M3 | Autenticación entre servicios + ADR mTLS/mesh | HECHO | 7 suites de 401/403 (`webTest` de aportes, cumplimiento, identidad y notificaciones + `integrationTest` de aportes) → exit=0, 55 tests, 0 fallos; ADR-063 con el conteo real (3 `AutorizacionNegativaTest`, 6 matrices, 14 / 15 servicios con 401) | `evidencia/H5.S3.M3.txt` (ronda 2 al final) | TESTED (+ matriz en runtime de la ronda 1, 4 de 15 servicios) |

## Qué cambió en la ronda 2 (respuesta a los 5 puntos de `veredictos/D.md`)
1. **H5.S2.M2**: sin doble. Kong real del lote B (imagen de su Dockerfile, su `base.yml`, su `kong.yml` con
   `service.name: kong` tras PED-D3) + identidad real (bootJar, esquema aplicado). Tres niveles ejercitados.
   La frase falsa «el lote B no tiene rama remota» quedó corregida en la evidencia. Hallazgo `sampled=00` → PED-D6.
2. **ADR-063**: el conteo lo hizo el ejecutor y cita los 6 archivos (3 de pertenencia a nivel de objeto, 3 web de 401/403).
3. **Alcance**: `sesiones/lote-D.md` trae la ampliación del orquestador (copiada de 5287f2773). Contador de ADR:
   la rama D dice 59 (el gate cuenta los ADR del mismo árbol); al mergear con B se resuelve a 60. Simulado con el gate
   en verde (y en rojo con 59) en `evidencia/H5.S3.ADR-contador.txt`.
4. **H5.S3.M1** re-ejecutada; **H5.S2.M1** con comando de log reproducible (contenedor vivo, espera por condición), 3 / 3.
5. **`datasources.yml`**: el comentario dice que el enlace traza → logs hoy no devuelve nada y queda condicionado a PED-D1.

## Qué cambió (archivos del lote)
- `despliegue/observabilidad/compose.yml` (nuevo): Tempo 3.1.1, Loki 3.7.10, Grafana 13.3.1; se combina con
  `compose/base.yml`. Grafana solo en `127.0.0.1:3000`, contraseña obligatoria por `GRAFANA_ADMIN_PASSWORD`.
- `despliegue/observabilidad/{tempo,loki}.yml`, `grafana/aprovisionamiento/datasources/datasources.yml` (nuevos).
- `despliegue/observabilidad/otel-collector.yml`: trazas → Tempo, logs (json-file de Docker) → Loki, redacción de PII.
- `docs/Arquitectura/ADR-061`, `ADR-062`, `ADR-063` (nuevos); `docs/Arquitectura/_Arquitectura.md` (3 filas) y
  `planes/00 Plan maestro.md` (contador), en alcance por la ampliación del orquestador.
- No se tocó: `base.yml`, `docker-compose.coolify.yml`, `despliegue/kong/**` (lote B), `comun-mensajeria` (solo se
  ejecutó su test), código de servicios, `PLAN.md`.

## Pedidos a otros dueños (`sesiones/pedidos/D.md`)
- PED-D1 enlace traza → logs (el log lleva `trazaId`, no el trace id de OTel) · comun-web. **Abierto.**
- PED-D2 `%n` literal en el patrón CONSOLA · comun-web. Bug de producto. **Abierto.**
- PED-D3 plugin `opentelemetry` de Kong con `service.name=kong` · lote B. **Atendido** (52d6154e) y verificado en H5.S2.M2.
- PED-D4 el gateway Spring no exportaba trazas · lote B. B retiró `plataforma/gateway` (ef9b357f); queda como historia.
- PED-D5 garantia → cumplimiento con cuenta de servicio · DECISION_REQUIRED (Pablo / seguridad). **Abierto.**
- PED-D6 **nuevo**: un cliente externo apaga la traza con `traceparent …-00` (`inject: preserve`) · lote B. **Abierto.**

## No cubierto
- **H5.S2.M2 contra `dev`**: se verificó contra la rama del lote B @50279262d sin mergear, con `kong.yml` (máquina de
  desarrollo), no con `kong.desplegado.yml` (TEST). Si B cambia el plugin (p. ej. por PED-D6), hay que volver a correr la
  sonda (texto en `evidencia/H5.S2.M2.txt`). Tampoco hay un segundo salto servicio → servicio en la misma traza.
- **Logs por pedido de servicios reales en Loki**: siguen sin llegar bien por PED-D2; H5.S2.M3 sigue contra el doble del formato.
- La matriz en runtime de 7 endpoints × 4 credenciales (ronda 1) no se repitió en esta ronda; se corrieron los tests.
- `inversiones` no tiene ningún test de 401 (dato del conteo, no es de este lote).
- Perfil de log ESTRUCTURADO (staging/production) y el VPS TEST: sin acceso desde esta sesión.
- MinIO no se levantó (quay.io bloqueado por el proxy de la sesión); identidad arranca sin él.

## Riesgos residuales
- El Collector corre como root (`user: "0:0"` en el overlay) para leer `/var/lib/docker/containers` (montaje de solo lectura).
- La redacción por regex tapa también fracciones de segundo largas dentro del cuerpo y no detecta nombres ni direcciones.
- Al reiniciar el Collector lee media línea de su propio json-file: un evento de error por reinicio (`action=send`).
- Con el Collector caído, Kong descarta los spans de ese intervalo (el pedido no se corta): hay un hueco de trazas, no de servicio.
- `sampled=00` desde un cliente externo oculta su traza (PED-D6) mientras B no decida.
- La decisión de Tempo en TEST contradice una nota previa del Collector («Tempo se descartó por memoria, D4»): la tabla del
  PLAN dice SÍ; límites: Tempo 512m, Loki 512m, Grafana 512m. Confirmar con Pablo antes de encenderlo en TEST.

## Desvíos
- Ronda 1 (CI del PR #572): el gate `scripts/verificar_boveda.py` exigió secciones, estado válido e índice para los ADR
  nuevos; se tocaron `_Arquitectura.md` y `Plan maestro`, fuera de la lista original. Regularizado por la ampliación del orquestador.
- Ronda 2: la verificación de H5.S2.M2 se montó en un worktree desacoplado de la rama de B (solo lectura) con
  `despliegue/observabilidad/` de esta rama copiado encima; nada de eso se commiteó en B.
- El clon principal de la sesión tenía `gradlew.bat` modificado por fin de línea (artefacto del checkout, no del lote):
  se guardó en `git stash` y se trabajó en un worktree aparte; no entra en este PR.
