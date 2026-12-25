# Plan — Las imágenes del backoffice y de la web no se construyen en TEST

- Fecha: 2026-12-07 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-06-autodespliegue-pipefail` (destapó el fallo al reconstruir los fronts)
- Resultado observable: el host de TEST construye `aportaya/backoffice:test` y `aportaya/web:test` desde la rama `test`.
- Kill-test: `docker build -f apps/backoffice/docker/Dockerfile.backoffice .` falla en `yarn install --immutable` con YN0028 por `@aportaya/chat-socios` / `@aportaya/portal-socios`.

## Hallazgos
- Log del host (2026-12-07T01:07): las dos construcciones `docker` fallan en `yarn install --immutable`: YN0028 quitaría del lockfile `@aportaya/chat-socios@workspace:packages/chat-socios` y `@aportaya/portal-socios@workspace:apps/portal-socios`.
- `package.json` raíz: workspaces `apps/*` y `packages/*`. Los dos Dockerfile copian una lista fija; faltan exactamente esos dos (comparación de directorios con `package.json` contra las líneas `COPY`).
- Ni `apps/backoffice/src` ni `apps/web/src` importan `@aportaya/chat-socios`: alcanza su `package.json`, como `apps/movil` y `packages/diseno_flutter`.

## Alcance
- IN: dos líneas `COPY …/package.json` en `apps/backoffice/docker/Dockerfile.backoffice` y `apps/web/docker/Dockerfile.web`.
- OUT: `reconstruir-si-cambio.sh` (los fronts no consumen esos paquetes: un cambio solo en ellos no tiene por qué reconstruirlos); el portal de socios en TEST (no tiene imagen ni despliegue todavía).
- Ambigüedades: ninguna.

## H1 — Los fronts se construyen en TEST
**CA:** Dado el árbol de `dev`, cuando se construyen las dos imágenes, entonces `yarn install --immutable` pasa y el build de Angular termina.
**DoD:** `docker build` de las dos imágenes con salida 0 (tag de verificación, sin pisar las de TEST).
**Estado:** HECHO

### H1.S1 — Dockerfiles
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Copiar `apps/portal-socios/package.json` y `packages/chat-socios/package.json` en los dos Dockerfile | ningún workspace con `package.json` queda sin su `COPY` | bucle de comparación workspaces ↔ `COPY` → 0 FALTA (evidencia/workspaces.txt) | HECHO — 0 FALTA en los dos Dockerfile |
| H1.S1.M2 | Construir las dos imágenes | exit 0 | `docker build -f apps/backoffice/docker/Dockerfile.backoffice -t aportaya/backoffice:verif .` y lo mismo con web (evidencia/build-*.txt) | HECHO — construidas por el autodespliegue en el host (no con tag `verif`): `aportaya/backoffice:test` 46263624e1d3 y `aportaya/web:test` e5879942a226, corrida «listo en 551ffc8», contenedores recreados y 200 (`evidencia/despliegue-551ffc8.txt`) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Construir en el host con el autodespliegue corriendo | carga y builds que se pisan | se verifica en la Mac, no en el host |
