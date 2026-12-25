# Plan — Un retiro igual y reciente avisa antes de salir

- Fecha: 2026-12-25 · Servicio: `nucleo-financiero` 3.22.0 · Predecesor: [transferir a una sola persona](../2026-12-25-e1-transferir-a-una-sola-persona/PLAN.md) · Condición 181 (TEST)
- Resultado observable: quien vuelve a pedir el mismo retiro sin saber que el primero salió, lo ve antes de sacar plata dos veces.
- Kill-test: pedir dos veces el mismo retiro con claves distintas aparta el saldo dos veces.

## Hallazgos
- La clave de idempotencia cubre el reintento, pero una app que se cierra sin guardarla pide lo mismo con otra: para el servidor son dos retiros (`SolicitudDeRetiro`).
- `publicidad` no puede saber si una compra que se cortó dejó saldo apartado: `nucleo-financiero` solo contesta por la retención, y ella no llegó a conocerla.

## Diseño
1. Igual es: misma billetera, mismo importe y misma cuenta de destino. Avisa si el anterior sigue en camino, sin importar cuándo se pidió, o si se pagó y se pidió hace menos de diez minutos (la ventana con que la app avisa de un pago igual). Uno rechazado no cuenta: la plata volvió.
2. No se prohíbe: 422 AP-CU11-25 dice cuál es, y con `esOtro` sale. El código de seguridad no se gasta en el aviso.
3. Se mira con la billetera bloqueada y después de buscar la clave: el reintento con la misma clave sigue devolviendo su orden, y dos pedidos a la vez se ven.
4. Consulta de solo lectura para `publicidad`, por la compra. Sin saldo apartado contesta 200 con `existe: false`, para no confundirlo con una ruta que no existe. No dice el importe ni de quién es.

## Alcance
- IN: retiro de la persona, consulta de la compra, contrato aditivo.
- OUT: retiro del negocio (PRODUCCIÓN), las pantallas (E2) y lo que `publicidad` hace con la respuesta (E3).
- Ambigüedades: los diez minutos son los que ya usa la app; confirma el usuario.

## H1 — El retiro repetido se ve antes de salir
**CA:** Dado un retiro recién pedido, cuando se pide otro igual con otra clave, entonces no se aparta nada y se dice cuál es. **DoD:** los de abajo. **Estado:** EN CURSO

### H1.S1 — Servidor
**CA:** ídem. **DoD:** ídem. **Estado:** EN CURSO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Aviso y confirmación | Avisa una vez; con `esOtro` sale; seis a la vez dejan uno | `*CU11RetiroIgual*` | TODO |
| H1.S1.M2 | Consulta de la compra | La última, `existe: false` si no hay, 403 a cualquier otro | `*CU139RetencionDeCompra*`, `*PagoAlAliadoWeb*` | TODO |
| H1.S1.M3 | Regresión | 0 fallas | `nucleo-financiero`, `auditoria`, `testBarrido` | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Una app vieja no manda `esOtro` | No puede sacar dos retiros iguales en diez minutos, o con uno en camino | Ve el aviso; puede cambiar el importe o esperar |
