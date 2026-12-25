# Plan — Las fechas que la app manda en la consulta

- Fecha: 2026-12-25 · Repos afectados: este · Predecesor: `2026-12-25-e5-soporte` (lo encontró la revisora R3 en «Mis reclamos»)
- Resultado observable: el Extracto de la billetera se puede emitir desde la app, y toda pantalla que pagine por fecha trae la página siguiente.
- Kill-test: pedir el extracto con el cliente generado y mirar la URL: si dice `desde=2026-12-01%2000:00:00.000`, el servidor contesta 400.

## Alcance
- IN: la plantilla con la que el generador del cliente Dart escribe un parámetro de consulta o de ruta, y su prueba.
- OUT: las pantallas, los contratos, el cliente Angular y las fechas dentro del cuerpo de un pedido.
- Ambigüedades registradas: ninguna.

## H1 — Una fecha sale como la espera el contrato
**CA:** Dado un parámetro `format: date` o `date-time`, cuando la app lo manda, entonces sale como un día o como un instante ISO-8601 en UTC, sin correrse por la zona del teléfono.
**DoD:** prueba roja sin el cambio y verde con él; los dos servidores reales lo aceptan; suite de la app.
**Estado:** HECHO

### H1.S1 — El generador
**CA:** el formato sale del contrato, en un solo lugar. **DoD:** ídem. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir contra los servidores reales | 400 `AP-VAL-02` con lo que sale hoy | `curl` a `nucleo-financiero` y `cumplimiento` | HECHO |
| H1.S1.M2 | Prueba que compara el texto crudo que sale por la red | roja sin el arreglo | `flutter test test/contrato/fechas_en_la_consulta_test.dart` | HECHO |
| H1.S1.M3 | Plantilla `query_param` propia | la prueba pasa en UTC, La Paz y Tokio, y en los clientes cambian solo esas líneas | ídem con `TZ`, y `diff` de los clientes | HECHO |
| H1.S1.M4 | Listar las pantallas afectadas | cada operación con fecha en la consulta, usada por la app | búsqueda en contratos y `apps/movil/lib` | HECHO |
| H1.S1.M5 | Regresión de la app | todo en verde | `test:front`, como en el CI | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un día elegido en La Paz se corre al pasar a UTC | extracto de otro período | un `date` sale con el día que se eligió, sin convertir; prueba en tres zonas |
