# Reporte — EJEC-16 · normalizar los 7 planes malformados de 2026-11-2x (D-02)

> **AVANCE: 9 / 9 — 100 %.** Quedan 0 planes malformados en `docs/trabajo/2026-11-2*`. Ningún estado subió a HECHO; dos planes bajaron: en `gu-f2`, 2 HECHO y 1 EN CURSO pasaron a A MEDIAS, y en `tanda2-l4l6`, 1 HECHO pasó a A MEDIAS.

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec16-planes-malformados` (desde `origin/claude/nice-mayer-29szbv`, sin merge ni PR)
- Peldaño de evidencia: `TESTED` para la forma de los planes (el parser real `plan_lib.parse_plan` los lee sin razones de malformación). No aplica `VERIFIED`: es un cambio de documentación sin comportamiento en runtime.
- Origen: fila H1.S2.M2 (D-02) de [../2026-12-01-mvp-ciclo-central/PLAN.md](../2026-12-01-mvp-ciclo-central/PLAN.md), donde los 7 planes viejos sin tabla figuraban como deuda declarada. Esa carpeta no se tocó: actualizar su fila le corresponde a quien la coordina.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `2026-11-25-revocacion-kafka`: viñetas pasadas a la tabla de la regla 20. Quedan 3 HECHO, respaldados por `evidencia/gradle.txt` (46 pruebas, 0 fallos) y por el commit `ebfa22c67` (runbook `despliegue/TEST.md`). | `plan_status.py --path … --json` | PASS: `3 {HECHO: 3} malformado= False []` |
| H1.S1.M2 | `2026-11-26-gu-f2`: los IDs `F2.M1..M3` pasan a `H1.S1.M1..M3`. Las 3 microtareas quedan en A MEDIAS porque el trabajo no tiene REPORTE.md. | ídem | PASS: `3 {A MEDIAS: 3} malformado= False []` |
| H1.S1.M3 | `2026-11-21-tanda2-l1`: 20 microtareas renumeradas, sin cambios de estado. | ídem | PASS: `20 {TODO: 3, HECHO: 12, A MEDIAS: 4, DESCARTADO: 1}`. Coincide con su REPORTE (12 / 20). |
| H1.S1.M4 | `2026-11-21-tanda2-l2`: 22 microtareas renumeradas, sin cambios de estado. | ídem | PASS: `22 {TODO: 3, HECHO: 12, A MEDIAS: 7}`. Coincide con su REPORTE (12 / 22). |
| H1.S1.M5 | `2026-11-21-tanda2-l3l5`: 29 microtareas renumeradas, sin cambios de estado. Las columnas de CA y DoD faltantes se marcaron como «no declarado». | ídem | PASS: `29 {TODO: 13, HECHO: 11, A MEDIAS: 5}`. Coincide con su REPORTE (11 / 29). |
| H1.S1.M6 | `2026-11-21-tanda2-l4l6`: 30 microtareas. El texto «CA: … DoD: …» se separó en columnas y la fila `TOK.M1` duplicada pasó a una nota. `F2.L2-pedido` bajó de HECHO a A MEDIAS. | ídem | PASS: `30 {TODO: 12, HECHO: 15, A MEDIAS: 3}` |
| H1.S1.M7 | `2026-11-21-plan-correcciones`: 70 microtareas. Las filas `DECISION_REQUIRED` pasan a `BLOQUEADO`, con el marcador en la nota. | ídem | PASS: `70 {TODO: 63, BLOQUEADO: 7}` |
| H1.S2.M1 | Verificación global antes y después | `python3 .claude/hooks/plan_status.py --json` | PASS: `malformados 2026-11-2x DESPUES: 0 []` · `evidencia/plan_status-antes-despues.txt` |
| H1.S2.M2 | Este reporte | Lectura de secciones con `plan_lib.secciones_faltantes` | PASS: `[]` (ver Evidencia) |

## A medias

Ninguna en este trabajo.

Los planes normalizados sí conservan microtareas A MEDIAS que ya tenían. Ese es su estado real y no se tocó, salvo las bajadas declaradas abajo.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| Actualizar la fila H1.S2.M2 (D-02) de `2026-12-01-mvp-ciclo-central/PLAN.md` | TODO (fuera de alcance de EJEC-16 por instrucción) | La sesión orquestadora del MVP, con este reporte como evidencia |
| Los 25 planes malformados fuera de 2026-11-2x (24 de 2026-10, más `2026-12-01-ejec6-rls-otros-servicios`) | TODO (fuera de alcance) | Otro lote del mismo tipo. Lista en `evidencia/plan_status-antes-despues.txt` |

## Evidencia

- `evidencia/plan_status-antes-despues.txt`: comparación por plan de 2026-11-2x, más la lista global de planes malformados antes y después.

```text
$ python3 .claude/hooks/plan_status.py --json   (2026-12-02, después de normalizar; filtrado a 2026-11-2*)
docs/trabajo/2026-11-21-plan-correcciones/PLAN.md | ANTES 0/True | 70 0 0.0 {'TODO': 63, 'BLOQUEADO': 7} False []
docs/trabajo/2026-11-21-tanda2-l1/PLAN.md        | ANTES 0/True | 20 12 60.0 {'TODO': 3, 'HECHO': 12, 'A MEDIAS': 4, 'DESCARTADO': 1} False []
docs/trabajo/2026-11-21-tanda2-l2/PLAN.md        | ANTES 0/True | 22 12 54.5 {'TODO': 3, 'HECHO': 12, 'A MEDIAS': 7} False []
docs/trabajo/2026-11-21-tanda2-l3l5/PLAN.md      | ANTES 0/True | 29 11 37.9 {'TODO': 13, 'HECHO': 11, 'A MEDIAS': 5} False []
docs/trabajo/2026-11-21-tanda2-l4l6/PLAN.md      | ANTES 0/True | 30 15 50.0 {'TODO': 12, 'HECHO': 15, 'A MEDIAS': 3} False []
docs/trabajo/2026-11-25-revocacion-kafka/PLAN.md | ANTES 0/True | 3 3 100.0 {'HECHO': 3} False []
docs/trabajo/2026-11-26-gu-f2/PLAN.md            | ANTES 0/True | 3 0 0.0 {'A MEDIAS': 3} False []
malformados 2026-11-2x DESPUES: 0 []
malformados globales: ANTES 32 · DESPUES 25
global DESPUES: {"total": 2487, "hechas": 1966, "porcentaje": 79.1}

$ python3 .claude/hooks/plan_status.py --self-test
plan_status self-test: 31 PASS, 0 FAIL
```

En los 7 planes, la razón de malformación de ANTES era la misma: «el plan no declara ninguna microtarea (regla 20: las tres capas son obligatorias)».

## No cubierto

- No se volvió a verificar ninguna microtarea de los planes viejos. Los HECHO conservados se apoyan en la evidencia que su REPORTE ya citaba. Esta sesión solo comprobó que esa cita existe y que los archivos de `evidencia/` nombrados están en disco.
- Los self-tests de `blocker_gate.py`, `report_gate.py` y `plan_gate.py` no se usaron como evidencia porque este trabajo no modificó los hooks. El de `blocker_gate.py` no terminó en 120 s dentro del lote y se detuvo; no se investigó por qué (queda anotado, fuera de alcance).
- No hay revisión visual del markdown renderizado. Las tablas tienen el mismo número de celdas en cada fila; eso se comprobó con el parser, no en un visor.

## Desvíos del plan

- El encargo nombraba como origen «los 7 planes viejos sin tabla». Cinco de ellos sí tenían tablas, pero el parser no las reconocía, por los IDs no estándar (`L1.M00`, `F1.L1.M03`, `T2.M0`…) o por filas de 3 o 4 columnas. La normalización fue la misma: IDs `H<n>.S<n>.M<n>`, con el ID original entre paréntesis al inicio de la microtarea.
- Se agregó la columna «Nota de normalización». Motivo: `plan_lib._estado_de` toma el primer estado que aparece en la celda, así que un texto como «A MEDIAS — original «EN CURSO»» se leía como EN CURSO. La primera versión de `gu-f2` dio `{'EN CURSO': 1, 'HECHO': 2}`, se corrigió antes del commit y quedó en `{A MEDIAS: 3}`.
- El `git switch` del encargo falló porque el checkout principal tenía `gradlew.bat` modificado por los fines de línea (`eol=crlf` en `.gitattributes`). Se trabajó en un worktree (`.wt-ejec16`) y no se descartó nada. Esa diferencia queda guardada en el stash `ejec16: gradlew.bat CRLF ajeno`.

## Riesgos residuales

- La renumeración cambia los IDs que cuenta el parser. Las referencias cruzadas entre planes y reportes usan los IDs viejos (por ejemplo, «F3.S8.M2» o «L2.S1.M1»), y esos siguen visibles entre paréntesis. Una búsqueda por ID viejo los encuentra, pero ya no en la primera celda.
- Tres filas agrupan varios IDs del anexo («F1.L2.M01, M06, M08, M11–M14», «Resto (M04, M08–M11, …)», «F1.L6.M05 a M11»). Se conservaron como una microtarea cada una para no alterar los conteos de los REPORTE, así que el total real de trabajo pendiente es mayor que el que muestra el parser.
- `tanda2-l4l6/REPORTE.md` declaraba «AVANCE: 9 / 10». Ese número contaba solo las microtareas abiertas en esa sesión; el plan completo normalizado da 15 / 30. Ese REPORTE no se editó porque está fuera de alcance.

## Decisiones y ambigüedades

| ID | Decisión | Supuesto | A quién confirmar |
|---|---|---|---|
| AMB-E16-1 | `gu-f2` sin REPORTE.md: F2.M2 («HECHO en local») y F2.M3 («HECHO con salvedad»: 4 de 30 capturas miradas, backend simulado) pasan a A MEDIAS. F2.M1 pasa de EN CURSO a A MEDIAS (CI pendiente, sin salida). | La regla del encargo pide evidencia de cierre en el REPORTE. Sin REPORTE no hay HECHO. | Pablo / quien retome el lote F2 |
| AMB-E16-2 | `tanda2-l4l6` `F2.L2-pedido`: baja de HECHO a A MEDIAS. `evidencia/f2-retiro-subasta-app-y-mock.txt` existe y muestra vitest 381 passed, pero el REPORTE solo nombra el PR #460 y no registra el cierre. | Se aplicó la regla estricta del encargo. Si se confirma, se puede subir agregándolo al «Completado» de ese REPORTE. | Coordinación L4L6 |
| AMB-E16-3 | `tanda2-l4l6` BLQ.M1–M5 y `L1-pedido-bloqueos` siguen en HECHO: su REPORTE los declara cerrados (línea 60 y tabla de Pendiente con estado HECHO) y `evidencia/bloqueos-backoffice.txt` existe. BLQ.M1–M4 se probaron contra un servidor simulado. | La declaración en el REPORTE, más el archivo de evidencia, cuentan como evidencia de cierre. | Coordinación L4L6 |
| AMB-E16-4 | `plan-correcciones`: `DECISION_REQUIRED` no es uno de los seis estados. Esas filas se mapean a `BLOQUEADO`, con el marcador en la nota, que es la forma que acepta `blocker_gate.py`. | Es equivalente a la semántica de la regla 65. | Pablo |
| AMB-E16-5 | `plan-correcciones` queda en 0 / 70 HECHO aunque muchas de sus microtareas avanzaron en los planes de las tandas. | Este plan maestro no tiene REPORTE propio: su avance vive en los planes de las tandas. Marcar HECHO acá sería duplicar la verdad. | Pablo |
