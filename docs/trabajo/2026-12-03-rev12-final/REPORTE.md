# Reporte — REV-12 · pasada sobre EJEC-12i · EJEC-12 @ `75a5d4429`

> **AVANCE: 6 / 6 — 100 %.** Veredicto de la revisión: **PASS — 0 Alta · 0 Media · 2 Baja** (R12-26, R12-27; ver [INFORME.md](./INFORME.md)).

- Fecha: 2026-12-03 · Plan: [PLAN.md](./PLAN.md) (sección «Pasada sobre EJEC-12i») · Rama: `claude/mvp-rev12-final` (solo `docs/`)
- Peldaño de evidencia de la revisión: **TESTED** (pruebas propias y regresión con PostgreSQL real, rol de producción y
  concurrencia real de dos conexiones; D-16 contra dobles de los dueños, sin stack).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| I1 | `CU80CadenaDeRespaldoD16Test` reproducida | `gradlew :servicios:notificaciones:integrationTest --tests "*CU80CadenaDeRespaldoD16Test*" --rerun-tasks` | PASS 5/5 → `evidencia/i1-…txt` |
| I2 | Intento de romper R12-22 | `--tests "*CURev12iRompeD16Test*"` (temporal, borrada) | PASS 5/5 tras corregir MI aserción del sorteo; concurrencia 15/15; R12-26 → `evidencia/i2-…txt` |
| I3 | Regresión notificaciones | `gradlew :servicios:notificaciones:{test,webTest,integrationTest,contractTest,sagaTest,testBarrido} --rerun-tasks --continue` | PASS 278/0 → `evidencia/i3-…txt` |
| I4 | Traza y máscara de PII | `gradlew :plataforma:comun-web:test --tests "*EnmascaradorPiiTest*" --tests "*PatronDeLogTest*"` + `git diff` | PASS 4/4 y 6/6; diff de plataforma vacío → `evidencia/i4-…txt` |
| I5 | `ci_pasos.sh` | `bash docs/trabajo/2026-12-01-ejec7-importe-con-moneda/evidencia/ci_pasos.sh` | 15/15, «FALLOS: ninguno» → `evidencia/i5-…txt` |
| I6 | INFORME + REPORTE | archivo | este documento |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| R12-26 (Baja) | TODO para EJEC-12 | Plantilla `SORTEO_REALIZADO_PUSH` (o mapear a `GRP_SORTEO_REALIZADO_PUSH`) |
| R12-27 (Baja) | TODO para EJEC-12 | Escapar el prefijo en `pendientesDe`/`externoEnCurso` |

## Evidencia
`evidencia/i1` … `i5` (esta pasada); `m3` … `m7` (pasada anterior).

## No cubierto
D-16 contra los dueños reales y en el stack; entrega real por proveedor; dos réplicas con el consumidor Kafka (se probó
con dos conexiones sobre el caso de uso); regresión de otros servicios (EJEC-12i no los toca; diff vacío).

## Desvíos del plan
- La prueba temporal se llamó primero `Rev12i…Test` y el patrón de `integrationTest` exige `CU*Test`: se renombró.
- En la 1.ª corrida de I2 la aserción del sorteo esperaba PUSH; el código cae a CORREO por falta de plantilla PUSH
  (R12-26). Se cambió MI aserción a «un solo externo», que es lo que pide R12-22.

## Riesgos residuales
R12-26: el aviso de sorteo cuesta un correo por persona aunque tenga PUSH. R12-27: sin impacto reproducible hoy.

## Decisiones y ambigüedades
- Las Bajas nuevas no bloquean el PASS (criterio del pedido: PASS con 0 Alta y 0 Media).
- «P-B3/P-B4 traza y máscara de PII en logs» no aparece con esos IDs en el repo; se tomó como `EnmascaradorPiiTest` +
  `PatronDeLogTest` (comun-web) más el barrido de PII de las salidas. A confirmar con quien pidió la revisión.

---

# Pasada anterior
# Reporte — REV-12 final · EJEC-12 @ `fcb6d6b0d`

> Avance de esa pasada: 8 / 8 — 100 %. Veredicto de la revisión: **FAIL — 0 Alta · 1 Media (R12-22) · 3 Baja** (ver [INFORME.md](./INFORME.md)).

- Fecha: 2026-12-03 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-rev12-final` (solo `docs/`)
- Peldaño de evidencia de la revisión: **TESTED** (regresiones y pruebas temporales con PostgreSQL/Kafka reales y rol de
  producción; sin stack ni servicios dueños reales para D-16).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| M1 | Lectura de D-15 | diff `8635dd8e4..fcb6d6b0d` | R12-23, R12-24 → INFORME |
| M2 | Lectura de D-16 | diff `ba3e31831..8635dd8e4` (código de `notificaciones/src/main`) | R12-22, R12-25 → INFORME |
| M3 | Regresión notificaciones | `./gradlew :servicios:notificaciones:{spotlessCheck,test,webTest,integrationTest,contractTest,sagaTest,testBarrido} --rerun-tasks --continue` | PASS 273/0 → `evidencia/m3-regresion-notificaciones.txt` |
| M4 | Idempotencia de bandeja y caminos D-16 con prueba temporal | `--tests "*CURev12BandejaD16Test*"` (worktree aparte, borrada) | Idempotencia PASS; R12-22/R12-23 reproducidos → `evidencia/m4-bandeja-idempotencia-y-d16.txt` |
| M5 | Control de `CU80PuertasTest` contra el código previo a D-15 | `git checkout 8635dd8e4 -- servicios/notificaciones/src/main` + 3 clases | 5 rojas (las declaradas) → `evidencia/m5-control-cu80puertas.txt` |
| M6 | Regresión comun-web + aportes + entregas + identidad | `./gradlew {…}:{test,webTest,integrationTest,contractTest,sagaTest,testBarrido} --rerun-tasks --continue` | PASS 1552/0; R12-19 cerrado → `evidencia/m6-…txt` |
| M7 | `ci_pasos.sh` | `bash docs/trabajo/2026-12-01-ejec7-importe-con-moneda/evidencia/ci_pasos.sh` | 15/15, «FALLOS: ninguno» → `evidencia/m7-ci-pasos.txt` |
| M8 | INFORME + REPORTE | archivo | este documento |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| R12-22 (Media) | TODO para EJEC-12 | Hacer que D-16 respete `cadena_respaldo` (mismo camino que el ciclo); nueva pasada de REV-12 sobre la corrección |
| R12-23, R12-24, R12-25 (Baja) | TODO para EJEC-12 | Ver INFORME |

## Evidencia
Índice en `evidencia/`: m3 (notificaciones 273/0), m4 (prueba temporal + fuente), m5 (control rojo), m6 (1552/0 + R12-19),
m7 (ci_pasos).

## No cubierto
D-16 contra los dueños reales (endpoints inexistentes) y en el stack; concurrencia real entre réplicas para «una fila
por hecho»; `RecordatoriosDeAportes` con PUSH+CORREO viables (inferido por el mismo bucle, no corrido); comun-mensajeria
y el resto de los servicios (sin cambios de plataforma relevantes desde la 4.ª pasada).

## Desvíos del plan
- La prueba temporal tuvo que llamarse `CU*Test` para que `integrationTest` la incluya (patrón de inclusión del build).
- `dockerd` arrancado a mano; imágenes de Testcontainers y PostgreSQL desde `mirror.gcr.io`.

## Riesgos residuales
Si se enciende `avisos-consultados` o `recordatorios-de-aportes` antes de corregir R12-22, cada aviso sale por PUSH y
por CORREO a la vez.

## Decisiones y ambigüedades
- Severidad de R12-22 = Media por analogía con R12-08 (misma falla, Media en la 1.ª pasada) y mitigada (apagado por
  omisión). Confirmar con la orquestadora si D-16 debía mandar todos los externos a propósito; no se encontró ninguna
  decisión que lo diga.
- D-20 («una fila por hecho») es un supuesto de EJEC-12, registrado allí; no se objeta, solo su implementación (R12-23/24).
