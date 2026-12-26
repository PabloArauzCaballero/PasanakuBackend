> **AVANCE: 9 / 9 — 100 %.**

# Reporte — A quien le aceptan el descargo no se le cobra el recargo (condición 261)

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h31`, sobre la última unión `c6bdf535b`
- Peldaño de evidencia alcanzado: `VERIFIED` en `aportes`, `garantia` y `nucleo-financiero`; `TESTED` en el aviso a la persona; `VERIFIED_FUNCTIONAL_ONLY` no aplica: la pantalla se miró en tres tamaños y dos temas, con backend simulado. Falta el CI.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Aceptar el descargo o la apelación publica `garantia.atraso_desestimado`, uno por expediente; rechazarlos no | `CU25AtrasoDesestimadoTest` | PASS |
| H1.S1.M2 | Los aceptados antes de este cambio se publican solos, una vez, aunque `garantia` se reinicie | ídem y recorrido, paso 0 | PASS |
| H1.S2.M1 | El recargo impago queda `ANULADO`, deja de figurar en lo que debe y no frena la salida del grupo | `CU21RecargoPorDescargoTest` | PASS |
| H1.S2.M2 | La corrida diaria no lo vuelve a crear, ni si el aviso llega antes que el recargo | ídem | PASS |
| H1.S2.M3 | Pagar y anular a la vez: gana uno solo. Pago parcial o esperando el débito: lo pagado queda por devolver | ídem | PASS |
| H1.S2.M4 | Tesorería pide la devolución y otra persona la aprueba; quien pide no aprueba | `CU19DevolverRecargoTest`, `RecargosPorDevolverWebTest`, recorrido B | PASS |
| H1.S3.M1 | Un aviso por recargo, con el importe | `AvisosQueFaltabanRepositorioTest` | PASS |
| H1.S3.M2 | Pestaña «Recargos por devolver» en Operación › Pagos sin aplicar | `recargos-por-devolver.spec.ts`, prueba visual | PASS |
| H1.S3.M3 | Recorrido real y consulta de solo lectura para el pase | [recorrido-despues.txt](./evidencia/recorrido-despues.txt) | PASS |

## A medias
Ninguna.

## Pendiente
Ninguna de esta condición. La devolución automática y el expediente anulado por error nuestro son la condición 263 (PRODUCCIÓN).

## Evidencia
- [recorrido-antes.txt](./evidencia/recorrido-antes.txt): con la versión anterior, la billetera queda en Bs 990 y no hay reembolso.
- [recorrido-despues.txt](./evidencia/recorrido-despues.txt): `aportes`, `garantia`, `grupos` y `nucleo-financiero` reales, con Kafka y PostgreSQL.
```text
garantia:       unidad 178/0 · web 110/0 · integración 312/0 · contratos 8/0 · barrido 2/0
aportes:        unidad 137/0 · web 172/0 · integración 489/0 · contratos 7/0 · barrido 4/0
notificaciones: unidad 214/0 · web 98/0 · integración 384/0 · barrido 1 falla, de la base
prueba visual:  60/60 · esquema desde test 3e2d52360: OK, dos veces, sin perder filas
```
- Capturas: se miraron en local; no se versionan ni se publicaron.

**Dinero (91.6).** Asientos: generar el recargo no deja asiento, así que anular el impago no necesita contra-asiento. El pagado lo lleva en su devolución: en el recorrido,
2.1.01 y 2.1.02 suman lo mismo al debe y al haber. Idempotencia: el mismo evento dos veces y dos corridas diarias dejan un recargo y un aviso; la misma clave devuelve el
mismo pedido. Cuadre: la billetera vuelve de Bs 990 a Bs 1.000 y ninguna transacción queda descuadrada. Redondeo: no hay cálculos nuevos.

**Seguridad (90.6).** Amenaza: sacar plata con una devolución que no corresponde. Control: el importe lo pone el servidor, el pago tiene que estar en la lista (`AP-CU25-18`), quien pide
(`TESORERIA_OPERAR`) no aprueba y aprobar exige `REVERSO_AUTORIZAR`. Pruebas negativas: sin sesión 401; participante, auditoría y Riesgos no pueden pedir (403); quien la pidió, 422
`AP-CU19-04`. La lista no dice de quién es.

**Entre servicios (98.8).** `garantia` → evento → `aportes` → reembolso → `nucleo-financiero`. Pacto probado de los dos lados. Duplicado: probado. Caída: con `aportes` apagado el recargo queda
como estaba y se anula al volver. Orden de actualización: da igual; se probó `garantia` primero.

## No cubierto
- El aviso saliendo de verdad por correo o teléfono: se probó hasta la bandeja, en su servicio.
- Apelación aceptada con los servicios juntos: está probada en `garantia` sola.
- El descuento en el fondo de garantía dentro del recorrido: el grupo de prueba no tenía fondo.
- `identidad` real: las credenciales del recorrido las emitió un reemplazo.
- CI (`[skip ci]`).

## Desvíos del plan
- Se agregó el caso del expediente abierto sobre el recargo mismo, que planteó la revisión.
- `garantia` publica un evento nuevo en lugar de sumar un campo a los dos que había: los viejos no se tocan.

## Riesgos residuales
- Lo que se pagó por QR no vuelve por esta vía (CU-19 no lo admite): queda en la lista, con el texto «resolvelo con Soporte».
- Si se acepta un descargo, la cuota misma se sigue debiendo. No se cambió.
- De la base, no de este cambio: `NotificacionRepositorio` tiene 300 líneas; el backoffice tiene 3 pruebas en rojo (`matriz-de-roles`, `tareas-por-rol`) y pasa por 16,5 kB el tamaño inicial permitido.

## Decisiones y ambigüedades
- El recargo ya pagado no se devuelve solo: decisión de la orquestadora, a confirmar con Pablo.
- Todo descargo aceptado por un atraso quita el recargo, como dice DECISIONES (AMB-L1-1).
