# Reporte — CI verde para poder mergear (backend #960 y frontend)

> **AVANCE: 10 / 11 — 90,9 %.** #960 quedó con CI verde (18 success, 2 skipped, 0 failure) y se mergeó en dev el 2026-12-25. Falta H2.S1.M1 (#961 → test), BLOQUEADA por decisión del usuario.

- Fecha: 2026-12-16 → 2026-12-25 (cierre por la sesión S1) · Plan: [PLAN.md](./PLAN.md) · Ramas: `codex/backoffice-seguridad-rotacion-20261215` (#960, mergeada), `claude/s1-ci-filas-20261225` (este cierre)
- Peldaño de evidencia: `VERIFIED` para el CI de #960 (check-runs reales del HEAD c7b05dd0). Los diagnósticos de H2 quedan en `DISCOVERED` (causa demostrada con logs, sin arreglo en este plan).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1, H1.S1.M2, H1.S1.M4 | Imágenes de CI y de los builds sin Docker Hub anónimo | ver `evidencia/H1.S1-imagenes.txt`, `evidencia/H1.S1.M4-builds-sin-docker-hub.txt` | PASS |
| H1.S1.M3 | El Dockerfile de servicios toma sus bases de `mirror.gcr.io` con el mismo digest | job «bootJar y docker build» 153849037879 | PASS: `FROM mirror.gcr.io/library/eclipse-temurin@sha256:92a2a4d7…` y `@sha256:7739f0ff…` (`../2026-12-25-s1-ci-filas/evidencia/filas-l5-l8.txt`) |
| H1.S2.M1 | yarn.lock sin las versiones vulnerables | `evidencia/H1.S2.M1-yarn-lock.txt` | PASS; OSV en verde en el CI de #960 |
| H1.S3.M1, H1.S3.M2 | Matriz de autorización 8/8; cobertura de notificaciones 0,8278 | `evidencia/H1.S3.M1-matriz.txt`, `evidencia/H1.S3.M2-cobertura-notificaciones.txt` | PASS |
| H1.S4.M1 | CI de #960 en verde | `gh api .../commits/c7b05dd0/check-runs` | PASS: 18 success + 2 skipped (`../2026-12-25-s1-ci-filas/evidencia/960-check-runs.txt`) |
| H2.S1.M2 | Causa de los 3 rojos de dependabot a main (#957, #963, #964, #965) | logs de jobs y de main 38e5fe97 | Causa: main ya está roja sola: #764 subió openapi-generator a 7.28.0 y `buildSrc/.../aportaya.openapi.gradle.kts:42` no compila; OSV con 350–376 vulnerabilidades en lockfiles viejos (`../2026-12-25-s1-ci-filas/evidencia/dependabot-main.txt`) |
| H2.S1.M3 | Causa de los rojos de dependabot del espejo PasanakuFrontend (#64, #70, #72, #73) | anotaciones de check-runs | Causa EXTERNAL: GitHub no arrancó los jobs («recent account payments have failed or your spending limit needs to be increased») (`../2026-12-25-s1-ci-filas/evidencia/dependabot-frontend.txt`) |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M1 | BLOQUEADO — DECISION_REQUIRED | Que Pablo/el usuario decida promover #961 a TEST (entorno compartido). Después: re-sincronizar #961 con dev 383b5cdb y correr `git merge-base --is-ancestor` |

## Evidencia
- `evidencia/` de este plan (H1.S1–H1.S3) y `../2026-12-25-s1-ci-filas/evidencia/` (H1.S1.M3, H1.S4.M1, H2.S1.M2, H2.S1.M3).
```text
$ gh api repos/PabloArauzCaballero/PasanakuBackend/pulls/960 --jq '{merged,merged_at,head:.head.sha}'
{"head":"c7b05dd010162185504cafdd047c1f20adf48f18","merged":true,"merged_at":"2026-12-25T00:05:13Z"}
```
- Artifact de capturas: `backoffice-capturas-f47c7577…` — https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/49915618003/artifacts/17058429652

## No cubierto
- El merge a8866b7a en dev no tuvo CI completo: su run push 51691095814 quedó `cancelled` al llegar el push de #894, y el run de 383b5cdb solo ejecutó los jobs del impacto (la mayoría `skipped`). El estado integrado de dev se apoya en el CI del PR (c7b05dd0 sobre su base de entonces).
- No se arregló main ni el espejo frontend: solo se diagnosticó.

## Desvíos del plan
- Los números de PR de H2.S1.M2/M3 cambiaron (dependabot cerró y reabrió); se diagnosticaron los abiertos al 2026-12-25.

## Riesgos residuales
- Mientras main siga en openapi-generator 7.28.0 con el `buildSrc` actual, todo PR a main va a fallar los mismos 3 checks.
- El espejo frontend no corre CI hasta que se resuelva la facturación de su cuenta.

## Decisiones y ambigüedades
- `mirror.gcr.io` como espejo en CI (sin ADR) — confirmar con Pablo (ya registrado en el PLAN).
- Remedio de main: promover dev→test→main o un PR a main que vuelva el plugin a 7.14.0 — decisión de Pablo.
