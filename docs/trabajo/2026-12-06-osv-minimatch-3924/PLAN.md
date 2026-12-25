# Plan — GHSA-3924-r96c-gp9w (minimatch 11.0.9) rojo de OSV en PRs del marketplace

- Fecha: 2026-12-06 · Repos: PasanakuBackend · Predecesor: `docs/trabajo/2026-12-04-osv-ghsa-549f` (patrón de `.github/osv-scanner.toml`)
- Resultado observable: `osv-scan` deja de fallar por minimatch en `dev` y en los PRs #633, #640, #641.
- Kill-test: `osv-scanner scan source -L yarn.lock` sigue listando GHSA-3924-r96c-gp9w.

## Alcance
- IN: `yarn.lock` (minimatch 11.0.9 → 11.0.10, dentro del rango `^11.0.1` ya declarado por `@typescript-eslint/typescript-estree`).
- OUT: excepciones en `osv-scanner.toml` (no se silencia: hay versión corregida), `ci.yml`, PR dependabot #552 (acción OSV, no relacionado), el ignore sin uso GHSA-vfj7-8cjw-p6xm (se anota, no se toca).
- Ambigüedades: ninguna.

## H1 — minimatch corregido
**CA:** Dado `yarn.lock` de `dev`, cuando corre OSV-Scanner, entonces no reporta GHSA-3924-r96c-gp9w y el frontend sigue construyendo y linteando.
**DoD:** osv-scanner sobre yarn.lock sin hallazgo; `yarn install --immutable` exit 0; typecheck/lint del frontend en verde.
**Estado:** A MEDIAS (CI del PR pendiente)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Subir minimatch ^11.0.1 a 11.0.10 en el lockfile | lock resuelve 11.0.10 | `git diff yarn.lock` | HECHO — `git diff yarn.lock`: 3 líneas, 11.0.9→11.0.10 |
| H1.S1.M2 | Escaneo OSV local | sin GHSA-3924 | `osv-scanner scan source -L yarn.lock` | HECHO — `evidencia/osv-local.txt`: antes 1 hallazgo, después «No issues found» | |
| H1.S1.M3 | Install inmutable + lint/typecheck | exit 0 | `yarn install --immutable`, lint | HECHO — lo bloqueado por entorno en la Mac lo corrió la CI de dev en 460441b16 (contiene #664): f0c `yarn install --immutable`, f1 lint y tipos, f2 test:front, f3 test:a11y y f4 build en success · `evidencia/ci-frontend-dev.txt` | |
