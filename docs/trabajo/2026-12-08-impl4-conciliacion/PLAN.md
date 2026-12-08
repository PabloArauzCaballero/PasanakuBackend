# Plan — Conciliar las filas BLOQUEADO que destrabó Pablo (D1–D16) y cerrar planes chicos

- Fecha: 2026-12-08 · Repos afectados: este monorepo (solo `docs/trabajo/**`) · Predecesor: `2026-12-08-impl3-decisiones-producto` (#790), `2026-12-08-impl3-decisiones-rls` (#791), `2026-12-08-impl3-decisiones-backoffice` (#792, abierto)
- Resultado observable: cada fila de origen que una decisión de Pablo destraba deja de decir BLOQUEADO y cita la evidencia que la cierra (o queda A MEDIAS con las cuatro respuestas, o DESCARTADO por la decisión); los planes chicos de la tarea 2 reflejan su estado real.
- Kill-test: `python3 .claude/hooks/plan_status.py` sobre los planes de origen todavía lista alguna de las filas citadas como BLOQUEADO.

## Alcance
- IN: filas de ORIGEN en `docs/trabajo/{2026-10-03-campania-cu-principales, 2026-12-01-ejec2-seguridad-rls, 2026-12-01-ejec6-rls-otros-servicios, 2026-10-16-backoffice-carril-a, 2026-10-17-acceso-por-correo-y-backoffice, 2026-10-30-arenas-e-inicio-75, 2026-09-30-portar-comportamiento-atlas}` y de los planes de la tarea 2; este plan y su reporte.
- OUT: código de producto; los planes rediseño-bancario, plan-correcciones, recarga-simulada, tanda2-*, mayor y EJEC-15; endurecimiento-integral H15–H16 (son de Pablo).
- Ambigüedades registradas: (1) D16 dice «5 filas superadas» y la campaña tiene 19 DESCARTADO con «confirmar con Pablo»; se aplicó a las 5 cuya ruta de reemplazo es un plan existente y completo (ver REPORTE). A confirmar con Pablo. (2) #792 (D5, D6, D7, D9) sigue abierto: sus filas de origen no se cierran hasta que entre a `dev`.

## H1 — Conciliación de filas de origen con la evidencia de impl3
**CA:** Dado el DECISIONES.md de Pablo y los reportes de impl3, cuando se corre `plan_status.py` sobre cada plan de origen, entonces ninguna fila destrabada figura BLOQUEADO y cada cambio de estado cita un archivo de evidencia existente.
**DoD:** tests citados re-corridos donde el entorno lo permite (salida en `evidencia/`) · `plan_status.py` por plan · gates del módulo.
**Estado:** TODO

### H1.S1 — Campaña de casos de uso, EJEC-2 y EJEC-6
**CA:** las filas de D1, D2, D3, D4, D8 y D16 reflejan su estado real.
**DoD:** `plan_status.py --path` de cada plan.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Aplicar el esquema de `origin/dev` en una base descartable y re-correr los tests web/unitarios citados por impl3 | Los 5 conjuntos de tests citados pasan | `./gradlew :servicios:cumplimiento:webTest … :servicios:entregas:webTest` → BUILD SUCCESSFUL, `evidencia/conteos-tests.txt` | HECHO · `./gradlew … webTest/test` BUILD SUCCESSFUL: AmbitoDeLaPersonaWebTest 8, SubastaYMercadoFueraDelContratoWebTest 19, IncumplimientosControllerWebTest 3, ConversionConTipoDeCambioOficialTest 11, AgregadosWebTest 9, 0 fallos (`evidencia/conteos-tests.txt`, `gradle-web-unit.txt`); esquema aplicado `exit=0` (`evidencia/aplicar-esquema.txt`); `test_generar_permisos.py` exit 0 |
| H1.S1.M2 | campania H6.S4.M1 (D1): BLOQUEADO → HECHO citando impl3-rls | La fila cita `h1-s1-m5-d1-psql.txt` | `python3 .claude/hooks/plan_status.py --path docs/trabajo/2026-10-03-campania-cu-principales/PLAN.md` | HECHO · campania H6.S4.M1 cerrada citando impl3-rls (`evidencia/plan-status-antes-despues.txt`: 83 → 84) |
| H1.S1.M3 | campania H3.S6.M1 y H5.S5.M1 (D1, D2): quedan A MEDIAS con las cuatro respuestas (B28, B18, B19 siguen abiertos) | Sin BLOQUEADO en esas filas | idem | HECHO · H3.S6.M1 y H5.S5.M1 quedan A MEDIAS con las cuatro respuestas (B28, B18 y B19 siguen abiertos, `evidencia/plan-status-antes-despues.txt`) |
| H1.S1.M4 | campania D16: 5 filas superadas → DESCARTADO con la ruta que las reemplaza | Cada una cita ruta existente | idem | HECHO · H3.S15.M2, H3.S15.M3, H6.S9.M1, H7.S3.M1 y H5.S3.M1 pasan a DESCARTADO por D16 con su ruta; H5.S3.M3 actualizado (ver REPORTE, ambigüedad 1) |
| H1.S1.M5 | ejec2 H2.S1.M10 (D3) → HECHO; ejec6 H3.M2 (D8) y H6.S4.M4 (D4) → HECHO | Sin BLOQUEADO en ejec2/ejec6 | `plan_status.py --path` de ambos | HECHO · ejec2 30 → 31 de 32 y ejec6 37 → 38 de 38 (`evidencia/plan-status-antes-despues.txt`) |

### H1.S2 — Backoffice, acceso por correo, arenas y Atlas
**CA:** las filas de D6, D7, D9, D10 y D11 reflejan su estado real.
**DoD:** `plan_status.py --path` de cada plan.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | arenas H2.S2.M1 (D10): HECHO con la salida de `AgregadosWebTest` re-corrida y el CI de #790 | Cita `conteos-tests.txt` | `plan_status.py --path` arenas | HECHO · arenas 25 → 26 de 36; `AgregadosWebTest` 9/9 re-corrido hoy |
| H1.S2.M2 | atlas H5.S1.M1 (D11): DESCARTADO por la decisión | Sin BLOQUEADO | `plan_status.py --path` atlas | HECHO · atlas H5.S1.M1 DESCARTADO por D11 (`evidencia/plan-status-antes-despues.txt`) |
| H1.S2.M3 | carril-a H7.S4.M1/H7.S5.M1 (D7, D9) y acceso-por-correo H5.S1.M1 (D6): A MEDIAS apuntando a #792 | Sin BLOQUEADO; cuatro respuestas | `plan_status.py --path` ambos | HECHO · carril A H7.S4.M1/H7.S5.M1 y acceso por correo H5.S1.M1 en A MEDIAS con las cuatro respuestas, apuntando a #792 (abierto) |

## H2 — Filas abiertas de los planes chicos (tarea 2)
**CA:** Dado cada plan chico de la lista, cuando se revisa fila a fila, entonces lo cerrable sin TEST/teléfono/TestFlight/Mac queda HECHO con evidencia citada y lo demás queda A MEDIAS con las cuatro respuestas.
**DoD:** `plan_status.py` por plan.
**Estado:** TODO

### H2.S1 — Triage por plan
**CA:** cada plan listado fue revisado y cada fila abierta tiene estado honesto.
**DoD:** `plan_status.py --path` por plan.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | endurecimiento-integral (salvo H15–H16) | Filas abiertas revisadas | `plan_status.py --path` | HECHO · H3.S1.M4, H12.S1.M2, H12.S1.M4 y H14.S1.M1 reescritas con las cuatro respuestas; el resto ya las tenía; H15–H16 sin tocar |
| H2.S1.M2 | plan maestro alta (2026-10-11), tableros-por-rol, backoffice-roto-en-TEST (2026-10-24) | Filas abiertas revisadas | `plan_status.py --path` | HECHO · revisadas: alta-atlas (13 filas), tableros-por-rol (6) y backoffice-correccion (5) ya están en A MEDIAS con las cuatro respuestas o las reescribe #788; todas exigen TEST/teléfono/Mac y no se tocaron (ver REPORTE) |
| H2.S1.M3 | catálogo de metadata, escáner, impl-backoffice-viejos, impl2-sueltos, kong-capturas | Filas abiertas revisadas | `plan_status.py --path` | HECHO · catálogo de metadata y escáner sin filas abiertas (lo que el script cuenta como pendiente es un falso positivo de texto); kong H1.S3.M5 cita D20; impl-backoffice-viejos M2/M3 apuntan a #788; impl2-sueltos H1.S2.M3 ya tenía las cuatro respuestas y exige `flutter build apk --release` |

## H3 — Cierre
**CA:** merge de `origin/dev` sin rebase, gates verdes, un PR a `dev`.
**DoD:** `git merge origin/dev` · `python3 .claude/hooks/plan_status.py` sin plan malformado · REPORTE.md con AVANCE en la primera línea.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | REPORTE.md, merge de `origin/dev`, verificación de planes y PR | PR abierto a `dev` | `gh api repos/pabloarauzcaballero/pasanakubackend/pulls?head=…` → número | HECHO · PR #795 abierto a `dev` (`gh api …/pulls` → 795); `git merge origin/dev` → «Already up to date»; self-test de los 4 candados en verde (`evidencia/gates.txt`) |
