> **AVANCE: 2 / 2 — 100,0 %.**

# Reporte — Las imágenes del backoffice y de la web no se construyen en TEST

- Fecha: 2026-12-07 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/fronts-docker-workspaces`
- Peldaño de evidencia alcanzado: `WRITTEN` para los Dockerfile (cobertura de workspaces verificada); build y despliegue `VERIFIED` en TEST (551ffc8).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Los dos Dockerfile copian el `package.json` de todos los workspaces | bucle workspaces ↔ `COPY` | PASS — 0 FALTA · `evidencia/workspaces.txt` |
| H1.S1.M2 | Las dos imágenes se construyen y sirven | autodespliegue de 551ffc8 + `curl` | PASS — imágenes nuevas en los contenedores, 200 · `evidencia/despliegue-551ffc8.txt` |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
- `evidencia/workspaces.txt`
- `evidencia/despliegue-551ffc8.txt`

## No cubierto
- El build no se corrió con el tag `verif` del DoD: lo corrió el autodespliegue con el tag `test` (mismo Dockerfile, mismo host).

## Desvíos del plan
- El build se verifica en el host y no en la Mac: `clientes/angular` no está versionado y en la Mac solo hay `publicidad`.

## Riesgos residuales
- Si se agrega un workspace nuevo sin su `COPY`, el `yarn install --immutable` vuelve a romper el build.

## Decisiones y ambigüedades
- Solo `package.json` (no el paquete entero): ninguno de los dos fronts importa `@aportaya/chat-socios`.
