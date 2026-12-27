# Plan — Los eventos salen en el orden en que se escribieron (T1)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: ninguno
- Resultado observable: dos eventos seguidos de la misma persona se publican en el orden en que ocurrieron.
- Kill-test: emitir 50 eventos en una transacción y que salgan mezclados.

## Alcance
- IN: `Relevo.tomarTanda`, la hora que guarda `Outbox` y su prueba.
- OUT: columnas nuevas, el reintento de un evento fallido y los oyentes. Lo encontrado ahí se informa.
- Ambigüedades registradas: qué hacer con el orden entre reintentos y entre tópicos: a decidir por la orquestadora.

## H1 — El relevo respeta el orden
**CA:** Dados eventos escritos uno después de otro, cuando el relevo los publica, entonces salen en ese orden.
**DoD:** `:plataforma:comun-mensajeria:integrationTest` contra PostgreSQL real.
**Estado:** HECHO

### H1.S1 — Orden y desempate
**CA:** Ni la base ni dos eventos de una misma transacción cambian el orden.
**DoD:** `RelevoOrdenRepositorioTest`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Ordenar lo que devuelve `RETURNING` | 100 eventos salen por antigüedad | `RelevoOrdenRepositorioTest` → verde; sin el orden, rojo | HECHO |
| H1.S1.M2 | Desempatar los de una transacción | 50 eventos, 50 horas distintas, en orden | `RelevoOrdenRepositorioTest` → verde; con `now()`, rojo | HECHO |
| H1.S1.M3 | Informar reintentos y oyentes | Cada oyente de dinero, mora y cuenta, leído | tabla del reporte | HECHO |
