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
| H1.S1.M2 | Textos de vacío de ~49 pantallas + spec que los exija | `vacios-sin-explicacion.txt` = 0 | script de auditoría → 0 | A MEDIAS — 2026-12-09 (revisado contra `dev` 34ae2339e, con #788 ya dentro): Qué anda: `ap-listado` (por donde pasan las tablas por cursor) ya no deja el vacío mudo: sin `explicacionVacio` deduce el porqué por motivo (`estado-vacio.ts`: «Todavía no hay nada acá.», «Con estos filtros no aparece nada.», «Tu rol no puede ver esta información.») y el spec «vacío nunca mudo por cada motivo» existe y pasa (`evidencia/H3-S3-M1-vacios.txt` de backoffice-correccion-y-atlas, 30 tests). Qué no anda: la deducción es genérica y para `sinDatos` no ofrece qué hacer (`ACCION.sinDatos = undefined`); los ~49 sitios de `evidencia/impl-2026-12-08/vacios-sin-explicacion.txt` siguen sin un porqué específico de su pantalla, y no hay spec que exija ese texto por pantalla. Qué falta exactamente: redactar el porqué y la acción de cada una de las ~49 pantallas (contenido de producto por pantalla, a revisar con quien conoce cada flujo) y un spec que recorra las rutas y falle si un vacío no trae `explicacionVacio`; luego el script de auditoría → 0. Dónde quedó: sin cambios de código en esta rama.
| H1.S1.M3 | POST HTTP `GOBIERNO_SESIONAR` (H9.S1.M4 del carril A) | Ruta responde 201/200, 403 sin permiso | `./gradlew :servicios:cumplimiento:test` | HECHO — 2026-12-09 (D17 no aplica; #788 ya en `dev` 34ae2339e): `./gradlew :servicios:cumplimiento:webTest --tests '*SesionDeComiteWebTest*'` rc=0, 6/6 (201, 200 en reintento, 403 sin GOBIERNO_SESIONAR, 401, 400, 422 AP-CU94-01); `evidencia/H1S1M3-sesionar-comite.txt`. No cubierto: suite completa del módulo (la corrió #788 en su rama).
| H1.S1.M4 | Filas BLOQUEADAS solo por TEST/pila → A MEDIAS con las 4 respuestas | `plan_status.py` sin BLOQUEADO por TEST | `python3 .claude/hooks/plan_status.py --root .` | HECHO |
