# Plan — Volver a asentar hechos viejos que Kafka ya no guarda

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: el reproceso de la cola muerta (R12-02)
- Resultado observable: si el consumo de asientos estuvo apagado más tiempo del que Kafka guarda los mensajes, operaciones vuelve a mandar esos hechos desde la bandeja de salida, el mayor los asienta una vez y a nadie le llega un aviso viejo.
- Kill-test: con el mensaje original ya borrado de Kafka, el asiento sigue faltando después de correr la herramienta.

## Alcance
- IN: proceso de una vez en `entregas`, `garantia` y `tarifas`; un tema propio por tipo (`<tema>.atrasados`) que solo leen los tres oyentes de asientos de `nucleo-financiero`; tabla de corridas; procedimiento.
- OUT: decidir en qué período contable se asienta un hecho viejo; el ensayo en servidor (D1); reponer hechos que nunca se escribieron en la bandeja.
- Ambigüedades: el asiento de un hecho viejo queda con la fecha en que se asienta. Supuesto: es lo correcto si el período original ya cerró. Lo confirma contabilidad.

## H1 — Lo que Kafka ya no guarda llega al mayor una sola vez
**CA:** Dado un hecho publicado cuyo mensaje venció, cuando operaciones lo reenvía, entonces se asienta una vez, y repetirlo o cortarlo a la mitad no lo duplica ni lo pierde.
**DoD:** pruebas con Kafka y base reales en verde y sabotajes en rojo.
**Estado:** HECHO

### H1.S1 — Herramienta y oyentes
**CA:** ídem H1. **DoD:** `integrationTest` de comun-mensajeria y de nucleo. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Contar sin escribir, y publicar solo si se confirma el número | un número distinto no publica nada | `ReenvioDeAtrasadosRepositorioTest` → verde | HECHO |
| H1.S1.M2 | Mensaje vencido de verdad | el original ya no está en Kafka y el reenviado sí, con las mismas cabeceras | ídem → verde | HECHO |
| H1.S1.M3 | Cortada a la mitad y repetida | sigue donde quedó; no falta ninguno | ídem → verde | HECHO |
| H1.S1.M4 | Solo los oyentes de asientos leen esos temas | ningún otro oyente del repositorio | `AtrasadosContratoTest` → verde | HECHO |
| H1.S1.M5 | De punta a punta en nucleo | un asiento por hecho; el ya asentado no se repite | `CU24AtrasadosKafkaTest` → verde | HECHO |

### H1.S2 — Rastro y procedimiento
**CA:** queda quién, por qué, cuántos y hasta dónde llegó. **DoD:** esquema y runbook. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Tabla `corrida_de_atrasados` en los tres esquemas | base existente = base nueva | `esquema_sobre_base_existente.sh` → iguales | HECHO |
| H1.S2.M2 | Procedimiento y temas provisionados | `listar_topicos.py` los incluye con su `.DLT` | comando → 9 y 9 | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Duplicar un asiento | descuadre | mismo `event_id`; `evento_consumido` decide |
| Aviso viejo a una persona | confusión | tema propio que notificaciones y transparencia no leen |
| Una reversa llega antes que su original | se rechaza | orden por fecha, reintentos y cola muerta |
