# Plan — Implementar lo que quedó abierto en siete planes del backoffice

- Fecha: 2026-12-08 · Repos: PasanakuBackend · Predecesor: 2026-12-08-cierre-backoffice-viejos
- Resultado observable: el vacío de una pantalla del backoffice puede decir por qué y qué hacer (`explicacionVacio`); las filas abiertas de siete planes quedan con estado honesto.
- Kill-test: `yarn ng test` de `packages/ui` con el spec nuevo en rojo si `explicacionVacio` no pinta el párrafo.

## Alcance
- IN: `packages/ui` EstadoDePantalla; estados de filas en los planes tableros-por-rol, backoffice-correccion-y-atlas, backoffice-carril-a, catalogo-de-metadata.
- OUT: `servicios/*` (no compilan sin PostgreSQL/Docker); textos de las ~49 pantallas.
- Ambigüedades: menú lateral fijo / sin «Inicio» / ≤8 pestañas ya cumplido (`apps/backoffice/src/app/nucleo/menu.spec.ts:13`); no se tocó.

## H1 — Implementación posible en esta máquina
**CA:** Dado `EstadoDePantalla` vacío, cuando se pasa `explicacionVacio`, entonces se muestra el porqué; sin pasarla, igual que antes.
**DoD:** spec de `packages/ui` en verde.
**Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Input `explicacionVacio` en `EstadoDePantalla` | Pinta el porqué; vacío no deja párrafo | `ng test` estado-de-pantalla + estado-vacio → 29 PASS | HECHO |
| H1.S1.M2 | Textos de vacío de ~49 pantallas + spec que los exija | `vacios-sin-explicacion.txt` = 0 | script de auditoría → 0 | A MEDIAS — cierre 2026-12-08: Qué anda: `EstadoDePantalla` acepta `explicacionVacio` y su spec pasa; el trabajo de redactar los vacíos está en #788 (abierto, `evidencia/H3-S3-M1-vacios.txt` en su rama). Qué no anda: en `dev` los ~49 textos siguen sin explicación (`vacios-sin-explicacion.txt`) y no hay spec que los exija. Qué falta exactamente: que entre #788 a `dev` y correr de nuevo el script de auditoría hasta 0. Dónde quedó: código solo en la rama de #788; esta rama no lo toca |
| H1.S1.M3 | POST HTTP `GOBIERNO_SESIONAR` (H9.S1.M4 del carril A) | Ruta responde 201/200, 403 sin permiso | `./gradlew :servicios:cumplimiento:test` | A MEDIAS — cierre 2026-12-08: Qué anda: la ruta `POST /cumplimiento/comites/sesiones` con permiso `GOBIERNO_SESIONAR` está en #788 (abierto; `evidencia/cierre-2026-12-08/h9-s1-m4-sesionar-comite.txt` en su rama). Qué no anda: no está en `dev`; el bloqueo de entorno de la fila ya no aplica (hoy hay PostgreSQL local y jOOQ genera). Qué falta exactamente: entrada de #788 a `dev` y `./gradlew :servicios:cumplimiento:test` allí. Dónde quedó: código solo en la rama de #788 |
| H1.S1.M4 | Filas BLOQUEADAS solo por TEST/pila → A MEDIAS con las 4 respuestas | `plan_status.py` sin BLOQUEADO por TEST | `python3 .claude/hooks/plan_status.py --root .` | HECHO |
