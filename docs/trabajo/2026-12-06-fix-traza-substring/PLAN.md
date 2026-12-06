# Plan — TEST_BUG TrazaWebTest R5-12 (aserción por subcadena)

- Fecha: 2026-12-06 · Repos: PasanakuBackend · Predecesor: CI del PR #637 (corrida 47611869479)
- Resultado observable: `TrazaWebTest#unIdQueNoEsUuidSeReemplaza` deja de fallar por azar cuando el UUID nuevo contiene el texto del cliente.
- Kill-test: con el cuerpo `{"traza":"6bb25f48-ba56-4abc-966b-ceb3a5a930cb"}` y el id «abc», la aserción vieja falla aunque el id no se propague.

## Alcance
- IN: solo `plataforma/comun-web/src/test/.../traza/TrazaWebTest.java`.
- OUT: código de producción (el filtro de traza está bien).

## H1 — La aserción compara el valor del campo, no una subcadena
**CA:** Dado un id de cliente que no es UUID, cuando llega, entonces la traza devuelta es un UUID nuevo, igual en cabecera y cuerpo, y distinta del id; una traza que contiene por azar el texto del cliente no hace fallar el test.
**DoD:** `./gradlew :plataforma:comun-web:webTest :plataforma:comun-web:check --rerun-tasks` en verde.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.M1 | Comparar `$.traza` por igualdad exacta | igual a la cabecera y distinto del id | webTest verde | HECHO |
| H1.M2 | Test determinista de la causa | la aserción vieja falla con la traza fija; la nueva pasa y sigue fallando si el id se propaga | webTest verde | HECHO |
