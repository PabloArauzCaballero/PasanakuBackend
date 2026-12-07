# Plan — Backfill de permiso.nivel_riesgo/exige_motivo en la semilla + asercion CORS de humo-kong

- Fecha: 2026-12-07 · Repos afectados: PasanakuBackend (scripts/generar_semillas.py, infra/seeders/minimos/10, sql/60_semillas generado, scripts/generar_gateway.py, postman/kong generado) · Predecesor: ninguno
- Resultado observable: sobre una base cuyo `identidad.permiso` tiene filas con `nivel_riesgo` NULL (como las deja `despliegue/aplicar-esquema.sh expandir_columnas()`), correr la semilla minima las completa desde el catalogo; `GET /api/v1/permisos` deja de dar 500 AP-INT-01. Y la asercion CORS de humo-kong compara contra el Origin realmente enviado.
- Kill-test: aplicar el esquema con columna nullable + filas NULL, correr la semilla: si queda algun NULL, o la segunda corrida cambia filas, o se pisa una fila ya completa, no esta hecho.

## Hechos (con ruta)
- `sql/60_semillas/10-roles-y-permisos.sql` es GENERADO desde `infra/seeders/minimos/10-roles-y-permisos.json` por `scripts/generar_semillas.py` (cabecera del SQL). Hoy `permiso` usa `ON CONFLICT (codigo) DO NOTHING` (linea 131).
- El generador ya soporta `actualizar` (DO UPDATE ... WHERE IS DISTINCT FROM) en `bloque_sql()`, pero PISA filas completas con otro valor: no sirve para "completar solo lo que falta".
- `sql/10_tablas/01_identidad_usuarios/permiso.sql`: `nivel_riesgo NOT NULL` con CHECK; en TEST quedo nullable por `expandir_columnas()`.
- CI: `.github/workflows/ci.yml` paso 5 (`generar_ddl.py` sin diff en `sql/`), paso 8 (`generar_semillas.py` + `sembrar.sql` DOS veces) y paso de gateway (`generar_gateway.py`).
- `postman/kong/humo-kong.postman_collection.json` es generado por `scripts/generar_gateway.py`; la unica asercion con `collectionVariables.get('origen_permitido')` esta en el item CORS preflight (linea 260). El resto de variables (`base_url`, `token`) se usan via `{{...}}` o con guarda environment||collection.

## Alcance
- IN: extension minima del generador (clave opcional `completar`), JSON 10 (bloque permiso), regeneracion del SQL, correccion de la asercion en `generar_gateway.py` + regeneracion de la coleccion.
- OUT: otros catalogos (si sufren lo mismo, solo se anota en el REPORTE), la base de TEST, `aplicar-esquema.sh`, entidades/servicios.
- Ambiguedades: ninguna bloqueante. Supuesto: la guarda es `nivel_riesgo IS NULL` (exige_motivo es NOT NULL DEFAULT false, no sirve de guarda).

## H1 — La semilla completa permisos con nivel_riesgo NULL
**CA:** Dado `permiso` con filas NULL en nivel_riesgo, cuando corre la semilla minima, entonces nivel_riesgo y exige_motivo salen del catalogo, la segunda corrida no cambia nada y una fila ya completa con otro valor no se pisa.
**DoD:** salidas en `evidencia/`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Generador: clave `completar` {si_nulo, columnas} -> `DO UPDATE SET ... WHERE tabla.si_nulo IS NULL` | bloque sin `completar` genera SQL identico al actual | `python3 scripts/generar_semillas.py && git diff --stat` solo muestra 10 tras M2 | HECHO |
| H1.S1.M2 | JSON 10 bloque permiso: `completar` + regenerar SQL | SQL emite el DO UPDATE ... WHERE permiso.nivel_riesgo IS NULL | `grep -n "IS NULL" sql/60_semillas/10-roles-y-permisos.sql` | HECHO |
| H1.S1.M3 | Prueba en Postgres 16 efimero: esquema con columna nullable y 41 NULL; semilla; 2da corrida; fila completa con otro valor | 41/41 completadas, 0 NULL; 2da corrida 0 cambios; fila distinta intacta | `psql` conteos pegados | HECHO |
| H1.S1.M4 | Gates: generar_ddl sin diff, generar_semillas sin diff, base efimera `aplicar.sql` + semillas x2 + verificaciones | exit 0 | salida en evidencia | HECHO |

## H2 — Asercion CORS de humo-kong
**CA:** Dado `--env-var origen_permitido=X`, cuando corre el preflight, entonces la asercion compara contra X.
**DoD:** JSON valido + asercion usa `pm.variables.get`. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | `generar_gateway.py`: `pm.variables.get('origen_permitido')`; regenerar coleccion | diff solo esa linea; sin otras aserciones con el patron | `git diff --stat`; `python3 -m json.tool` | HECHO |
| H2.S1.M2 | Ejecutar la asercion con la semantica de newman si es posible | pasa con env-var distinto del default | newman o simulacion | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigacion |
|---|---|---|
| newman no instalado / stack no levantable | no ejecutar H2.S1.M2 real | validar JSON + declarar BLOQUEADO/no cubierto |
