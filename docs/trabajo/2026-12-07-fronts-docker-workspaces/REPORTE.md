> **AVANCE: 1 / 2 — 50,0 %.**

# Reporte — Las imágenes del backoffice y de la web no se construyen en TEST

- Fecha: 2026-12-07 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/fronts-docker-workspaces`
- Peldaño de evidencia alcanzado: `WRITTEN` para los Dockerfile (cobertura de workspaces verificada); el build está pendiente.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Los dos Dockerfile copian el `package.json` de todos los workspaces | bucle workspaces ↔ `COPY` | PASS — 0 FALTA · `evidencia/workspaces.txt` |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M2 | TODO | construir en el host de TEST (tiene los clientes Angular generados; en la Mac no están versionados) cuando termine el autodespliegue en curso, con tag de verificación |

## Evidencia
- `evidencia/workspaces.txt`

## No cubierto
- El build completo todavía no corrió.

## Desvíos del plan
- El build se verifica en el host y no en la Mac: `clientes/angular` no está versionado y en la Mac solo hay `publicidad`.

## Riesgos residuales
- Hasta que entre a `test`, el autodespliegue sigue sin poder reconstruir esas dos imágenes y TEST sirve las anteriores.

## Decisiones y ambigüedades
- Solo `package.json` (no el paquete entero): ninguno de los dos fronts importa `@aportaya/chat-socios`.
