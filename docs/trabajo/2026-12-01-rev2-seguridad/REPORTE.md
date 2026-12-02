# Reporte — REV2: revisión de `claude/mvp-ejec2-seguridad-rls` (77e073b9)

> **AVANCE: 9 / 9 — 100 %.** Segunda vuelta (9cc186fc): **APROBADO CON OBSERVACIONES** — cerradas R2-01, R2-05, R2-07, R2-09; abiertas Alta R2-02/R2-03 (preexistentes, B-08), Media R2-04 (plataforma), Baja R2-06/08/10/11.

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Informe: [INFORME.md](./INFORME.md) · Rama: `claude/mvp-rev2-seguridad`
  (desde 77e073b9; esta rama solo agrega esta carpeta).
- Peldaño de evidencia de la revisión: `TESTED` (suites contra PostgreSQL 16 real con los roles reales). Sin Kafka real.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Diff clasificado contra el alcance; desvíos A3/A5 declarados, A2 sin parche (R2-07) | `git diff --stat origin/dev...77e073b9` | PASS c/obs — INFORME §2 |
| H1.S1.M2 | Regresión identidad 155/227/318, notificaciones 31/47/80, dirigidos verdes | `./gradlew …` | PASS — `evidencia/regresion.txt` |
| H1.S1.M3 | Barrido reproducido: mismos 48; muestra 13 clases, todas TEST_BUG | `-Paportaya.pruebas.rol=svc_identidad` | PASS — `evidencia/barrido-rev2-48.txt`, `muestra-48.txt` |
| H1.S1.M4 | Rojo sin arreglo en las 5 correcciones; sin contraejemplo IDOR en `comoSistema`; CI no protege TOTP/CU-69 | reverts temporales | PASS / R2-05 — `evidencia/b0*-*.txt` |
| H1.S1.M5 | TOTP evita DELETE sin GRANT nuevo | psql grants + barrido | PASS — `evidencia/grants.txt` |
| H1.S1.M6 | B-06 idempotencia y PII PASS; operable e2e FAIL (R2-02); descarte silencioso (R2-04) | tests + psql | ver INFORME §4.4 |
| H1.S1.M7 | B-05 rehecho: nadie llama el PUT; pero queda sin step-up (R2-01) | `git grep` | `evidencia/b05-llamadores-rehecho.txt` |
| H1.S1.M8 | Afirmaciones del REPORTE cotejadas; una falsa (R2-04) | lectura + `plan_status.py` | INFORME §5 |

| H1.S1.M9 | Segunda vuelta sobre 9cc186fc: R2-01 y R2-05 reproducidos y cerrados, regresión en verde | `./gradlew …` + reverts temporales | PASS — `evidencia/segunda-vuelta/` · INFORME §9 |

## A medias
ninguna

## Pendiente
ninguna (las correcciones de R2-01..09 son del dueño del código, no de esta revisión)

## Evidencia
Índice en `evidencia/`: `regresion.txt` · `b03-cu09-rojo-antes.txt` · `b04-cu134-rojo-antes.txt` ·
`b04-correcciones-con-y-sin-arreglo.txt` · `b04-ci-no-protege.txt` · `b06-cu80-idioma-rojo-antes.txt` ·
`barrido-rev2-48.txt` · `muestra-48.txt` · `b05-llamadores-rehecho.txt` · `grants.txt` ·
`notificaciones-cola-envio-delete.txt` · `cu135-rol-permiso-delete.txt` · `consumos-y-deletes.txt` · `plan-status-ejec2.txt`.

## No cubierto
- Kafka real (R2-04 por lectura de configuración). CI de GitHub, spotless y piso de cobertura no corridos.
- 35 de los 48 fallos del barrido no muestreados uno por uno (mismo conjunto exacto que el del ejecutor).

## Desvíos del plan
- `b04-cu134-rojo-antes.txt` se reescribió a mano con la salida literal capturada en la sesión (el log crudo se borró
  al limpiar la carpeta).

## Riesgos residuales
- Los tres Alta (R2-01 bypass de step-up en el PUT deprecado, R2-02 CU-83 con DELETE sin GRANT, R2-03 CU-135) son de
  producción hoy, aunque preexistentes.

## Decisiones y ambigüedades
- Veredicto "APROBADO CON OBSERVACIONES" y no "RECHAZADO": la rama no introduce defectos de seguridad y sus correcciones
  están probadas con rojo/verde; los Alta son preexistentes. Confirmar con la orquestadora si B-05/B-06 deben reabrirse.
