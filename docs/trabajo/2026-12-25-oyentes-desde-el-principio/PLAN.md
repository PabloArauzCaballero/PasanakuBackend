# Plan — Un oyente nuevo no pierde lo que ya se publicó (condición 124)

- Fecha: 2026-12-25 · Rama: `claude/e6-observabilidad-proveedores-20261225-h19`, desde dev · Predecesor: hallazgo de R3 en #1092
- Resultado observable: si un servicio publica algo antes de que otro empiece a escucharlo por primera vez, ese aviso se procesa igual, una vez.
- Kill-test: publicar un evento, arrancar `garantia` y ver que no lo procesó. Hoy pasa eso.

## Alcance
- IN: `auditoria`, `conversaciones`, `entregas`, `garantia`, `publicidad` y `transparencia`; un control de CI; el oyente de cuotas en mora.
- OUT: los seis servicios que ya leen desde el principio. Los oyentes nuevos de E7, E11, E14 y E15: los revisan ellas con esta tabla.

## Hechos
| Hecho | Dónde |
|---|---|
| Sin `auto-offset-reset`, Kafka usa `latest`: un grupo nuevo empieza al final | seis `application.yml` |
| Un grupo que ya corre no cambia: retoma donde quedó | Kafka |
| Kafka guarda 7 días (valor por omisión, nadie lo cambia): esa es la historia máxima que se relee | `docker-compose.coolify.yml` |
| El aviso en vivo del chat usa un grupo por contenedor y pide `latest` a propósito | `ConsumidorDeEventosPublicadosKafka` |

## Decisión sobre la historia vieja
Al único oyente que podía dañar a alguien, el de cuotas en mora, no le puse un corte por fecha: perdería a quien entró en mora durante una caída larga. En su lugar le pregunta a `aportes` cuánto se debe **hoy** y no abre expediente si ya se pagó.

## H1 — Ningún aviso se pierde en el primer arranque
**CA:** Dado un evento publicado antes del primer arranque, cuando el servicio arranca, entonces lo procesa una sola vez. **DoD:** abajo. **Estado:** HECHO

SIMULACION-65 (los oyentes nuevos de otras ramas no están en dev): aceptado = evento anterior al arranque. limite = el mismo evento dos veces. invalido = cuota que ya se pagó, `aportes` sin responder.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Prueba real por servicio | Publicar, arrancar y procesar una vez | rojo sin el cambio, verde con él | HECHO |
| H1.S1.M2 | `earliest` en los seis | Los seis lo fijan | la misma prueba | HECHO |
| H1.S1.M3 | Mora: preguntar la deuda de hoy | Pagada: no abre. Sin respuesta: reintenta | prueba con base | HECHO |
| H1.S1.M4 | Control de CI | Falla si un servicio con oyentes no lo fija, o si un oyente pide `latest` sin estar anotado | prueba de contrato | HECHO |
| H1.S1.M5 | Tabla de los 16 oyentes, suites, guardias, reporte | En verde | suites | HECHO |
