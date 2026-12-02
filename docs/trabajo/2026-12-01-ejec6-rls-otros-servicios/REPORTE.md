# Reporte — EJEC-6 (B-04b, S1): caminos con RLS de grupos, organizador, cumplimiento y transparencia con el rol real

> **AVANCE: 15 / 17 — 88,2 %.** 2 microtareas BLOQUEADO por decisión de esquema (GRANT DELETE en `sql/`, fuera de alcance): CU-71 no funciona con el rol real, y CU-03 tampoco cuando la persona ya tenía beneficiarios cargados.

- Fecha: 2026-12-01/02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec6-rls-otros-servicios` (desde `dev` da44e755)
- Peldaño de evidencia: `TESTED` (integración con PostgreSQL 16 real vía Testcontainers y `SET LOCAL ROLE svc_<servicio>`,
  más regresión de los 4 módulos). No `VERIFIED`: no se ejercitó por HTTP con el servicio desplegado y un token real.

## Completado

| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| H1.M1 | 31 tablas con RLS forzada en los 4 esquemas, listadas desde la base real | `psql … pg_policy` | PASS — `evidencia/politicas-pg_policy.txt` |
| H1.M2 | Tabla → caminos de código → prueba con rol real → veredicto | — | `evidencia/inventario.md` |
| H2.M1/M2 | grupos: la persona postula (CU-68) y el organizador la admite con `svc_grupos`; la segunda postulación se rechaza porque bajo RLS ve la suya | `integrationTest --tests CU68CicloRolRealTest` | PASS 2/2 — `evidencia/grupos-rol-real.txt` |
| H2.M3/M4 | grupos: 3 firmas conforman (CU-69), sorteo comprometido y revelado (CU-60), un integrante no creador ve los 3 turnos; control negativo: sin contexto `svc_grupos` ve 0 participantes | `--tests CU69CicloRolRealTest` | PASS 3/3 — ídem |
| H2.M5 | organizador: postular, aprobar (BACKOFFICE), consulta de la ficha propia, vía básica + firma + `puedeCrearGrupos` con `svc_organizador` | `--tests CU90CicloRolRealTest` | PASS 2/2 — `evidencia/organizador-rol-real.txt` |
| H2.M6 | transparencia: verificación pública del sorteo (CU-61), eventos de reputación (CU-70), emisión y verificación de certificado (CU-75), foto ajena rechazada | `--tests CUTransparenciaRolRealTest` | PASS 4/4 — `evidencia/transparencia-rol-real.txt` |
| H2.M7 | cumplimiento: aceptar contrato (CU-05), declarar no PEP y PEP con beneficiario (CU-03), declarar por otra persona → rechazo | `--tests CUCumplimientoRolRealTest` | PASS 4/4 — `evidencia/cumplimiento-rol-real.txt` |
| H3.M1 | **CORREGIDO** CU-75: con el rol real la persona no podía emitir su certificado | rojo sin arreglo / verde con arreglo | `evidencia/transparencia-rol-real.txt` |
| H3.M3 | **CORREGIDO** CU-03: INSERT en `declaracion_pep` bajo PARTICIPANTE violaba RLS | rojo / verde | `evidencia/cumplimiento-rol-real-ANTES.txt`, `cumplimiento-rol-real.txt` |
| H3.M4 | **CORREGIDO** CU-03 primera declaración: `permission denied for table beneficiario_final` | rojo / verde | `evidencia/cumplimiento-rol-real.txt` |
| H4.M1 | Propuesta de base de pruebas con rol real por defecto | — | `evidencia/propuesta-base-rol-real.md` |
| H5.M1 | Regresión de los 4 módulos (spotless, unitarias, integración) | `./gradlew --continue …` | PASS — `evidencia/regresion.txt` |
| H5.M2 | Reporte, push y aviso a la orquestadora | `git push` | hecho |

## A medias
Ninguna.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.M2 | BLOQUEADO (DECISION_REQUIRED) | CU-71 (recalcular puntaje) falla siempre con `svc_transparencia`: `permission denied for table componente_score`. Destraba: `GRANT DELETE ON transparencia.componente_score, transparencia.puntaje_reputacion TO svc_transparencia` en el generador (`scripts/generar_ddl.py` → `sql/00_base`), o rediseñar el reemplazo del puntaje sin DELETE. Decide: Pablo / dueño del esquema. Simulado y probado en transacción revertida: `evidencia/grant-delete-faltante.txt` |
| H3.M5 | BLOQUEADO (DECISION_REQUIRED) | CU-03 volver a declarar cuando ya hay beneficiarios: `permission denied for table beneficiario_final`. Mismo arreglo: `GRANT DELETE ON cumplimiento.beneficiario_final TO svc_cumplimiento`, o modelar la vigencia de la foto. |

## Evidencia (salidas literales en `evidencia/`)

```text
## CU-03 ANTES (dev da44e755), svc_cumplimiento
CUCumplimientoRolRealTest > … declara ser PEP nacional (CU-03) … FAILED
        org.postgresql.util.PSQLException: ERROR: new row violates row-level security policy for table "declaracion_pep"
## CU-03 con arreglo de RLS, sin el del DELETE
        org.postgresql.util.PSQLException: ERROR: permission denied for table beneficiario_final
## CU-03 con los dos arreglos
BUILD SUCCESSFUL in 15s   — CUCumplimientoRolRealTest 4/4, CU03Test 13/13

## CU-75 SIN el arreglo (SnapshotRepositorio de dev)
CUTransparenciaRolRealTest > … la persona emite su certificado y un tercero lo verifica FAILED
    bo.aportaya.plataforma.dominio.ErrorDeNegocio: No hay una foto de reputacion de la cual emitir.
## CU-75 CON el arreglo
BUILD SUCCESSFUL in 12s   — CUTransparenciaRolRealTest 4/4

## Regresión
grupos: test 125/0 fallos · integrationTest 342/0 · organizador: 15/0 · 120/0
cumplimiento: 16/0 · 338/0 · transparencia (corrida 2): 27/0 · 151/0 · spotlessCheck verde
```

Índice: `politicas-pg_policy.txt`, `inventario.md`, `grupos-rol-real.txt`, `organizador-rol-real.txt`,
`transparencia-rol-real-ANTES.txt`, `transparencia-rol-real.txt`, `cumplimiento-rol-real-ANTES.txt`,
`cumplimiento-rol-real.txt`, `grant-delete-faltante.txt`, `regresion.txt`, `propuesta-base-rol-real.md`.

## Gate de seguridad (regla 90.6)

| Defecto | Amenaza | Control (archivo:línea) | Test negativo con rol real | Riesgo residual |
|---|---|---|---|---|
| CU-75 | Al leer como sistema, alguien podría firmar un certificado sobre la foto de **otra** persona | `servicios/transparencia/.../infraestructura/SnapshotRepositorio.java:58-72`: `comoSistema` solo alrededor de una consulta con `WHERE id = ? AND usuario_id = ?`; `CU75EmitirCertificado.java:82-87`: titular = sesión (R-SEG-03) | `CUTransparenciaRolRealTest.fotoAjenaConElRolReal`: AP-CU75-01 y 0 certificados | `comoSistema` amplía solo esa lectura; un llamador futuro de `disponiblesDelTitular` con un `usuarioId` que no sea el de la sesión saltearía la RLS (hoy su único llamador es CU-75) |
| CU-03 | Escribir con el rol de sistema dejaría que A declare PEP o beneficiarios **por** B | `servicios/cumplimiento/.../aplicacion/CU03DeclararPep.java:105-118`: la elevación se aplica solo si `entrada.usuarioId == ctx.usuarioId`; si no, se mantiene el contexto de la sesión y decide la política. La web ya exige titularidad (`AdhesionController.soloElPropio:97`) | `CUCumplimientoRolRealTest.declararPorOtraPersonaSeRechazaConElRolReal`: `row-level security policy` y 0 filas de B | Un privilegiado (BACKOFFICE) sigue pudiendo declarar por otro, como antes (política sin cambios) |
| CU-03 DELETE | Saltear el DELETE podría dejar beneficiarios viejos vivos | `DeclaracionPepRepositorio.java:46-60`: el DELETE se omite **solo** cuando `fetchExists` da falso; si hay filas, se intenta y falla por permiso (500) | Cubierto por `declararPepConElRolReal` (1 beneficiario) | Bajo un contexto que no ve las filas (RLS), `fetchExists` da falso y luego el INSERT se rechaza por la misma política: no queda estado parcial |

## No cubierto

- Por HTTP con servicio desplegado y token real: nada (peldaño `TESTED`, no `VERIFIED`).
- Caminos de operador (BACKOFFICE, privilegiado) de cumplimiento (CU-02, 06, 43–56, bandejas), organizador (CU-92/93/95/96),
  transparencia (CU-74), y grupos CU-62/63/64/65 y sustituciones: **no ejercitados con el rol real**. Por análisis, la
  política los admite. Además, una búsqueda estática no encontró DELETE (fuera de los 2 bloqueados) ni UPDATE sobre
  tablas con UPDATE revocado.
- Las llamadas entre servicios con token `SERVICIO_*` (no es privilegiado ni sistema): no se encontró ninguna que, en
  estos 4 servicios, lea o escriba una tabla reservada con ese contexto; no se ejercitó con un token real.
- `grupos.postulacion_emparejamiento`, `cumplimiento.expediente_cliente`, `factor_riesgo_evaluado` y `matriz_riesgo_lft`
  no tienen caminos en `src/main`.
- El caso D2 de `grant-delete-faltante.txt` (con el GRANT, PARTICIPANTE no borra lo ajeno) corrió sobre una tabla vacía:
  es débil como prueba de la política.

## Desvíos del plan

- El plan usa dos capas (H → M) en vez de tres; `plan_status.py` no lo reconoce. Lo cuento a mano: 17 microtareas.
- Los nombres de clase cambiaron respecto del plan (`CU68CicloRolRealTest`, `CU69CicloRolRealTest`,
  `CU90CicloRolRealTest`, `CUTransparenciaRolRealTest`, `CUCumplimientoRolRealTest`), todos dentro del patrón `CU*Test`
  de `integrationTest`.
- CU-75 se arregló primero en `CU75EmitirCertificado` y la regresión mostró 2 rojos en la prueba unitaria
  `CertificadoConDatosDelServidorTest` (dobla `Datos` con un `DSLContext` nulo). Clasificación: TEST_BUG del lugar
  del arreglo. El arreglo pasó a `SnapshotRepositorio`, mismo patrón que `grupos/ConsultasRepositorio.usuarioDelAlias:39`.
  La prueba unitaria no se tocó.
- jOOQ genera contra una base viva: se usó `BD_URL_ADMIN` apuntando a un PostgreSQL 16 local con `sql/aplicar.sql`.
- `spotlessApply` solo sobre archivos de la rama.

## Riesgos residuales

- **CU-71 no funciona en producción con el rol real**, ni la primera vez (el DELETE falla por permiso aunque no haya
  filas). Impacto: no se recalcula ningún puntaje de reputación.
- **CU-03**: volver a declarar con beneficiarios previos responde 500.
- El resto de las pruebas de estos 4 módulos sigue corriendo como dueño de la base: un camino nuevo puede repetir el
  defecto. Ver la propuesta.

## Decisiones y ambigüedades

- Escribir la declaración PEP propia con rol de sistema: la política dice que solo el sistema o un privilegiado
  escribe `declaracion_pep`, y el comentario de `sql/40_reglas` dice que lo que cumplimiento sabe de una persona no lo
  edita ella. Supuesto: el sistema registra la declaración que la persona hace (mismo criterio que
  `solicitud_ingreso`). Confirmar con Pablo / cumplimiento.
- No se inventó un código de error de titularidad para CU-03 (no existe en el contrato): la titularidad la exige la
  web y, por debajo, la política de fila.
- GRANT DELETE vs. rediseño sin DELETE: queda para el dueño del esquema.
