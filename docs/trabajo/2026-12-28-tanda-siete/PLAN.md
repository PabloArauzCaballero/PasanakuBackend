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
| H1.S1.M3 | Pruebas locales sobre la unión final | en verde | contratos, barrido, app, backoffice | A MEDIAS: barrido, web, formato, generados y verificadores en verde; app con 16 comparaciones de imagen que solo valen en Linux; backoffice y app pasaron en la primera CI; falta repetir todo sobre el último commit |
| H1.S1.M3a | Formato Dart de `idempotencia_por_intento_test.dart` | sin cambios pendientes | `dart format --output=none --set-exit-if-changed lib test` → 0 | HECHO |
| H1.S1.M3b | Revisión independiente de los arreglos | aprueba el SHA exacto | veredicto de la revisora sobre `354233443c..4ab43bba15` | HECHO |
| H1.S1.M3c | La guardia de Kong admite la espera larga del extracto y nada más | en producción arranca con `kong.desplegado.yml`; con otro código, no | CI paso 6k (`construir_produccion.sh ci`) en verde | A MEDIAS: la regla pasa 10 casos en un intérprete Lua y el generador sus 43 pruebas; falta la imagen real, que corre la CI |
| H1.S1.M3d | Rutas nuevas declaradas en las salidas de dinero | `SalidasDeDineroContratoTest` en verde | `./gradlew :plataforma:comun-pruebas:contractTest` | HECHO |
| H1.S1.M3e | Devolver y pagar una compra a la vez no se abrazan | la perdedora recibe AP-CU13-03 | `CU13ReclamoDeCompraCarreraTest`: sin el arreglo da AP-BD-05; con el, 5 de 5 en dos corridas | HECHO |
| H1.S1.M3f | `CU50Test.compensa` no depende de la fecha de hoy | en verde junto a sus vecinas | integracion dirigida: 177 pruebas, 0 fallas | HECHO |
| H1.S1.M4 | CI completa | en verde | corrida del PR | TODO |
| H1.S1.M5 | Fusionar | con visto bueno sobre el SHA | REST con `sha` | TODO |
