# Reporte — GHSA-3924-r96c-gp9w (minimatch 11.0.9)

> **AVANCE: 2 / 3 — 66,7 %.**

- Fecha: 2026-12-06 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/osv-dev-ghsa-3924-r96c-gp9w`
- Peldaño de evidencia alcanzado: `TESTED` parcial (OSV local en verde, install inmutable y lint verdes). No se declara `VERIFIED`: falta la CI del PR y el typecheck/test de web y backoffice.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `yarn.lock`: minimatch@npm:^11.0.1 pasa de 11.0.9 a 11.0.10 (solo ese bloque; sin cambio en package.json) | `yarn up -R minimatch` | PASS, `git diff --stat`: 1 archivo, 3+/3- |
| H1.S1.M2 | OSV local: antes GHSA-3924-r96c-gp9w (CVSS 3.7) en 11.0.9; después «No issues found» con `--config=.github/osv-scanner.toml` | `osv-scanner scan source --offline-vulnerabilities -L yarn.lock` | PASS, `evidencia/osv-local.txt` |

## A medias
### H1.S1.M3 — install inmutable, lint, typecheck, tests
- Qué anda: `yarn install --immutable` exit 0; `turbo run lint` en 7 paquetes JS, 8/8 tareas OK («TODO OK»); typecheck y `test:front` pasan en `ui`, `dominio-cliente`, `simulado`, `tokens`, `tutoriales`.
- Qué no anda: `typecheck` y `test:front` de `@aportaya/web` y `@aportaya/backoffice` fallan con TS2307 (`clientes/angular/{grupos,tarifas,transparencia}` inexistentes). Clase `ENVIRONMENT`: esos clientes están en `.gitignore` y los genera la CI; aquí no se pueden generar. No lo causa este cambio (solo toca `yarn.lock`), pero no lo demostré corriendo contra `dev` limpio con clientes.
- Qué falta exactamente: que la CI del PR corra esos dos paquetes con clientes generados. Lint de Flutter (`dart`) tampoco corrió aquí (`command not found: dart`), ENVIRONMENT.
- Dónde quedó: rama pusheada, compila el lockfile (`--immutable` OK).

## Pendiente
Ninguna.

## Evidencia
`evidencia/osv-local.txt`, `install-immutable.txt`, `lint.txt`, `typecheck.txt`, `test-front.txt`, `typecheck-web-backoffice-environment.txt`.
Nota: OSV corrió con la base offline porque `api.osv.dev` está bloqueado en este entorno; CI usa osv-scanner-action v2.7.0 en línea.

## No cubierto
- Tests y typecheck de web/backoffice con clientes generados; lint Dart; el job `osv-scan` real de CI.
- Comportamiento en runtime de minimatch 11.0.10 más allá de lint/typecheck (cambio de parche).

## Desvíos del plan
Se usó un worktree aparte porque el árbol principal tenía `gradlew.bat` con cambio de fin de línea (CRLF), que no toqué.

## Riesgos residuales
Ninguno propio. Aviso: `.github/osv-scanner.toml` tiene 4 ignores sin uso según osv-scanner (incluye GHSA-vfj7-8cjw-p6xm); no se tocó (fuera de alcance; limpieza posible aparte).

## Decisiones y ambigüedades
- Se subió dentro del rango existente (`^11.0.1`) en vez de agregar `resolutions`; el advisory no se silencia. No hay `DECISION_REQUIRED`.
- #552 (dependabot) solo sube la acción de OSV 2.7.0→2.7.1; no arregla este hallazgo.
