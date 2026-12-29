# Plan — `tar` 8.1.6 y `node-gyp` 13.2.0

- Fecha: 2026-12-29 · Repos: PasanakuBackend · Predecesor: `2026-12-28-tanda-siete`
- Resultado observable: el control de dependencias vulnerables vuelve a verde en `dev` y en todos los PR.
- Kill-test: OSV-Scanner sigue nombrando `tar`.

## Alcance
- IN: `tar` y `node-gyp`, su único consumidor: la resolución en `package.json` y sus dos entradas en `yarn.lock`.
- OUT: cualquier otra dependencia.
- Ambigüedades registradas: ninguna.

## H1 — Sin avisos sobre `tar`
**CA:** Dado el lockfile de `dev`, cuando corre OSV-Scanner, entonces no hay avisos sin tratar.
**DoD:** CI completa en verde.
**Estado:** EN CURSO: falta la CI

### H1.S1 — Subir la versión
**CA:** `tar` queda en una versión sin avisos. **DoD:** consulta a OSV y CI. **Estado:** EN CURSO: falta la CI

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Resolver `tar` a 8.1.6 | solo cambian `tar` y `node-gyp` | `git diff origin/dev -- package.json yarn.lock` | HECHO |
| H1.S1.M2 | 8.1.6 no tiene avisos | lista vacía | `POST api.osv.dev/v1/query` | HECHO |
| H1.S1.M2a | `node-gyp` descarga las cabeceras con `tar` 8 (lo halló la revisora) | aparece `node_api.h` | `node-gyp install --devdir=<carpeta>` con 13.0.1 y con 13.2.0 | HECHO |
| H1.S1.M3 | La CI pasa | en verde | corrida del PR | TODO |
