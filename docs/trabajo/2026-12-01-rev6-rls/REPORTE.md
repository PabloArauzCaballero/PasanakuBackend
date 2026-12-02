# Reporte — REV-6: revisión de EJEC-6 (RLS con rol real)

> **AVANCE: 29 / 29 — 100 %.** Sexta pasada (21283921): **APROBADO** — nada Media o superior abierto; quedan R6-02 (parcial) y R6-04, Baja, bloqueados por decisión. Pasadas 1, 4 y 5: CAMBIOS REQUERIDOS. Pasadas 2 y 3: APROBADO CON OBSERVACIONES.

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Informe: [INFORME.md](./INFORME.md) · Rama: `claude/mvp-rev6-rls` (solo docs)
- Peldaño de evidencia de la revisión: `TESTED` (PostgreSQL real + rol real `svc_*`; sin HTTP desplegado).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.M1 | 8 ataques con rol real (cambio de id, restauración de rol, sin contexto, exceso de elevación) | `integrationTest --tests *CURev6AtaqueTest / *CURev6DegradaTest` | PASS de ejecución; ATQ-8 prueba R6-01 — `evidencia/02`, `09` |
| H1.M2 | Pruebas nuevas contra código de dev y 3 mutaciones | ídem con archivos revertidos/mutados | positivas rojas sin arreglo; M1/M2/M3 detectadas — `03`, `04`, `05` |
| H1.M3 | 15 pruebas de caminos OK reproducidas | `integrationTest --tests *RolReal*` | 15/0 — `01`, `06` |
| H1.M4 | Control negativo sin contexto | ATQ-4, ATQ-7, CU69 | 0 filas — `02`, `06` |
| H1.M5 | Diff vs alcance | `git diff --name-only origin/dev...842a7b16` | 0 en plataforma/ y sql/ |
| H1.M6 | Regresión 4 módulos | `./gradlew --continue …{spotlessCheck,test,integrationTest}` | exit 0, 1134/0 — `08` |
| H1.M7 | Propuesta de base + GRANT con filas | `psql -f g2.sql` (revertido) | `07` |
| H1.M8 | Palabras del reporte vs evidencia | lectura + verificación de referencias | R6-05 |
| H1.M9 | Informe, push, aviso | `git push -u origin claude/mvp-rev6-rls` | salida en el chat de la sesión |

| H2.M1 | Segunda vuelta: R6-01 y caminos nuevos para bajar (ATQ-9..12) | `integrationTest --tests *CURev6SegundaTest` | `evidencia/10` |
| H2.M2 | Pruebas de 8476fa73 contra el código sin arreglo y mutación M1 | 2 corridas | `evidencia/11`, `12` |
| H2.M3 | Simulación de la política nativa para R6-02 | `psql -f g3.sql` (revertido) | `evidencia/13` |
| H2.M4 | Regresión 4 módulos sobre 8476fa73 | `./gradlew --continue …` | exit 0, 1137/0 — `evidencia/14` |
| H3.M1 | Tercera pasada: ATQ-13..15 (dos diligencias, debido proceso, carrera real x10) | `--tests *CURev6TerceraTest` | `evidencia/15` |
| H3.M2 | ATQ-11/12 rojos con el CU03 de 8476fa73 | gradle | `evidencia/16` |
| H3.M3 | Regresión de cumplimiento sobre 81660253 | gradle | exit 0, 16/0 · 342/0 — `evidencia/17` |
| H3.M4 | Informe, push y aviso | `git push` | chat de la sesión |
| H4.M1 | Carrera adversaria CU-02×CU-03 x20, sin y con arreglo | `--tests *CURev6CuartaTest` | `evidencia/18`, `19` |
| H4.M2 | Pruebas de EJEC-6 rojas con 81660253 | gradle | `evidencia/20` |
| H4.M3 | Regresión de cumplimiento y privilegios | gradle + psql | exit 0, 16/0 · 345/0 — `evidencia/21` |
| H4.M4 | Informe, push y aviso | `git push` | chat de la sesión |
| H5.M1 | Deriva del generador y aplicación x2 | `generar_ddl.py`, `extraer_sql.py`, `psql` | `evidencia/25` |
| H5.M2 | ATQ-16 x20, ATQ-17 x20, ATQ-18 | `--tests *CURev6QuintaTest *CURev6CuartaTest` | `evidencia/22` |
| H5.M3 | Pruebas de EJEC-6 rojas sin arreglo (R6-12, B-27) | gradle | `evidencia/23`, `24` |
| H5.M4 | Regresión de cumplimiento | gradle | exit 0, 16/0 · 352/0 — `evidencia/25` |
| H5.M5 | Informe, push y aviso | `git push` | chat de la sesión |
| H6.M1 | R6-13/R6-14: carreras ATQ-16/17/18 y pruebas de EJEC-6 | gradle | `evidencia/26` |
| H6.M2 | R6-13 rojo con bea1352d | gradle | `evidencia/27` |
| H6.M3 | Regresión de cumplimiento | gradle | exit 0, 16/0 · 354/0 — `evidencia/28` |
| H6.M4 | Informe, push y aviso | `git push` | chat de la sesión |

## A medias
Ninguna.

## Pendiente
Ninguna de esta revisión. De la rama revisada: R6-01..R6-07 (ver INFORME), CU-71 y re-declarar CU-03 (BLOQUEADO por GRANT, de EJEC-6).

## Evidencia
Índice en `evidencia/` 01–09 y `ataques-fuente/` (pruebas temporales, no commiteadas en `servicios/`).

## No cubierto
HTTP desplegado; caminos de operador con rol real; concurrencia de R6-07.

## Desvíos del plan
- La rama de revisión parte de `842a7b16` (la revisada) para que el informe conviva con lo que cita.
- Hubo que levantar Docker con proxy y una base local en 5433 para `generateJooq` (entorno de la sesión).

## Riesgos residuales
R6-01 habilita en producción que una persona baje su calificación de riesgo si la rama se mergea sin corregir.

## Decisiones y ambigüedades
- Severidad de R6-01 como ALTA y no Bloqueante: la lógica existía en `dev`; el cambio la vuelve alcanzable. Si cumplimiento
  la considera bloqueante del merge, confirmarlo Pablo.
