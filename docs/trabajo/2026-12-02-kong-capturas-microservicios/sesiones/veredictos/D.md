# Veredicto del revisor — Lote D (PR #572)

> **REVISOR: FAIL** — 4 de 6 microtareas PASS; H5.S2.M2 y H5.S3.M3 FAIL, y además el lote tiene dos archivos fuera de `lote-D.md`.

- Revisado: `6c1c2737a` (rama `claude/kong-d-observabilidad`), 2026-12-03, por un revisor independiente (sesión de nube) que no escribió el código.
- Salidas completas: [`evidencia/REVISOR-D.txt`](../../evidencia/REVISOR-D.txt). Todos los valores de PII que se usaron son sintéticos.
- Base de comparación: la rama nace de `origin/pablo/plataforma/kong-capturas-microservicios`. Contra `origin/dev`
  aparecen además los archivos de planificación de esa base (`PLAN.md`, `sesiones/*`, `H0.*`), que no son del lote.

## Tabla

| ID | Veredicto | Comando del revisor | Salida (recortada) | Motivo |
|---|---|---|---|---|
| H5.S2.M1 | **PASS** | `docker compose -f despliegue/compose/base.yml -f despliegue/observabilidad/compose.yml --profile observabilidad up -d --wait` + `/ready`, `/api/health`, `/api/datasources/uid/{tempo,loki,prometheus}/health` + un span por OTLP y una línea de log | `exit=0`; tempo/grafana/prometheus `(healthy)`; `"Data source is working"` / `"successfully connected"`; Tempo devuelve la traza `dc2c88bf…` (`revisor-d`, `GET /revisor`, sin `enduser.id`); Loki: `resultados: 1` con `service_name=revisor-d`, `trazaId=a4a8e880…` | El CA se cumple en runtime. Observación: el comando de log de la evidencia (`docker run --rm --entrypoint echo …`) **no se pudo reproducir**: devolvió 0 resultados, porque `--rm` borra el archivo antes de que `filelog` lo lea. Con el contenedor vivo 5 s, la línea llega. |
| H5.S2.M2 | **FAIL** | Kong **3.9.1** real con el bloque `opentelemetry` **literal** de `origin/claude/kong-b-gateway:despliegue/kong/kong.yml` (líneas 1550–1562) + upstream instrumentado; TraceQL en Tempo; los niveles límite e inválido; Collector apagado de verdad | `{resource.service.name="kong"}` → **trazas: 0**; `{…="gateway"} && {…="upstream-rev"}` → 3 trazas, raíz `gateway`; `traceparent …-00` → traza **no encontrada**; traceparent basura → 200 e ignorado; Collector caído → 200 + `failed to send request: timeout`, y se recupera | (1) **Se usó un doble sin que hubiera bloqueo** (regla 65 §1). La evidencia dice «el lote B no tiene rama remota», pero su propio `git ls-remote` lista `claude/kong-b-gateway`, y el `kong.yml` de B con el plugin `opentelemetry` existe desde las 02:10 (commit `7e5ce0524`), antes del doble de las 02:33. (2) **El doble no respeta el contrato real**: B usa `service.name: gateway`, Kong 3.9.1 y `TRACING_INSTRUMENTATIONS=request`, mientras que el doble usa `kong`, 3.9.3 y `all`. Por eso el comando de repetición de la evidencia y PED-D3 dan 0 trazas contra la config real. (3) **Solo se ejercitó el nivel correcto**: faltan el límite y el inválido (regla 65 §4.2). Los corrió el revisor: la integración Kong → Collector → Tempo sí anda con la config de B. Hallazgo nuevo para el lote B: con `inject: preserve`, un cliente externo **apaga la traza** si manda `sampled=00`. |
| H5.S2.M3 | **PASS** (contra doble declarado) | Línea con formato CONSOLA desde un contenedor real → Collector → Loki, en los niveles correcto, límite e inválido + grep de PII sobre todo Loki | Correcto y límite: `[email] [cuenta] [telefono] [documento] [qr]`; UUID, trace id hex, `monto=150.00` y `anio=2026` intactos. Inválido: `unknown_service`, igual redactado. Grep sobre 2300 líneas: los 5 patrones y los valores sintéticos dan **0** | El doble está declarado (`H5.S2.M3.txt` y entregas), tiene 3 niveles y el revisor los reprodujo. Queda pendiente contra lo real: los logs por pedido de los servicios, que dependen de PED-D2 y no los verificó el revisor. |
| H5.S3.M1 | **PASS** | `./gradlew --no-daemon -q :plataforma:comun-mensajeria:e2eTest --tests 'bo.aportaya.plataforma.mensajeria.OutboxE2ETest'` + contraste de las afirmaciones del ADR-061 | `exit=0` · `tests="1" skipped="0" failures="0" errors="0" timestamp="2026-12-03T04:46:47.977Z"` · `Relevo.java:152-153 .forUpdate().skipLocked()` · `grep wal_level\|REPLICATION sql/` → 0 | El ADR cumple el formato y sus afirmaciones se verifican. Observación: `H5.S3.M1.txt` muestra `estado: propuesta`, pero el archivo dice `aceptada`; la evidencia no se re-ejecutó tras el cambio (regla 30.4). |
| H5.S3.M2 | **PASS** | Se contrastaron las rutas y las variables que cita el ADR-062 contra el repo | El inventario y `despliegue/TEST.md` existen; `RotacionDeSecretosContratoTest` existe; las 11 variables están como `${VAR}` en `docker-compose.coolify.yml`; no hay ningún secreto con valor literal | El ADR cumple el formato de la bóveda (`verificar_boveda.py` → `TODO OK`), tiene 5 disparadores de revisión y sus afirmaciones se verifican. |
| H5.S3.M3 | **FAIL** | `git ls-files \| grep -i AutorizacionNegativa`; `git grep -l "isUnauthorized()" -- 'servicios/*/src/test/*'`; tests de 401 de las rutas internas (ver abajo) | Con el nombre exacto `AutorizacionNegativaTest` hay **3** (aportes, auditoria, nucleo-financiero). Pero hay **6** matrices negativas (más cumplimiento, notificaciones e identidad) y **14 de 15** servicios tienen tests de 401 | El ADR-063 afirma que «los demás servicios no tienen todavía una matriz equivalente en su suite», y eso es **falso**. Hay que corregir la frase (y la de «hoy en aportes, auditoria y nucleo-financiero») con el conteo real. El CA de 401 sin credencial **sí** se cumple a nivel TESTED: `webTest` e `integrationTest` de aportes, cumplimiento e identidad dan `exit=0` con **46 tests, 0 fallos** (AutorizacionNegativaTest 4, AportesConsultasWebTest 6, AutorizacionNegativaWebTest 11, ReclamosControllerWebTest 10, UsuariosAutorizacionNegativaWebTest 9, UsuariosInvitacionesKycWebTest 6). El FAIL se debe solo a la afirmación falsa del ADR. |

## Rechazo automático (REVISOR.md)

| Criterio | Resultado |
|---|---|
| Archivo fuera del lote (`git diff --name-only origin/pablo/plataforma/kong-capturas-microservicios...HEAD`) | **FAIL**: `docs/Arquitectura/_Arquitectura.md` y `planes/00 Plan maestro.md` no están en `lote-D.md`. El desvío está declarado (lo exige el gate de bóveda), pero no hay ampliación de la lista del lote. Además, `planes/00 Plan maestro.md` **choca** con el lote B en la misma línea: B pasa de 56 a 57 ADR y D de 56 a 59; con los dos lotes mergeados el valor correcto es **60**. |
| Test borrado, en skip u only, o con la aserción debilitada | PASS: el diff no toca ningún `*Test*` ni `*test*` (0 líneas). |
| Binario de captura agregado | PASS: 0. |
| PII, secretos o tokens | PASS: solo `${GRAFANA_ADMIN_PASSWORD:?…}`, que es obligatoria y no tiene valor; la PII que aparece en la evidencia está declarada como sintética. |
| API de terceros sin URL de la versión fijada | PASS: hay URLs de Tempo 3.1.1, Loki 3.7.10, Grafana 13.3.1, contrib v0.115.0 y Kong 3.9.3. Falta la de Kong **3.9.1**, que es la versión del lote B (ver M2). |
| Palabra de estado más fuerte que la evidencia | **FAIL**: `entregas/D.md` dice `AVANCE 6/6 — 100 %` y H5.S2.M2 en `HECHO`, pero solo se ejercitó el nivel correcto y contra un doble injustificado. En `datasources.yml`, el comentario «De una traza se salta a sus logs por el trace id» contradice PED-D1: el log no lleva el trace id, así que el enlace hoy no devuelve nada. |
| Números de ADR | PASS: dev llega hasta ADR-058, B usa ADR-059 y D usa ADR-061..063; ninguna rama remota repite 060–063. |

## Qué hay que corregir para re-revisar

1. **H5.S2.M2**: repetir contra el `kong.yml` real del lote B (o contra la imagen `aportaya/kong`) con `service.name=gateway`, o pedirle a B el cambio a `kong` en `pedidos/D.md` y no en el doble. Ejercitar los niveles límite (traceparent con `sampled=00` y `01`) e inválido (traceparent basura y Collector apagado), y corregir en la evidencia la frase «sin rama remota». Registrar en PED-D3 o PED-D4 el hallazgo de `inject: preserve` con `sampled=00`.
2. **ADR-063**: corregir el conteo de matrices de autorización negativa.
3. **Alcance**: que el orquestador amplíe `lote-D.md` con `_Arquitectura.md` y `planes/00 Plan maestro.md`, o que esos cambios salgan del PR y vayan como pedido. Coordinar el contador de ADR con el lote B (valor final: 60).
4. Re-ejecutar la evidencia de H5.S3.M1 con el estado actual del ADR, y hacer reproducible el comando de log de H5.S2.M1 (contenedor vivo unos segundos, sin `--rm` inmediato).
5. Corregir el comentario de `datasources.yml` sobre el enlace traza → logs, o dejarlo condicionado a PED-D1.

## No cubierto por el revisor

- Kong → servicios de AportaYa (identidad): no se compilaron ni levantaron los jars. El revisor usó como upstream instrumentado un Grafana, que es un doble del servicio de abajo.
- La matriz en runtime de 7 endpoints × 4 credenciales de `H5.S3.M3.txt`, con servicios vivos (identidad, cumplimiento, aportes): no se reprodujo en runtime. El revisor corrió los tests de 401 equivalentes (ver la fila de M3).
- PED-D2 (`%n` literal en el patrón CONSOLA): no se verificó.
- El arranque en el VPS TEST y el perfil de log ESTRUCTURADO.
