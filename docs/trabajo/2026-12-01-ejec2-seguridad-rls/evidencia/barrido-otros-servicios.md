# B-04 — los demás servicios (anotado, NO tocado)

Fecha 2026-12-01. Alcance de esta sesión: solo se corrige identidad. Lo de abajo se anota con evidencia para que lo tome
la sesión dueña de cada servicio. Base: PostgreSQL 16 con `sql/aplicar.sql` de `dev` da44e755.

## 1. Tablas con RLS forzada por esquema

```text
$ psql -Atc "select n.nspname, count(*) from pg_class c join pg_namespace n on n.oid=c.relnamespace
             where c.relkind='r' and c.relrowsecurity group by 1 order by 1"
auditoria|7 cumplimiento|21 entregas|1 garantia|8 grupos|3 identidad|25 inversiones|7 notificaciones|4
nucleo_financiero|16 organizador|2 publicidad|2 tarifas|5 transparencia|5
```

Ningún servicio fuera de identidad corrió su suite con el rol real en esta sesión: el modo barrido
(`TransaccionesDePrueba`) vive solo en las pruebas de identidad. **No cubierto**: los caminos con RLS de los otros 12
esquemas no se ejercitaron con su rol.

## 2. Consumo de evidencia step-up (el defecto de #555/#556)

```text
$ grep -rln "StepUp|stepUp|step_up" servicios/*/src/main --include=*.java | grep -v servicios/identidad/
servicios/nucleo-financiero/.../infraestructura/SegundoFactorLocal.java
servicios/nucleo-financiero/.../infraestructura/SegundoFactorStepUp.java
```

`nucleo_financiero.evidencia_mfa_consumida` tiene RLS forzada (`relrowsecurity=t, relforcerowsecurity=t`), pero el
consumo se hace dentro de `datos.conContexto(ContextoSesion.deSistema(...))` en
`servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/aplicacion/ConsumoDeEvidenciaMfa.java:33-37`.
Por lectura de código no repite el defecto. **No ejercitado** con `svc_nucleo_financiero`.

## 3. `DELETE` en código contra tablas donde el rol del servicio NO tiene DELETE

Script: `deletes.py` (busca `deleteFrom(...)` y `DELETE FROM esquema.tabla` en `src/main` de cada servicio y consulta
`has_table_privilege(rol,tabla,'DELETE')`), completado con grep de `deleteFrom(DSL.table(...))`. Reproducción con cada
rol real en `b04-delete-sin-grant.txt` (`permission denied for table …`).

| Servicio | Código | Tabla | ¿Qué rompe? (por lectura, sin ejercitar) | Estado |
|---|---|---|---|---|
| identidad | `infraestructura/RolesPersonalizadosRepositorio.java:143` (`quitarPermisos`, llamado por `CambiosDeRoles.aplicarEdicion:46`) | `identidad.rol_permiso` | CU-135 editar un rol personalizado **quitándole** permisos | **DECISION_REQUIRED** — ver abajo |
| notificaciones | `infraestructura/EnvioRepositorio.java:150` y `:168` | `notificaciones.cola_envio`, `notificaciones.envio_notificacion` | lo que llame a esos dos métodos | anotado |
| cumplimiento | `infraestructura/DeclaracionPepRepositorio.java:47` | `cumplimiento.beneficiario_final` | reemplazo de beneficiarios finales de una declaración PEP | anotado |
| transparencia | `infraestructura/ReputacionRepositorio.java:192` y `:198` | `transparencia.componente_score`, `transparencia.puntaje_reputacion` | recálculo de reputación | anotado |

### Por qué identidad `rol_permiso` no se corrige acá

`identidad.rol_permiso` es una tabla de enlace pura (`rol_id`, `permiso_id`, PK compuesta, sin columna de vigencia):
no hay forma de "quitar" un permiso sin `DELETE`. Las dos salidas cambian el esquema, que se genera desde
`scripts/generar_ddl.py` (`sql/00_base/03_permisos.sql:1-2`, "no editar a mano") y está fuera del alcance de esta
sesión:

1. Conceder `DELETE` sobre `identidad.rol_permiso` a `svc_identidad` (como ya se hace con `borrador_onboarding` en
   `sql/15_infra/borradores.sql:51`), perdiendo el histórico de qué permisos tuvo un rol.
2. Modelar la vigencia del permiso en el rol (columna `retirado_en` + filtro en las lecturas), coherente con la
   regla de no borrar.

Es una decisión de modelo de permisos: `DECISION_REQUIRED`, a confirmar con Pablo (dueño de GU/CU-135).
