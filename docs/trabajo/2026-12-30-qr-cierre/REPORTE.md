> **AVANCE: 17/17 — 100 %.** El interruptor sigue **apagado**; para encenderlo falta lo de «Qué falta para encender».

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

## Preguntas para el dueño
**Llega un aviso de pago firmado para un QR vencido o anulado. ¿Qué hacemos?**
Hoy: si la cuota todavía debe **por lo menos** ese importe y no hay un pago con saldo en proceso, **se acredita** (si ahora debe más,
queda pagada en parte). Si ya está pagada, anulada, debe menos o hay un pago en proceso, **no se acredita** y queda en pagos sin aplicar,
que resuelven dos personas.
- **A (recomendada): dejarlo así.** La persona pagó para esa cuota y la plata entró; acreditarla evita mora y trabajo manual.
- B: todo aviso sobre un QR anulado va a pagos sin aplicar. Más control, pero la cuota sigue impaga hasta que alguien la resuelva.

**Segunda pregunta (hallazgo BAJA de la revisión, sin resolver a propósito): el período se cierra con un QR todavía vivo. ¿Qué hacemos?**
Hoy: cerrar el período no anula la orden; el servidor ya no emite QR nuevos ni repite el viejo (`AP-CU21-04`), pero el que la persona
ya tiene en pantalla o en el banco sigue vivo hasta que vence, y su aviso se trata con la regla de la pregunta anterior.
- **A (recomendada): dejarlo así.** La vigencia es corta y la plata que entra por una cuota que se debe se acredita.
- B: cerrar el período anula las órdenes vivas. Obliga a definir qué pasa con quien ya pagó ese QR.

**Tercera pregunta (abierta, sin regla propuesta): llega el pago de un QR por más de lo que se debe** (la cuota se condonó en parte,
o una parte ya se pagó con saldo). **¿Qué se hace con esa plata?**
Hoy queda en pagos sin aplicar y ninguna de las dos salidas sirve: `APLICAR_A_LA_CUOTA` falla con `CUOTA_CERRADA` y `ANULAR` diría que
la plata no entró, cuando sí entró.

## Qué falta para encender
1. Respuesta a las preguntas de arriba.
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

## Unión con `dev` y hallazgos de la revisión (rama `claude/f1-qr-cierre-20261230`)
- Unido con `dev` hasta #1275. Quedan R-BIL-65 (de `dev`) y R-BIL-66; lo de «Antes de unir con `dev`» ya está hecho.
- **Defecto de la app (MEDIA), corregido:** se pagaba un QR anterior a un recargo y la app decía «Recibimos tu pago» sin dejar pedir el
  resto. Ahora la clave se libera cuando la orden llega `PAGADA`, la pantalla relee la cuota y, si queda saldo, dice cuánto y ofrece
  otro QR. Prueba `cuota_por_qr_pagada_en_parte_test.dart`, en rojo antes (2 de 3). La prueba anterior que terminaba en «Cuota pagada»
  ahora responde también la lectura de la cuota.
- Base de `dev` con órdenes repetidas, vencidas y de cuota pagada sembradas: se actualiza dos veces por los dos caminos, sin perder
  filas, y queda igual que una nueva; las 127 tablas append-only siguen selladas (`evidencia/union-base-dev.txt`).

### Comprobado sobre la unión con `dev` hasta #1277
`aportes` (unitarias, integración, contrato), `testBarrido`, `comun-pruebas`, `spotlessCheck`, todos los `verificar_*.py`, la base
actualizada contra la nueva, `flutter analyze` y las 14 pruebas de la app de la cuota por QR: en verde (`evidencia/union-final.txt`).
Sobre la unión con #1275 pasaron además los contratos de `entregas`, `garantia`, `identidad` y `cumplimiento`.
Las suites se corren módulo por módulo con base fresca: todo junto en una sola base local da rojos por datos que deja un módulo a otro.
No se corrieron goldens (no se regeneran en la Mac) ni `test/a11y` sobre la unión.

## Cambios de comportamiento
- Misma clave con la orden cerrada porque cambió el pendiente: sigue respondiendo `AP-CU21-02`. Si el pendiente es el mismo (p. ej. un pago
  con saldo rechazado), devuelve la orden `ANULADA` sin QR y la app ofrece pedir otro.
- Contrato aportes 5.6.0: `ObligacionDelParticipante.cuotaPorQrDisponible` (opcional; ausente = no se ofrece; falso con sesión restringida).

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
La regla del aviso tardío no se decidió (preguntas arriba).

## Relevo (WIP 2026-12-31)
Hecho, sin comprobar todavía: unión con `origin/dev` (#1278), aportes 5.6.0 y tercera pregunta al dueño. PR #1283 abierto.

Falta: terminar de regenerar, correr contrato de `aportes`, `testBarrido`, `verificar_*.py`, `spotlessCheck` y las 14 pruebas de la app, y
cerrar con un commit sin salto de CI.

Próximo comando (con el candado de la máquina; revisar `git status` y sumar lo regenerado):
`bash scripts/regenerar.sh && ./gradlew :servicios:aportes:contractTest testBarrido spotlessCheck && for f in scripts/verificar_*.py; do python3 $f; done`,
y en `apps/movil`: `flutter test test/widget/cuota_por_qr_pagada_en_parte_test.dart test/widget/pantalla_cuota_por_qr_test.dart test/widget/acceso_a_la_cuota_por_qr_test.dart`.
