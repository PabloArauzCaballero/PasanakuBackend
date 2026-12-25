# Plan — CI verde para poder mergear (backend #960 y frontend)

- Fecha: 2026-12-16 · Repos afectados: PasanakuBackend (rama de #960 `codex/backoffice-seguridad-rotacion-20261215`), PasanakuFrontend · Predecesor: `2026-12-16-l6-rutas-sin-sesion-declaradas`
- Resultado observable: Pablo abre #960 y ve los checks en verde (o, cada rojo que quede, con su causa nombrada y ajena al codigo), para mergearlo y cerrar los PR L1–L14 que #960 ya contiene.
- Kill-test: `gh api .../commits/<sha>/check-runs` sobre el ultimo commit de #960 con algun check `failure`.

## Hallazgos (descubrimiento)
- Rojos de #960 en el run 49896423363 (commit de merge b8a594ea):
  - `Base efimera`, `Formato, reglas propias y compilacion`: `docker pull postgres:16` → `auth.docker.io/token: 429` / "authentication required" (limite anonimo de Docker Hub). Causa: ENVIRONMENT/EXTERNAL.
  - `La boveda y el esquema no divergen`: `docker run kong:3.9.1` → misma causa.
  - `OSV-Scanner`: 3 vulnerabilidades reales en `yarn.lock`: semver 7.8.5 (fix 7.8.6), vite 8.2.4 (fix 8.2.5; no publicada en npm, se usa 8.2.6), vite 8.3.3 (fix 8.3.7). Causa: PRODUCT (dependencias).
  - `Los cinco corredores` quedo skipped por los rojos anteriores; el ultimo run que llego a contractTest fallo en `MatrizDeAutorizacionContratoTest` por `AMBITO`: sobra `consultarHabilitacionPersonal` (CU-90 retirado, ahora `@Permiso("ADMIN_PLATAFORMA")` en `RutasRetiradasDeOrganizador.java:69`, ya no es de participante). Mismo rojo que dev (job 150798748993).
- `mirror.gcr.io` (espejo publico de Docker Hub de Google) sirve `library/postgres:16`, `library/kong:3.9.1`, `confluentinc/cp-kafka:7.7.1`, `apache/kafka:3.8.1`, `testcontainers/ryuk:0.11.0` (HTTP 200 al manifiesto, comprobado desde este contenedor).
- Testcontainers respeta `TESTCONTAINERS_HUB_IMAGE_NAME_PREFIX` para imagenes sin registro (postgres, apache/kafka, ryuk).
- El Dockerfile de servicios (`despliegue/Dockerfile`) toma `eclipse-temurin@sha256:...` de Docker Hub en el job `bootJar y docker build`.

## Alcance
- IN: imagenes de CI del backend via espejo; yarn.lock (semver, vite); entrada sobrante de AMBITO; re-sincronizar #961; diagnostico de main y frontend dev.
- OUT: cambiar la imagen de produccion (el Dockerfile conserva Docker Hub por defecto); subir timeouts; saltear tests; mergear o cerrar PRs (lo decide Pablo).
- Ambiguedades: usar `mirror.gcr.io` como espejo en CI es una decision tecnica sin ADR previo; supuesto: aceptable porque solo cambia el origen de la descarga en CI, no la imagen (mismo digest). Confirmar con Pablo.

## H1 — #960 en verde
**CA:** Dado el ultimo commit de #960, cuando corre CI, entonces ningun check falla por Docker Hub, OSV ni AMBITO.
**DoD:** check-runs del commit pegados en `evidencia/`.
**Estado:** HECHO — S1 2026-12-25: HEAD c7b05dd0 de #960 con 18 checks success y 2 skipped por diseño (punta a punta), run 49915618003; #960 mergeado en dev el 2026-12-25 (`../2026-12-25-s1-ci-filas/evidencia/960-check-runs.txt`)

### H1.S1 — Imagenes sin Docker Hub anonimo
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `services.image` y `docker run` de ci.yml y boveda-y-esquema.yml apuntan a `mirror.gcr.io/library/...` | ningun `image:` ni `docker run` de workflows nombra una imagen de Docker Hub sin registro | `grep -nE "image: (postgres|confluentinc)|docker run.* kong:" .github/workflows/*.yml` → vacio; YAML parsea | HECHO (evidencia/H1.S1-imagenes.txt) |
| H1.S1.M2 | `TESTCONTAINERS_HUB_IMAGE_NAME_PREFIX: mirror.gcr.io/` en el env global de ci.yml | la variable existe en el env del workflow | `python3 -c yaml.safe_load(...)['env']` la muestra | HECHO (evidencia/H1.S1-imagenes.txt) |
| H1.S1.M3 | `despliegue/Dockerfile` recibe `ARG REGISTRO=docker.io` y CI pasa `--build-arg REGISTRO=mirror.gcr.io` | build local con `REGISTRO=mirror.gcr.io` resuelve las dos bases por el mismo digest | `docker buildx build --check` / `docker pull mirror.gcr.io/library/eclipse-temurin@sha256:...` OK | HECHO — S1 2026-12-25: el job «bootJar y docker build, multietapa y sin root» (153849037879, success) pasó `--build-arg REGISTRO=mirror.gcr.io` y resolvió `FROM mirror.gcr.io/library/eclipse-temurin@sha256:92a2a4d7…` (construccion) y `@sha256:7739f0ff…` (runtime), los mismos digests del Dockerfile (`../2026-12-25-s1-ci-filas/evidencia/filas-l5-l8.txt`) · (antes) A MEDIAS: sin daemon local |

### H1.S2 — Dependencias vulnerables
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | yarn.lock sin semver 7.8.5 ni vite 8.2.4/8.3.3 | ninguna version vulnerable resuelta | `grep -E '^"(semver|vite)@' -A2 yarn.lock` + `yarn install --immutable` exit 0 | HECHO (evidencia/H1.S2.M1-yarn-lock.txt) |

### H1.S3 — Matriz de autorizacion
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | quitar `consultarHabilitacionPersonal` de `PoliticaDeAcceso.AMBITO` | la matriz no tiene entradas huerfanas | `./gradlew :plataforma:comun-pruebas:contractTest --tests '*MatrizDeAutorizacionContratoTest*'` → 8/8 | HECHO (evidencia/H1.S3.M1-matriz.txt, 8/8) |

| H1.S3.M2 | (descubierto en CI) cobertura de ramas de notificaciones 0,8195 < piso 0,82: tests unitarios de `ConsultarEstadoDeLaMensajeria.reales` (codigo nuevo de L11, 7 ramas sin cubrir) | `jacocoTestCoverageVerification` de notificaciones pasa sin tocar el piso | `./gradlew :servicios:notificaciones:test integrationTest webTest jacocoTestCoverageVerification` exit 0 | HECHO (evidencia/H1.S3.M2-cobertura-notificaciones.txt: 697/842 = 0,8278) |
| H1.S1.M4 | (descubierto en CI) el build de Kong (`FROM kong:3.9.1`) y el frontend `# syntax=docker/dockerfile:1.7` bajan de Docker Hub | 6k y docker build no tocan Docker Hub | build local con dockerd: `construir_produccion.sh ci` y `docker build ... BUILDKIT_SYNTAX` OK | HECHO para lo cambiado (evidencia/H1.S1.M4-builds-sin-docker-hub.txt); el gradle dentro de la imagen solo se ejercita en CI |

### H1.S4 — CI real
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S4.M1 | push y CI de #960 | todos los checks requeridos success | check-runs pegados | HECHO — S1 2026-12-25: c7b05dd0 → 18 success + 2 skipped (sin failure); merge a8866b7a en dev: su run push 51691095814 quedó cancelled al llegar el push de #894 (383b5cdb), cuyo run solo ejecutó los jobs del impacto (`../2026-12-25-s1-ci-filas/evidencia/960-check-runs.txt`) |

## H2 — PRs que dependen de #960 y del resto
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | #961 (→test) re-sincronizado con #960 | #961 contiene el HEAD de #960 sin conflictos | `git merge-base --is-ancestor` exit 0 | BLOQUEADO — DECISION_REQUIRED (S1 2026-12-25): #961 promueve a TEST, acción sobre un entorno compartido; espera que Pablo/el usuario decida promover. Al decidirlo: re-sincronizar #961 con dev (383b5cdb) y correr el DoD. Sigue con cierre-backoffice H3.S1.M1 |
| H2.S1.M2 | diagnostico de los rojos de main (dependabot; al 2026-12-25 abiertos #957, #963, #964, #965) | causa por check registrada | logs citados en evidencia | HECHO — S1 2026-12-25 (`../2026-12-25-s1-ci-filas/evidencia/dependabot-main.txt`): los 3 checks rojos son de **main** y no de los PR: main (38e5fe97, merge de dependabot #764) ya falla igual sin ningún PR. «Formato…» y «Dependencias, secretos e imagen»: `buildSrc/.../aportaya.openapi.gradle.kts:42:15` no compila porque #764 subió openapi-generator 7.14.0→7.28.0 y `outputDir` dejó de aceptar `Provider<String>` (dev sigue en 7.14.0); el segundo job además no encuentra el SBOM que no se generó. «OSV-Scanner»: main arrastra 350–376 vulnerabilidades conocidas en lockfiles viejos (dev ya las corrigió en parte). Remedio = decisión de Pablo: promover dev→test→main o un PR a main que vuelva el plugin a 7.14.0; mergear dependabot sobre main roja no lo arregla |
| H2.S1.M3 | diagnostico de los rojos de frontend dev (dependabot; al 2026-12-25 abiertos #64, #70, #72, #73) | causa por check registrada | logs citados en evidencia | HECHO — S1 2026-12-25 (`../2026-12-25-s1-ci-filas/evidencia/dependabot-frontend.txt`): EXTERNAL. Los 12 checks rojos (3 por PR) nunca arrancaron: steps=0, sin runner, sin log (404), y la anotación de GitHub dice «The job was not started because recent account payments have failed or your spending limit needs to be increased». Lo destraba el dueño de la cuenta de PasanakuFrontend en Billing & plans; después, re-correr |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigacion |
|---|---|---|
| mirror.gcr.io no tiene alguna imagen | el job vuelve a fallar en el pull | comprobado por manifiesto antes del push |
| subir vite rompe el build de apps | Portal/Frontend en rojo | solo parche (8.2.5 / 8.3.7); CI lo ejercita |
| L1–L14 siguen rojos aunque #960 este verde | Pablo ve X en esos PR | se cierran en favor de #960 (decision de Pablo) |
