# Entregas — Lote F, H4.S3.M5–M7 (EJEC-F6, nube)

> **AVANCE: 1 / 3 — 33,3 %** de este tramo (H4.S3.M5, M6, M7). M5 HECHO (TESTED). M6 EN CURSO.

- Fecha: 2026-12-04 · Sesión: EJEC-F6 (nube, contenedor efímero) · Rama: `claude/kong-f-m5m7` desde
  `origin/claude/kong-f-separacion` · PR draft con base `claude/kong-f-separacion`.
- No se tocó `PLAN.md` ni `REPORTE.md`. CA y DoD: filas H4.S3.M5–M7 del `PLAN.md`.

| ID | Microtarea | Estado | DoD (comando) | Evidencia | Peldaño |
|---|---|---|---|---|---|
| H4.S3.M5 | Autorización negativa + auditoría de lectura (90.2.7) | HECHO | `./gradlew :servicios:kyc:integrationTest --tests '*AutorizacionNegativaTest'` → 9/9 PASS, exit 0; regresión kyc check+integration+contract exit 0 (23/92/52/9/2, 0 fallas) | `evidencia/H4.S3.M5.txt` | TESTED |
| H4.S3.M6 | Alta CU-01 de punta a punta vía Kong | EN CURSO | colección Postman o e2e contra el stack real | `evidencia/H4.S3.M6.txt` | UNKNOWN |
| H4.S3.M7 | Caída de `kyc` | TODO | salidas con el contenedor apagado (`docker stop`) | `evidencia/H4.S3.M7.txt` | UNKNOWN |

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
