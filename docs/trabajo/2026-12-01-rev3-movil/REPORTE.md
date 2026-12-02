# Reporte — REV-3: revisión estricta de EJEC-3 (app móvil)

> **AVANCE: 5 / 6 — 83,3 %.** Veredicto de la revisión: **FAIL** (1 Bloqueante, 7 Altas, 10 Medias, 8 Bajas). Stack real: BLOQUEADO (revisado contra simulado + doble declarado).

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Informe: [INFORME.md](./INFORME.md) · Rama: `claude/mvp-rev3-movil` (base `origin/dev`, solo docs)
- Peldaño: `VERIFIED` contra doble (app web observada, consola y red revisadas, capturas miradas); real: `BLOCKED`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Diff dentro de alcance; barriles de clientes = salida del generador | `git diff --name-only origin/dev...HEAD`; `./gradlew generateOpenApiClients` + `git status --short` | PASS (vacío) |
| H1.S1.M2 | Gates reproducidos | `dart analyze --fatal-infos` · `dart format …` · `verificar_frontend.py movil` · `test:front` | `No issues found!` · `0 changed` · `TODO OK` · `+1015 All tests passed!` ([gates.txt](evidencia/gates.txt)) |
| H1.S1.M3 | 147 capturas 360/390/768/1280 claro/oscuro con carga/vacío/error, miradas | `node evidencia/arnes/cap.js ./lote1..7.json` | [capturas/](evidencia/capturas/) |
| H1.S1.M4 | Dinero en el envío | idem | 1 POST con doble toque; misma clave tras 503 ([recorrido-web.txt](evidencia/recorrido-web.txt)) |
| H1.S1.M6 | Informe, push y mensaje | `git push -u origin claude/mvp-rev3-movil` | ver mensaje de cierre |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M5 | BLOQUEADO | Levantar el stack real con `despliegue/ensayos/ciclo_central_stack.sh` (rama ejec5) en una sesión con tiempo para 15 bootJar + imágenes. Se simularon los tres niveles (simulacion-65): correcto, límite (pagada / neto cero / sin turno / campo ausente) e inválido (404 AP-VAL-05, 503, 403, 422). |

## Evidencia
```text
$ dart analyze --fatal-infos            → No issues found!  EXIT=0
$ dart format --set-exit-if-changed     → Formatted 726 files (0 changed)  EXIT=0
$ verificar_frontend.py movil           → TODO OK  EXIT=0
$ flutter test (test:front)             → 02:43 +1015: All tests passed!  EXIT=0
$ flutter test test/a11y                → +6 All tests passed!
$ POST pago-con-saldo tras 503          → key 7c4c6fad-… ×2 (misma)
$ POST /grupos cuerpo                   → "fechaDeInicio":"2026-12-09T00:00:00.000"
```

## No cubierto
- Stack real; dispositivo y lector de pantalla reales; Patrol; KYC/recarga/retiro; M-12 sin captura (solo su test).

## Desvíos del plan
- Se arrancó `dockerd` para evaluar el stack real y se detuvo sin levantar servicios (ver Pendiente).
- Capturas reducidas a 128 colores para el repo (3,2 MB); las originales quedaron en el scratchpad de la sesión.

## Riesgos residuales
- Los hallazgos contra el real (R3-04 auto-verificación, R3-09 fecha) quedan sin confirmar en runtime real.

## Decisiones y ambigüedades
- Severidad de R3-01 como Bloqueante aunque el comportamiento es honesto: el criterio de REV-UX-1 es «impide completar un paso del ciclo». A confirmar con la orquestadora.
- Datos del doble: sintéticos, sin PII; la cuenta de ingreso es la del simulado (credenciales del simulado no se versionan: el arnés las toma de variables de entorno).
