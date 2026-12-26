# Plan — El retiro igual se explica y la app vieja se entera de que hay una nueva

- Fecha: 2026-12-26 · Repos afectados: este · Predecesor: `2026-12-26-e4-invitacion-que-no-se-creo`
- Resultado observable: quien repite un retiro lee por qué no se pidió otro; quien tiene la app anterior ve «Hay una versión nueva».
- Kill-test: contestar 422 `AP-CU11-25` y mirar si dice «Algo salió mal» u ofrece reintentar.

## Alcance
- IN: `AP-CU11-25` en la app; contrato de la app «3» en la app y en el gateway.
- OUT: confirmar «es otro retiro» (`esOtro`), que llega con la app de E2.
- Ambigüedades registradas: ninguna.

## H1 — Las dos cosas del paso 1
**CA:** los dos resultados observables. **DoD:** las filas de abajo. **Estado:** HECHO

### H1.S1 — App y gateway
**CA:** el de H1. **DoD:** las filas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `AP-CU11-25` con texto, como rechazo seguro y sin reintentar | Un solo pedido; se conserva el monto | `flutter test test/widget/pantalla_retirar_segundo_factor_test.dart test/unidad` → verde | HECHO |
| H1.S1.M2 | Mirar ese aviso en claro y oscuro | Se lee entero | capturas miradas | HECHO |
| H1.S1.M3 | Contrato «3» en la app y en el gateway | Los dos dicen lo mismo | `python3 scripts/test_generar_gateway.py` → verde | HECHO |
| H1.S1.M4 | El aviso se va al empezar otro intento o ir a cambiar la cuenta, y se releen retiros y saldo (R2) | Cada cosa con su prueba | `flutter test test/widget/pantalla_retirar_segundo_factor_test.dart` → verde | HECHO |

`SIMULACION-65`: el servidor es un doble declarado. Correcto: el retiro se pide. Límite: respuesta cortada, que se reintenta con la misma clave. Inválido: 422 `AP-CU11-25`, que no se reintenta.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Subir el contrato de un solo lado | Nadie ve el aviso, o lo ve quien ya actualizó | Una prueba compara los dos valores |
