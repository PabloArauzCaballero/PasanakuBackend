# Entregas — Lote F, H4.S3.M5–M7 (EJEC-F6, nube)

> **AVANCE: 2 / 3 — 66,7 %** de este tramo (H4.S3.M5, M6, M7). M5 HECHO (TESTED); **M6 HECHO** (re-verificado el
> 2026-12-04 22:29 sobre el head `63e71c3ef`, con el arreglo de P-F6-2 que hizo Pablo: 6/6 PASS contra el stack real).
> **M7 A MEDIAS:** todo pasa salvo el cuerpo del 503 de Kong con kyc caído, que no trae `{codigo,…}`
> (`DECISION_REQUIRED`: contrato de error del borde, ADR-060). CI del PR: «Bóveda, seguridad…» en rojo por un archivo
> de la base (`CUConsultarTitularesConRolRealTest.java`), igual de rojo en la base; arreglo propuesto en el PR.

- Fecha: 2026-12-04 · Sesión: EJEC-F6 (nube, contenedor efímero) · Rama: `claude/kong-f-m5m7` desde
  `origin/claude/kong-f-separacion` · PR draft con base `claude/kong-f-separacion`.
- No se tocó `PLAN.md` ni `REPORTE.md`. CA y DoD: filas H4.S3.M5–M7 del `PLAN.md`.

| ID | Microtarea | Estado | DoD (comando) | Evidencia | Peldaño |
|---|---|---|---|---|---|
| H4.S3.M5 | Autorización negativa + auditoría de lectura (90.2.7) | HECHO | `./gradlew :servicios:kyc:integrationTest --tests '*AutorizacionNegativaTest'` → 9/9 PASS, exit 0; regresión kyc check+integration+contract exit 0 (23/92/52/9/2, 0 fallas) | `evidencia/H4.S3.M5.txt` | TESTED |
| H4.S3.M6 | Alta CU-01 de punta a punta vía Kong | HECHO | `bash evidencia/H4.S3.M6-stack.sh` exit 0 · `python3 evidencia/H4.S3.M6-recorrido.py` exit 0 (6/6) sobre `63e71c3ef`; regresión kyc exit 0 (25/93/52/13/2) | `evidencia/H4.S3.M6.txt` §4 | VERIFIED (sin superficie visual: SKIP de prueba visual) |
| H4.S3.M7 | Caída de `kyc` | A MEDIAS | `python3 evidencia/H4.S3.M7-caida.py` exit 1 (8/9 PASS: falta el cuerpo `{codigo,…}` del 503 de Kong) | `evidencia/H4.S3.M7.txt` | VERIFIED (login, step-up, alta, no-500); cuerpo del error sin decidir |

## Plan de esta sesión (microtareas)

- **M5.a** — Mecanismo de bitácora de lectura: se reusa `comun.registro_acceso_datos` (lo escriben ya identidad CU-134 y
  entregas). CA: cada lectura de datos del expediente deja una fila con consultor, afectado, `DOCUMENTO_IDENTIDAD`,
  operación, justificación e IP, en la misma transacción. DoD: test de integración contra PostgreSQL real.
- **M5.b** — Matriz negativa por endpoint de kyc (otro usuario, rol insuficiente, sin token) contra el contexto Spring
  completo y PostgreSQL real (Testcontainers). DoD: `AutorizacionNegativaTest` en verde, salida pegada.
- **M6** — docker compose + Kong + Kafka reales; CU-01 completo hasta cuenta habilitada.
- **M7** — `docker stop` de kyc; login y step-up 200; carga del expediente → error del contrato.

## H4.S3.M5 — qué quedó

- **Mecanismo:** se reusa `comun.registro_acceso_datos` (no se crea otro). Nuevo `infraestructura/RegistroDeAccesoRepositorio`
  (copia del patrón de identidad CU-134 y de entregas) y `LecturasDelExpediente#registrarLectura`.
- **Qué lee y deja fila** (`tipo_dato=DOCUMENTO_IDENTIDAD`, con IP de la petición):
  cola del portal (`BUSQUEDA`, una fila por expediente MOSTRADO), foto (enlace) y bytes de foto (`LECTURA`, en la misma
  transacción), expediente devuelto al decidir (`LECTURA`), estado propio (`LECTURA`, consultor = afectado, con el contexto
  de la persona), cotejo de titularidad (`LECTURA`, sólo cuando el hash coincide y identidad conoce a la persona).
- **Matriz negativa** (contexto Spring entero + PostgreSQL real, app como `svc_kyc`): `AutorizacionNegativaTest` (portal de
  riesgo e internas) y `CU02ExpedienteAutorizacionNegativaTest` (expediente, titularidad, borrador). Ninguna petición
  denegada deja fila ni escribe.
- **Códigos observados:** sin token → 401 en rutas con `@Permiso` (y en `fecha-expiracion`/`iniciarVerificacion`, que exigen
  sesión); 403 en las públicas del expediente (sin revelar si existe); rol insuficiente u otra persona → 403; borrador con
  la verificación de otro correo → 422 `AP-CU01-09`. **Desvío del CA:** el CA dice «403/404 en los tres»; sin token el
  contrato de la casa es 401 (`GuardiaDePermiso`), no se cambió.
- **Tests existentes tocados (sin debilitar):** firmas con `ip` en 6 web tests (`any()` extra); `CU02RevisionTest` y
  `CUVerificarTitularidadTest` usan `ExpedientesDePrueba.persona()` (fila en `identidad.usuario`, que exigen las FK de la
  bitácora compartida, como `FixturaDeEntregas`); `CUVerificarTitularidadTest` pasa de `rol=SERVICIO_ENTREGAS` (que
  identidad no emite) al real `BACKOFFICE`.

### Hallazgo para el orquestador (fuera de mi lote, NO corregido)

- **`identidad` `ConsultarTitulares` (H4.S3.M4) escribe la bitácora con `Datos.comoSistema` → `app.rol=sistema`, y la
  política `pol_registro_acceso_datos_reservado` sólo admite BACKOFFICE/CUMPLIMIENTO/AUDITOR.** Reproducido en psql bajo
  `svc_identidad` (evidencia M5 §2): `new row violates row-level security policy`. En producción, cada
  `POST /usuarios/titulares/consulta` de kyc fallaría → la cola del backoffice y la respuesta de la decisión darían
  `AP-CU01-13`. Lo ejercita M6 contra el stack real.

## H4.S3.M6 — HECHO (re-verificación del 2026-12-04, 22:29)

- Pablo resolvió P-F6-2 en la base (`785ab9401` identidad: el rastro va a nombre del operador; `1d044f1c7` kyc reenvía
  el token del operador en `Token-Del-Operador`; pacto kyc-identidad-titulares). Con el head `63e71c3ef` y las imágenes
  reconstruidas, el recorrido da 6/6 sin experimento: cola 200, foto 200, aprobación 200 `APROBADA`, Kafka → cuenta
  `ACTIVO/BASICO`, login 200. Bitácora: lecturas propias, `BUSQUEDA`/`LECTURA` del operador en kyc y la
  `FICHA_PARTICIPANTE` de identidad a nombre del OPERADOR (antes de la cuenta de servicio).
- **No cubierto** (sigue): duplicado del evento reinyectado a mano en Kafka; MinIO real (doble S3); colección Postman.

### Historia: primera corrida (A MEDIAS, se conserva)

- **Qué anda (stack real, por Kong, Kafka real):** sesión del operador (TOTP) → OTP del alta → `POST /usuarios` 202 →
  identidad registró el documento en kyc en sincrónico (AMB-F11: `kyc.documento_identidad` = 1) → 5 fotos 201 (kyc) →
  estado `EN_REVISION` con el token de alta → bytes de la foto 200 → la decisión queda `APROBADA` con `revisada_por` →
  outbox `kyc.verificacion_resuelta` `PUBLICADO` → identidad lo consume una vez (`evento_consumido` = 1) → cuenta
  `ACTIVO/BASICO` → la persona inicia sesión: 200. El rastro 90.2.7 aparece en la base real (lecturas propias y del operador).
- **Qué no anda:** `GET /identidad/verificaciones` y la RESPUESTA de `POST …/decision` dan `422 AP-CU01-13`. Causa
  demostrada con el mismo `X-Request-Id` en los dos logs: identidad `ConsultarTitulares` → SQLSTATE 42501 (RLS de
  `comun.registro_acceso_datos`, P-F6-2) → 500 → kyc lo traduce al error del contrato. La decisión igual se aplica: el
  operador ve un error de algo que sí pasó (efecto colateral del mismo defecto).
- **Qué falta exactamente:** que el dueño de identidad saque el INSERT de la bitácora de `Datos.comoSistema` en
  `ConsultarTitulares` (o que se amplíe la política) y volver a correr `H4.S3.M6-recorrido.py`. Experimento hecho y
  **no commiteado**: con ese cambio, 6/6 PASS y la cola, la foto y la decisión dejan su fila (evidencia §3).
- **Dónde quedó:** rama `claude/kong-f-m5m7`; guiones `evidencia/H4.S3.M6-stack.sh` y `H4.S3.M6-recorrido.py`.
- **No cubierto:** duplicado del evento por Kafka reinyectado a mano (98.8.3; la idempotencia del consumidor la cubren los
  tests de M4 y aquí se ve `evento_consumido` = 1); MinIO real (se usó el doble S3); la colección Postman.

## H4.S3.M7 — A MEDIAS

- **Qué anda (con `docker stop aportaya-kyc`, estado `exited`):** login participante 200 y operador 200; step-up `ADMIN`
  desafío 201 + verificación 200; carga y estado del expediente → 503 sin traza ni 500; alta CU-01 → `422 AP-CU01-13` y
  **ninguna cuenta queda sin documento**; con kyc de vuelta, Kong vuelve a rutear a los 36,2 s (healthcheck activo).
- **Qué no anda:** el 503 trae el cuerpo de Kong (`{"message":"failure to get a peer from the ring-balancer"}`), no el
  contrato de errores `{codigo, mensaje, detalle, trazaId}`.
- **Qué falta exactamente:** decidir el error del borde cuando un upstream no tiene réplicas sanas (es de todo Kong, no de
  kyc; ADR-060 no lo define) y aplicarlo en `generar_gateway.py`. `DECISION_REQUIRED` → Pablo / dueño de ADR-060.
- **Dónde quedó:** `evidencia/H4.S3.M7-caida.py`.

## Guion para la Mac (o para re-correr)

```bash
git checkout claude/kong-f-m5m7
docker compose -f despliegue/compose/base.yml --profile base up -d --wait postgres   # base para generar jOOQ (5433)
APORTAYA_S3=minio APORTAYA_PG_PORT=5434 bash docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H4.S3.M6-stack.sh
export CICLO_SECRETOS=/tmp/kyc_m6/secretos CICLO_PYLIB=/tmp/kyc_m6/pylib
python3 docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H4.S3.M6-recorrido.py --evidencia /tmp/kyc_m6/evid; echo exit=$?
python3 docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H4.S3.M7-caida.py --evidencia /tmp/kyc_m6/evid; echo exit=$?
bash docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H4.S3.M6-stack.sh --bajar
```

## Desvíos y decisiones

- Docker no corría en la nube: se levantó `dockerd`; Docker Hub dio 429 y se usó `mirror.gcr.io` como mirror.
- `scripts/ciclo_central_stack.sh` es anterior a Kong (construye `plataforma/gateway`, que ya no existe) y no lista kyc:
  no se tocó; se escribió un guion propio y mínimo en `evidencia/`.
- Se reusan los ayudantes de `scripts/ciclo_central_recorrido.py` importándolos (sin copiarlos ni modificarlos).

## Al cerrar el turno

- Quedan corriendo en el contenedor efímero: el stack de M6 (`aportaya-*`), `pg-jooq` y `dockerd`. Se reclaman con el
  contenedor; no hay nada fuera de él. `PLAN.md` y `REPORTE.md` sin tocar.
