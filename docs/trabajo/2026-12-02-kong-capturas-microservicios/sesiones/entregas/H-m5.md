# Entrega — Lote H, H1.S3.M5 (guía de re-clonado)

> **AVANCE del encargo: 0 / 1 microtareas HECHO.** H1.S3.M5 queda `A MEDIAS`: la guía está escrita y sus comandos probados en sandbox; falta el ticket a GitHub Support.

- Fecha: 2026-12-05 · Rama: `claude/kong-h1s3m5-guia` (desde `origin/dev` 8065be4dd) · Sesión programada de nube
- Peldaño: `TESTED` para los comandos git de la guía (sandbox sintético). La guía real no se ejerció en las 5 máquinas (la reescritura no ocurrió).
- `PLAN.md` **no** se editó (es del orquestador). Este archivo lleva el estado.

## Completado
ninguna microtarea completa (ver A medias).

## A medias
### H1.S3.M5 — Guía de re-clonado + pedido a GitHub Support (AMB-4)
- Qué anda: [GUIA-RECLONADO.md](../../GUIA-RECLONADO.md) escrita: comprobación previa (status, stash, ramas sin remoto, commits fuera de los remotos, worktrees, ignorados), respaldo (stash, bundle, format-patch, push deshabilitado, renombrado), re-clonado de `origin` y `frontend-mirror`, rescate con `git am --3way`, verificación (fsck, log, count-objects, blob removido), macOS, Windows y lista de chequeo por máquina. Cada comando git se ejecutó en un sandbox sintético (70 + 14 invocaciones) con la salida en [evidencia/H1.S3.M5.txt](../../evidencia/H1.S3.M5.txt).
- Qué no anda: el ticket a GitHub Support por `refs/pull/*` no está abierto (es una acción hacia afuera con la cuenta de Pablo y solo tiene sentido después de H1.S3.M4). La guía trae el borrador (§8).
- Qué falta exactamente: (1) tras H1.S3.M4, Pablo abre el ticket con el borrador de la §8 y el orquestador anota el número en el PLAN; (2) completar los nombres de las 5 máquinas en la §7; (3) si H1.S3.M3 usa otros patrones que `docs/trabajo/*/evidencia/*.png`, ajustar §4.1 y §5.
- Dónde quedó: rama `claude/kong-h1s3m5-guia`; solo documentación (`GUIA-RECLONADO.md`, `evidencia/H1.S3.M5.txt`, este archivo). No hay código.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S3.M1–M4 | TODO (no se tocaron) | `DECISION_REQUIRED`/acción destructiva sobre algo compartido: 0 PRs vivos + OK explícito de Pablo en el momento |

## No cubierto
- macOS y Windows reales: el sandbox fue Linux con git 2.43.0. `core.longpaths` (Git for Windows) y PowerShell no se probaron.
- El repo real (~700 MB de pack): no se midió el tiempo ni el disco del bundle.
- Credenciales HTTPS/SSH de cada máquina.
- La reescritura se simuló con `git filter-repo` 2.47.0 **solo dentro del sandbox**; nada se forzó en los remotos reales.

## Desvíos del plan
- El relevo `sesiones/RELEVO-2026-12-04.md` no está en `dev`: se leyó desde la rama `pablo/plataforma/kong-capturas-microservicios`.
- El estado va acá y no en el PLAN, por la regla del ejecutor (`sesiones/EJECUTOR.md`, punto 3) y el pedido de la tarea.

## Riesgos residuales
- Un push desde un clon viejo re-sube las capturas: mitigado en la guía con `remote set-url --push` (probado), pero depende de que se siga en las 5 máquinas.
- `git pull` en un clon viejo: en el sandbox se rechazó por historias sin relación; en el repo real, si el commit raíz no cambia, el merge se haría. La guía lo prohíbe.

## Decisiones y ambigüedades
- Nombres de las 5 máquinas: desconocidos (el relevo solo nombra la Mac del orquestador). Se dejó la tabla con columnas a completar. Confirmar con Pablo.
- URL de `frontend-mirror`: no se infirió; la guía pide anotarla con `git remote get-url frontend-mirror`. Confirmar con Pablo el nombre exacto de PasanakuFrontend para el ticket.
- Hallazgo fuera de alcance (anotado, no arreglado): en un clon fresco `gradlew.bat` aparece modificado por `.gitattributes` (`text eol=crlf`).
