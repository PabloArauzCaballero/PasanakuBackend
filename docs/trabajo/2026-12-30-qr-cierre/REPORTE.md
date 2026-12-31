> **AVANCE: 12/12** — el interruptor sigue **apagado**; para encenderlo falta lo de «Qué falta para encender».

# Reporte — Cuota por QR externo: cierre

- Fecha: 2026-12-31 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/cien-qr-cierre-20261230` (desde `bc18ff6782`)
- Peldaño: `TESTED` + verificado contra base real con la pasarela **doble** (`QR_TEST`). No se probó contra un proveedor ni en un teléfono.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| S1 | Repetir el pedido ya no devuelve un QR de una cuota impagable (pago en proceso `AP-CU21-18`, período cerrado `-04`, anulada `-01`). Antes: 3 pruebas en rojo | `:servicios:aportes:integrationTest` | PASS |
| S2 | Una sola orden viva por cuota: índice único parcial `uq_orden_cobro_viva` y disparadores (R-BIL-66) que la cierran en la misma transacción al pagar con saldo, cambiar el pendiente o dejar de cobrarse. Carrera saldo contra QR, 20 vueltas | ídem | PASS |
| S3 | Aviso tardío: nunca se acredita dos veces; lo que no se puede aplicar queda en pagos sin aplicar (CU-173). No hizo falta cambiar la acreditación | ídem | PASS |
| S4 | App: «Pagar con QR desde mi banco» solo si el servidor lo ofrece; pantalla con cargando, con datos, vacío, error, vencido, anulado, pagada y apagado. Pagar con saldo no cambió y sigue sin código | `flutter analyze`, `test_front.sh`, `test/a11y` | PASS (2895 + 36) |
| S5 | Barrido, contratos, spotless, 19 `verificar_*.py`, esquemas de eventos sin deriva, base de `bc18ff6782` actualizada igual que nueva | ver `evidencia/cierre-*` | PASS |

## A medias
ninguna

## Pendiente
Ver «Qué falta para encender».

## Pregunta para el dueño
**Llega un aviso de pago firmado para un QR vencido o anulado. ¿Qué hacemos?**
Hoy: si la cuota todavía debe **por lo menos** ese importe y no hay un pago con saldo en proceso, **se acredita** (si ahora debe más,
queda pagada en parte). Si ya está pagada, anulada, debe menos o hay un pago en proceso, **no se acredita** y queda en pagos sin aplicar,
que resuelven dos personas.
- **A (recomendada): dejarlo así.** La persona pagó para esa cuota y la plata entró; acreditarla evita mora y trabajo manual.
- B: todo aviso sobre un QR anulado va a pagos sin aplicar. Más control, pero la cuota sigue impaga hasta que alguien la resuelva.

## Qué falta para encender
1. Respuesta a la pregunta de arriba.
2. La vigencia del QR (`CUOTA_POR_QR_VIGENCIA`): no tiene valor por omisión y sin ella aportes no arranca encendido.
3. El adaptador de una pasarela real: hoy solo existe la simulada, que no arranca fuera de `local`/`test`.
4. El control que depende de Cumplimiento sigue pendiente de su decisión.
5. Unir con `dev` (ver abajo), probar el recorrido en TEST y en un teléfono.

## Antes de unir con `dev`
- `dev` avanzó (PR #1271 ya unió la rama anterior de la cuota por QR). Hay **conflicto en `docs/Restricciones.md`**: `dev` usa R-BIL-65 para
  otra regla (la mía es R-BIL-66, quedan las dos filas). Después hay que regenerar (`scripts/regenerar.sh`) y ajustar el conteo de
  restricciones en `docs/Seguridad.md` y los planes.
- La comparación «base de `dev` actualizada = nueva» desde esta rama da 5 piezas de más: son objetos que solo existen en `dev`.
  Hay que repetirla después de unir.
- **Al desplegar, el esquema cierra datos existentes**: `sql/15_infra/correccion_ordenes_de_cobro_vivas.sql` pasa a `ANULADA`/`EXPIRADA`
  las órdenes vivas repetidas, vencidas o de cuotas que ya no se cobran. No borra filas y la segunda corrida toca 0.

## Cambios de comportamiento
- Misma clave con la orden cerrada porque cambió el pendiente: sigue respondiendo `AP-CU21-02`. Si el pendiente es el mismo (p. ej. un pago
  con saldo rechazado), devuelve la orden `ANULADA` sin QR y la app ofrece pedir otro.
- Contrato aportes 5.5.0: `ObligacionDelParticipante.cuotaPorQrDisponible` (opcional; ausente = no se ofrece; falso con sesión restringida).

## Evidencia
Carpeta `evidencia/`. Capturas de la pantalla (datos, vencido, apagado, error; 360, 768 y 1280; claro y oscuro) se generaron con una prueba
temporal, se miraron y **no se versionan**.

## No cubierto
- Proveedor real, teléfono físico, servidor TEST y el recorrido app ↔ servidor real (las pruebas de la app usan un doble del servidor).
- `grupos` es un doble en las pruebas del servidor.
- Capturas de los estados cargando, anulado y pagada (cubiertos por pruebas de widget salvo pagada, que se prueba tras «Ya pagué»).
- Goldens: no se regeneraron ni se corrieron. `test/web` y `rendimiento` no se corrieron.
- La carrera saldo/QR se repitió 20 veces; no es una demostración exhaustiva (la garantía es el candado de la cuota más el índice).

## Desvíos del plan
Campo nuevo en el contrato, declaración de la ruta en la lista de salidas de dinero y número de la regla (ver PLAN.md).

## Riesgos residuales y deuda
- En pantallas anchas la tarjeta del QR ocupa todo el ancho (visto en 1280).
- `test/capturas/rediseno/inventario_test.dart` ya fallaba por `/billetera/cobros-por-reclamar` sin inventariar; no es de este trabajo y
  no se tocó (la ruta nueva sí quedó inventariada).
- Si la app consulta mientras el banco todavía no confirmó, sigue mostrando el QR; el texto de «vencido» pide no pagar dos veces.

## Decisiones y ambigüedades
La regla del aviso tardío no se decidió (pregunta arriba).
