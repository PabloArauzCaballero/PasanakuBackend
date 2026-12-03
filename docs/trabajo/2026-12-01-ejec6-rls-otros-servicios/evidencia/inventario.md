# Inventario — tablas con RLS de grupos, organizador, cumplimiento y transparencia

> Veredictos con el peldaño `TESTED`: «OK» y «CORREGIDO» significan que los tests dirigidos con el rol real pasan, no que el camino esté verificado por HTTP.

Fuente de las tablas: `pg_policy` sobre PostgreSQL 16 con `sql/aplicar.sql` de `dev` (da44e755), salida literal en
[`politicas-pg_policy.txt`](./politicas-pg_policy.txt). Las 31 políticas son `FOR ALL TO rol_aplicacion` (los cuatro
`svc_*` son miembros, `sql/00_base/02_esquemas.sql`), con RLS **forzada**.

Fuente de los caminos: búsqueda en `servicios/<s>/src/main` del nombre de la tabla (SQL de texto y jOOQ generado).

Cómo leer la condición de la política:
- **titular**: `usuario_id = app.usuario_id` OR privilegiado (`app.rol` ∈ BACKOFFICE, CUMPLIMIENTO, AUDITOR) OR sistema.
- **lectura titular**: el titular LEE su fila; escribir exige privilegiado o sistema (`WITH CHECK`).
- **reservada**: solo privilegiado o sistema (`fn_seg_rol_privilegiado() OR fn_seg_es_sistema()`); las 3 `_reservado`
  solo privilegiado.

El valor de `app.rol` sale del token: `PARTICIPANTE` para personas, `BACKOFFICE` para todo operador
(`servicios/identidad/.../web/SesionesController.java:55`), `SERVICIO_*` para cuentas de servicio.

Veredicto: **OK** = ejercitado con el rol real y pasa · **CORREGIDO** = fallaba con el rol real, corregido en esta
rama · **FALLA** = falla con el rol real y el arreglo está fuera de alcance · **SIN EJERCITAR** = no se corrió con el rol
real (se indica por qué el riesgo es bajo o alto).

## grupos (`svc_grupos`)

| Tabla | Política | Caminos que la tocan (sesión) | Prueba con rol real | Veredicto |
|---|---|---|---|---|
| `participante` | titular + creador del grupo; escritura sistema/privilegiado | CU-20 crear (PARTICIPANTE), CU-68 decidir (PARTICIPANTE → `sistema` interno), CU-69 invitar/aceptar/firmar/iniciar, CU-60 sortear, detalle del grupo (`deSistema`), CU-62/63/64/65, sustitución | `CU20Test`, `CU68AdmisionTest`, `CU69RolRealTest`, `CU69IniciarGrupoConcurrenciaTest` (previas) + **`CU68CicloRolRealTest`, `CU69CicloRolRealTest`** (nuevas) | OK en firma, conformación, sorteo, detalle, postular, admitir. CU-62/63/64/65 SIN EJERCITAR |
| `solicitud_ingreso` | lectura titular + organizador ACTIVO del grupo | CU-68 postular (escribe con `comoSistema`, `EmparejamientoRepositorio:110`), `yaPostulo`, decisión, bandeja | **`CU68CicloRolRealTest`** (postular, decidir, segunda postulación) | OK |
| `postulacion_emparejamiento` | reservada | ningún camino de `src/main` (solo fixtura de pruebas) | — | N/A |

## organizador (`svc_organizador`)

| Tabla | Política | Caminos | Prueba con rol real | Veredicto |
|---|---|---|---|---|
| `solicitud_organizador` | titular | CU-90 postular (PARTICIPANTE), resolver (BACKOFFICE), bandeja | `CU90RevisionYBandejaTest.rolRealDelServicio` (previa, rechazar) + **`CU90CicloRolRealTest`** (postular, aprobar) | OK |
| `organizador` | lectura titular | CU-90 aprobar (BACKOFFICE), vía básica (`comoSistema`, `CU90HabilitacionBasica:122/203`), `ConsultarHabilitacion` (PARTICIPANTE), CU-91..96 (BACKOFFICE) | **`CU90CicloRolRealTest`** (aprobar, consulta propia, vía básica + firma + `puedeCrearGrupos`) | OK. CU-92/93/95/96 SIN EJERCITAR (BACKOFFICE = privilegiado) |

## transparencia (`svc_transparencia`)

| Tabla | Política | Caminos | Prueba con rol real | Veredicto |
|---|---|---|---|---|
| `snapshot_reputacion` | reservada | CU-71 `tomarSnapshot` (BACKOFFICE), **CU-75 emitir (PARTICIPANTE)** | **`CUTransparenciaRolRealTest`** | **CORREGIDO** (CU-75: la persona no podía emitir su certificado; `SnapshotRepositorio.disponiblesDelTitular`) |
| `certificado_reputacion` | titular | CU-75 emitir/revocar (PARTICIPANTE), verificar público (`deSistema`) | **`CUTransparenciaRolRealTest`** (emitir, verificar, foto ajena) | OK |
| `evento_reputacion` | reservada | CU-70 registrar/compensar (BACKOFFICE) | **`CUTransparenciaRolRealTest`** | OK |
| `puntaje_reputacion` | reservada | CU-71 recalcular (BACKOFFICE: **DELETE**), `ConsultarPuntaje` (`comoSistema`, :89), perfil en grupo (`deSistema`) | reproducción SQL | **FALLA**: `permission denied for table componente_score` (sin GRANT DELETE, ver `grant-delete-faltante.txt`) |
| `insignia_otorgada` | titular | CU-74 evaluar/revocar (BACKOFFICE), perfil en grupo | — | SIN EJERCITAR (BACKOFFICE = privilegiado) |
| (sin RLS) `verificacion_publica`, `incidente_operativo` | — | CU-61 verificación pública del sorteo (`deSistema`) | **`CUTransparenciaRolRealTest`** | OK (GRANT de INSERT verificado de hecho) |

## cumplimiento (`svc_cumplimiento`)

| Tabla | Política | Caminos | Prueba con rol real | Veredicto |
|---|---|---|---|---|
| `declaracion_pep` | reservada | **CU-03 declarar (PARTICIPANTE)**, R-UIF-10 | **`CUCumplimientoRolRealTest`** | **CORREGIDO** (42501 → la declaración propia se escribe con `comoSistema`) |
| `beneficiario_final` | reservada | CU-03 (DELETE + INSERT) | **`CUCumplimientoRolRealTest`** | **CORREGIDO** la primera declaración; **FALLA** volver a declarar con beneficiarios previos (sin GRANT DELETE) |
| `calificacion_riesgo_cliente` | reservada | CU-03 (recalificación monotónica, REV-6 R6-01), CU-06, CU-02 | **`CUCumplimientoRolRealTest`** (CU-03, ATQ-8, sube BAJO→ALTO) | tests dirigidos pasan; la autodeclaración no baja la calificación vigente |
| `debida_diligencia` | reservada | CU-03, CU-02 (ANALISTA → BACKOFFICE) | **`CUCumplimientoRolRealTest`** (CU-03 PEP) | OK tras el arreglo |
| `aceptacion_contrato` | titular | CU-05 aceptar (PARTICIPANTE) | **`CUCumplimientoRolRealTest`** | OK |
| `reclamo_cliente` | titular | CU-52/53 (BACKOFFICE), bandeja, efecto del reclamo (operador; organizador lo consulta con el token del operador) | — | SIN EJERCITAR (BACKOFFICE) |
| `declaracion_origen_fondos`, `registro_operacion_relevante` | titular / reservada | CU-41, CU-42 (sin ruta HTTP ni consumidor en `src/main`: solo pruebas); CU-43 remitir (operador, `AccionesDeCumplimiento` → BACKOFFICE) | — | SIN EJERCITAR (CU-43: BACKOFFICE = privilegiado) |
| `alerta_monitoreo_lft`, `caso_investigacion_lft`, `regla_monitoreo_lft`, `requerimiento_autoridad`, `oficial_cumplimiento`, `capacitacion_cumplimiento`, `designacion_regulatoria`, `desvio_perfil`, `revision_periodica_kyc`, `perfil_transaccional` | reservada | CU-06, CU-44, CU-45, CU-48, CU-49, CU-55, bandejas y tablero (BACKOFFICE), trabajos (`deSistema`) | — | SIN EJERCITAR (BACKOFFICE / sistema pasan la política; ningún DELETE ni UPDATE revocado en el código, búsqueda estática) |
| `expediente_cliente`, `factor_riesgo_evaluado`, `matriz_riesgo_lft` | reservada | ningún camino de `src/main` | — | N/A |

## Otras búsquedas estáticas (no ejercitadas)

- **DELETE**: los únicos `deleteFrom` del código de los 4 servicios son `DeclaracionPepRepositorio:47` y
  `ReputacionRepositorio:192/198`. Ninguno de los `svc_*` tiene DELETE en ninguna tabla de su esquema.
- **UPDATE sobre tablas con UPDATE revocado** (`sql/00_base/03_permisos.sql`: `alta_grupo`, `decision_ingreso`,
  `snapshot_sorteo`, `sustitucion_administrador`, `decision_habilitacion`, `evento_reputacion`, `registro_sellado`,
  `acta_comite`, `evento_riesgo_operativo`, `registro_operacion_relevante`): ninguna coincidencia en el código.
- **Clases con acceso a datos y sin `conContexto`/`comoSistema`**: `PrecondicionesDePostulacion`, `ReglamentoAlIniciar`,
  `PublicacionDeTurnos`, `LecturasDelDetalle`, `BitacoraDeHabilitacion` reciben el `DSLContext` de un llamador que ya
  fijó el contexto. `IndicadoresDeTurnos`/`IndicadoresComerciales` no tienen llamador en `src/main` de grupos.
