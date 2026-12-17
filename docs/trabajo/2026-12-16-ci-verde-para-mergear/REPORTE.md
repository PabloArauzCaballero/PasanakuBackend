# Reporte — CI verde para poder mergear (backend #960 y frontend)

> **AVANCE: 11 / 11 — 100 %.** #960 con CI completo en verde (15 success, 2 skipped, 0 failure). #961: re-sincronizado; su primer CI cayo por un timeout de red al bajar Gradle (ENVIRONMENT), se relanzo el job y quedo con CI completo en verde (todo success, 2 skipped).

- Fecha: 2026-12-16 · Plan: [PLAN.md](./PLAN.md) · Rama: `codex/backoffice-seguridad-rotacion-20261215` (PR #960 → dev)
- Commits: 78c906491, c7b05dd01
- Peldaño de evidencia: `REGRESSION_VERIFIED` para #960. CI completo de c7b05dd01 en verde (los cinco corredores, cobertura, docker build, OSV, bóveda), en `evidencia/H1.S4.M1-ci.txt`. Antes, en local con dockerd y Testcontainers reales.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Los `services` de Postgres/Kafka y el `docker run` de Kong bajan de `mirror.gcr.io` | `grep -nE "image:|docker run" .github/workflows/*.yml` | PASS · `evidencia/H1.S1-imagenes.txt`. En CI ya no hay pull a Docker Hub: Base efímera, Formato y Esquema en verde |
| H1.S1.M2 | Testcontainers usa el espejo (`TESTCONTAINERS_HUB_IMAGE_NAME_PREFIX`) | integrationTest de notificaciones con dockerd local; integrationTest en CI (run de 78c906491) | PASS · CI: `14 · integrationTest` success |
| H1.S1.M4 | Kong (paso 6k) y el frontend `dockerfile:1.7` sin Docker Hub | `construir_produccion.sh ci` con Docker Hub bloqueado | PASS · `evidencia/H1.S1.M4-builds-sin-docker-hub.txt`. CI: «La boveda y el esquema no divergen» success en c7b05dd01 |
| H1.S2.M1 | `yarn.lock` sin semver 7.8.5 ni vite 8.2.4/8.3.3 | `yarn install --immutable` | PASS · `evidencia/H1.S2.M1-yarn-lock.txt`. CI: OSV-Scanner success |
| H1.S3.M1 | `AMBITO` sin la entrada huérfana `consultarHabilitacionPersonal` | `contractTest --tests '*MatrizDeAutorizacionContratoTest*'` | PASS 8/8 · `evidencia/H1.S3.M1-matriz.txt`. CI: `15 · contractTest` success en 78c906491 |
| H1.S3.M2 | Ramas de notificaciones sobre el piso, sin bajarlo | `test webTest integrationTest jacocoTestCoverageVerification` | PASS · 697/842 = 0,8278 · `evidencia/H1.S3.M2-cobertura-notificaciones.txt` |
| H2.S1.M2 | Causa de los rojos de `main` (dependabot #957, #958, #959, #962) | logs de jobs | `evidencia/H2.S1.M2-main.txt` |
| H2.S1.M3 | Causa de los rojos del frontend (dependabot #64, #67, #70, #71) | logs, anotaciones y rerun | `evidencia/H2.S1.M3-frontend.txt` |
| H1.S1.M3 | `despliegue/Dockerfile` con `ARG REGISTRO` (docker.io por defecto) | CI «bootJar y docker build» | PASS en c7b05dd01 |
| H1.S4.M1 | CI completo de #960 | check-runs de c7b05dd01 | PASS · 15 success, 2 skipped (solo-main/financiero), 0 failure · `evidencia/H1.S4.M1-ci.txt` |
| H2.S1.M1 | #961 re-sincronizado con #960 (árbol idéntico) | `git diff --stat` vacío + `merge-base --is-ancestor` | PASS · `evidencia/H2.S1.M1-961.txt`. Primer CI: timeout al bajar Gradle (`evidencia/H2.S1.M1-961-ci-entorno.txt`), job relanzado; intento 2 todo verde (`evidencia/H2.S1.M1-961-ci-final.txt`) |

## A medias
ninguna

## Pendiente
ninguna en el plan. Fuera del plan quedan las acciones que decide Pablo; ver «Decisiones y ambigüedades».

## Evidencia
- `evidencia/H1.S1-imagenes.txt` — referencias de imagen y manifiestos del espejo (HTTP 200)
- `evidencia/H1.S1.M4-builds-sin-docker-hub.txt` — builds con Docker Hub bloqueado
- `evidencia/H1.S2.M1-yarn-lock.txt` — versiones resueltas e install inmutable
- `evidencia/H1.S3.M1-matriz.txt` — matriz de autorización 8/8 y spotless
- `evidencia/H1.S3.M2-cobertura-notificaciones.txt` — 0,8195 → 0,8278
- `evidencia/H1.S4.M1-ci.txt` — check-runs completos de #960
- `evidencia/H2.S1.M1-961.txt`, `evidencia/H2.S1.M1-961-ci-entorno.txt` — re-sincronización de #961 y su fallo de entorno
- `evidencia/H2.S1.M2-main.txt`, `evidencia/H2.S1.M3-frontend.txt` — diagnósticos
- Artifact de capturas: ninguno (sin cambio visual)

## No cubierto
- El docker build completo de la imagen de servicio se verificó solo en CI: en local, Gradle dentro de la imagen no confía en la CA del proxy de este contenedor.
- ninguno para #961: el CI relanzado terminó en verde (`evidencia/H2.S1.M1-961-ci-final.txt`).
- La cobertura de los demás módulos se midió solo en CI: el run de 78c906491 con `--continue` solo marcó notificaciones.
- Los PR L1–L14 (#941–#956) no se arreglaron uno por uno: #960 los contiene a todos. Siguen rojos por Docker Hub y por los arreglos que solo tiene #960.

## Desvíos del plan
- Aparecieron dos microtareas en CI que no estaban previstas: H1.S3.M2 (cobertura) y H1.S1.M4 (Kong y frontend del Dockerfile). Se agregaron al plan antes de ejecutarlas.
- vite 8.2.5 (el fix que indica OSV) no está publicada en npm; se usó 8.2.6.

## Riesgos residuales
- `mirror.gcr.io` cachea solo imágenes populares. Si se agrega una imagen poco usada de Docker Hub, puede faltar en el espejo y el CI vuelve a caer.
- `main` sigue rojo hasta la promoción dev → test → main. Los PR de dependabot contra `main` van a seguir en X.
- Frontend: ningún job de Actions arranca hasta que se resuelva la facturación de la cuenta.

## Decisiones y ambigüedades
- Usar `mirror.gcr.io` como origen de descarga en CI es una decisión técnica sin ADR. El supuesto es que es aceptable porque es la misma imagen por digest. **Confirmar con Pablo.** La alternativa es una credencial de Docker Hub como secreto del repo.
- Quitar `consultarHabilitacionPersonal` de `AMBITO` sigue a D25 (CU-90 retirado): la ruta ya exige `ADMIN_PLATAFORMA`.
- Cerrar los PR L1–L14 y los PR vacíos (#860, #876, #879) lo decide Pablo; no se tocaron.
