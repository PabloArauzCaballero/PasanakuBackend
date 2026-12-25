# Plan — Ninguna prueba unitaria paga el primer uso de una herramienta dentro de sus 5 s

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `MockitoAlAbrirLaSesion`
- Resultado observable: el CI deja de caer por tiempo en pruebas sin ninguna comparación fallida.
- Kill-test: con la CPU de la prueba al 40 % de un núcleo, `InterruptoresEstrictosTest` pasa de 5 s.

## Alcance
- IN: pagar esa carga una vez por JVM, al abrir la sesión de JUnit. OUT: plazos, reintentos y las pruebas de cada dueña: no se tocan.

## H1 — El primer uso queda fuera del cronómetro
**CA:** Dada la CPU repartida, cuando corre la primera prueba de un módulo, entonces no paga la carga de Spring, jOOQ ni el cliente HTTP.
**DoD:** las cuatro clases que cayeron, en rojo antes y en verde después, con la misma limitación. **Estado:** HECHO

### H1.S1 — Calentamiento
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir en rojo | cae la misma prueba que en CI | corrida limitada → `TimeoutException` en `ajenos()` | HECHO |
| H1.S1.M2 | Spring (`SpringAlAbrirLaSesion`) | 40 % y 25 % en verde | `evidencia/tiempos.txt` | HECHO |
| H1.S1.M3 | jOOQ, dobles y HTTP (`LoComunAlAbrirLaSesion`) | las otras tres en verde | `evidencia/tiempos.txt` | HECHO |
| H1.S1.M4 | Que no deje de calentar sin aviso | una prueba por cada uno | `*AlAbrirLaSesionTest` → verde | HECHO |
