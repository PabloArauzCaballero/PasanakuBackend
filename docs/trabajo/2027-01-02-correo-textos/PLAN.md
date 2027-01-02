# Plan — textos del aviso de correo, reenvío, oyente, alarma de topes y pendientes

- Fecha: 2027-01-02 · Repo: PasanakuBackend · Predecesor: 2027-01-02-correo-sesiones (PR #1311)
- Resultado observable: quien sufre un cambio de correo ajeno recibe pasos que le sirven; quien no recibió el código puede
  pedir otro; agotar los topes de WhatsApp avisa en la campana.
- Kill-test: el texto del aviso sigue mandando a recuperar la contraseña por código.

## Alcance
- IN: los seis puntos del encargo. OUT: purga del outbox/Kafka, encender WhatsApp, la rama del #1311.
- Ambigüedades: «clave» se escribe «contraseña», que es como la llama la app.

## H1 — Aviso, reenvío y operación
**CA:** Dado un cambio de correo, un código que no llegó o un tope agotado, entonces la persona o el equipo saben qué hacer.
**DoD:** CI del PR en verde; cada prueba nueva vista en rojo en Actions. **Estado:** HECHO

### H1.S1 — Los seis puntos
**CA:** los de la tabla. **DoD:** el de cada fila. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Texto del aviso (JSON y SQL) | No manda a recuperar por código; en la app ≤300 | CU80CorreoCambiadoTest | HECHO |
| H1.S1.M2 | «¿No te llegó? Pedí otro» | Espera visible y luego un pedido nuevo | correo_de_cuenta_test.dart y captura | HECHO |
| H1.S1.M3 | Prueba del oyente | Repetido deja un aviso; mal formado no deja ninguno | CU80CorreoCambiadoKafkaTest | HECHO |
| H1.S1.M4 | Alarma de topes agotados | Suena al rechazar por tope; calla sin rechazos | ensayo_metricas.py (promtool) y CU01TopesDelCelularTest | HECHO |
| H1.S1.M5 | Lista antes de encender | Está en la guía | lectura | HECHO |
| H1.S1.M6 | Pendiente: cifrados en outbox y Kafka | Anotado con lo verificado | lectura | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El ensayo de métricas no corre hoy en CI | Puede traer casos viejos en rojo | Correrlo primero en la rama temporal |

## Agregado a mitad de camino
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M7 | La cuenta regresiva con movimiento reducido | No dice «en falta menos de 1 min» | correo_de_cuenta_test.dart | HECHO |
