# Plan — séptima tanda a `dev`

- Fecha: 2026-12-28 · Repos: PasanakuBackend · Predecesor: `2026-12-27-tanda-seis`
- Resultado observable: `dev` contiene, en una sola unión, lo aprobado de la séptima.
- Kill-test: `git merge-base --is-ancestor <sha> origin/dev` para cada punta de la lista.

## Alcance
- IN: unir las puntas que pasa la coordinadora, resolver choques con las dos partes, regenerar y probar.
- OUT: `test`, `main`, fusionar sin visto bueno, cambios de comportamiento (van a la sesión dueña).

## H1 — La unión llega a `dev`
**CA:** Dado las puntas aprobadas, cuando se fusiona, entonces `dev` queda con todas y en verde.
**DoD:** verificadores, compilación, contratos, barrido, pruebas de app y backoffice, CI completa.
**Estado:** EN CURSO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Unir las puntas | sin marcas de choque | `git grep -E "^(<<<<<<< )"` vacío | HECHO |
| H1.S1.M2 | Compilar | compila todo | `./gradlew testClasses` | HECHO |
| H1.S1.M3 | Pruebas locales sobre la unión final | en verde | contratos, barrido, app, backoffice | EN CURSO |
| H1.S1.M4 | CI completa | en verde | corrida del PR | TODO |
| H1.S1.M5 | Fusionar | con visto bueno sobre el SHA | REST con `sha` | TODO |
