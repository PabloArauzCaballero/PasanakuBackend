> **AVANCE: 3 / 3 — 100,0 %.** (microtareas HECHO / total de este plan; las filas de iPhone, TEST y 97.5.4 de otros planes siguen abiertas, ver Pendiente)

# Reporte — dec7-movil

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec7-movil-20261210` (desde `origin/pablo/tren2-20261210`, con `origin/dev` mergeado)
- Peldaño de evidencia alcanzado: `TESTED` para la regresión de backend (`verificar` completo); campaña local: `VERIFIED_FUNCTIONAL_ONLY`-equivalente a nivel API (sin UI). Sin cambios de código de producto.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Regresión completa del monorepo | `./gradlew verificar` | PASS — `BUILD SUCCESSFUL in 20m 24s`, 363 tareas; `evidencia/H8S1M1-verificar-completo.txt` |
| H1.S2.M1 | Campaña local contra el stack de esta rama | `campania_todo.py` vía proxy por prefijo | PASS — 0 respuestas 5xx; 4xx clasificados: `evidencia/H1S2M1-clasificacion.md`, `evidencia/H1S2M1-campania-base.txt` |
| H1.S3.M1 | Estados reflejados: campaña H5.S6.M1 y H6.S8.M1, dec6 H1.S3.M1 y recarga H8.S1.M1 pasan a HECHO | `plan_status.py --path` | campaña 92/117, dec6 6/6, dec7 3/3, recarga 33/55 |

Gates antes del PR: `verificar_criterios.py` exit 0; `verificar_matriz_negativa.py` exit 0 (conflicto de merge en `matriz-negativa*.{md,json}` resuelto tomando `dev` y regenerando con `--escribir`); `catalogo_de_datos.py --escribir` sin diff; `generar_ddl/semillas/compose/catalogo_operaciones/gateway/k8s/postman` sin diff; `spotlessApply` + `testBarrido` BUILD SUCCESSFUL (UP-TO-DATE tras el merge, porque `verificar` ya había corrido sobre el mismo árbol de código).

## A medias
ninguna propia. Heredadas, sin cambio (cada una con su causa en su plan):
- recarga H7.S2.M3 (A MEDIAS): `patrol test` exige emulador/dispositivo; el recorrido contra el doble está demostrado en los tres niveles.
- recarga H7.S2.M4 (A MEDIAS): recorrido en TEST con capturas de la app (acción sobre TEST/dispositivo).
- dec2-recorridos H2.S4.M1 (A MEDIAS): sigue pendiente la revisión fila por fila del resto de planes; las dos de campaña quedaron cerradas aquí; las demás exigen Flutter SDK/teléfono/AVD o decisión de contenido.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| testflight-ios H1.S3.M1, H1.S6.M3, H1.S8.M4 | A MEDIAS | iPhone de Pablo |
| face-id-ios H1.S1.M4 | TODO | iPhone de Pablo |
| recarga H4.S3.M3 | BLOQUEADO | parámetro financiero sin fuente (97.5.4) |
| recarga H7.S2.M3 / M4 | A MEDIAS | emulador o iPhone + TEST |

## Evidencia
- `evidencia/H8S1M1-verificar-completo.txt` (el primer intento falló por ENVIRONMENT: jOOQ necesitaba el Postgres sembrado en 5433; se levantó con `despliegue/compose/base.yml` + `sql/aplicar.sql` + semillas y se repitió).
- `evidencia/H1S2M1-levantar.txt`, `H1S2M1-campania-base.txt`, `H1S2M1-clasificacion.md`.

## No cubierto
- Los guiones `h2_*`/`h3_*` no se reescribieron al contrato vigente (D25/D28): sus 4xx (rutas retiradas, logins de operador sin TOTP, `cobrarAporte` 410) están clasificados como TEST_BUG/esperado, no corregidos.
- Sin gateway real (proxy por prefijo, sustituto declarado); sin UI ni app.
- `generar_boveda.py` produce un diff masivo en `docs/Modelos` sobre esta base; no se aplicó ni investigó (fuera de alcance); `generar_errores.py` exige un argumento de salida y no se corrió.
- `verificarProduccion` completo (escáneres, BOM) no se corrió.

## Desvíos del plan
Ninguno.

## Riesgos residuales
Sin Flutter SDK, iPhone ni emulador en el contenedor: las filas de app siguen dependiendo de Pablo.

## Decisiones y ambigüedades
Supuesto tomado, a confirmar con Pablo: los 4xx de la campaña por rutas ausentes en los OpenAPI vigentes se consideran guion viejo y no defecto de producto (verificado con `grep` sobre `servicios/*/openapi`).
