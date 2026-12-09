# Reporte — Mayor: decisiones D21–D24

> **AVANCE: 8 / 8 — 100,0 %.** (`python3 .claude/hooks/plan_status.py --path docs/trabajo/2026-12-09-dec2-mayor/PLAN.md`). Las 8 microtareas cumplen su CA contra Postgres real, pero la deducción de la entrega corre contra un DOBLE de `garantia` (no hay adaptador real) y la devolución del fondo no acredita todavía la billetera de cada participante: ver «A medias».

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec2-mayor-20261209` (desde `claude/impl4-mayor-20261208`, PR #798 abierto, sin tocar)
- Peldaño de evidencia alcanzado: `TESTED` con integración real (PostgreSQL 16 en Testcontainers, sin Kafka: los consumidores se ejercitan llamando al caso de uso con el evento armado). No `VERIFIED`: nada se corrió de punta a punta con Kafka ni con servicios levantados (regla 98.8 sin cubrir, ver «No cubierto»).
- Decisiones aplicadas: D21–D24 (`docs/trabajo/2026-12-09-decisiones-pablo-2/DECISIONES.md`, rama `origin/pablo/docs/decisiones-2-20261209`).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 (D21) | `tarifas.comision_devengada` lleva `cuentaCodigo` (1.2.01 / 4.1 / 2.2.01) por partida; el mayor lo verifica contra su plan (inexistente o de otra moneda → AP-CU24-02, sin asiento ni marca) | `:servicios:nucleo-financiero:integrationTest --tests '*CU24ComisionEventosTest'` | PASS · `evidencia/nucleo-integracion.txt` (3 pruebas) |
| H1.S2.M1 (D22) | El reembolso ejecutado vuelve a `SALDO_USUARIOS` con su contra-asiento (código de #798, reverificado) | `:servicios:nucleo-financiero:integrationTest --tests '*CUConsumoDeReembolsosTest'` | PASS (3 pruebas) |
| H1.S3.M1 (D23) | Puerto `DeudaCubiertaPorElFondo` + `DeduccionesDeLaEntrega.acotar` (correcto, límite, inválido) | `:servicios:entregas:test --tests '*DeduccionesDeLaEntregaTest'` | PASS (4 pruebas) |
| H1.S3.M2 (D23) | El fondeo crea una `deduccion_entrega` por deuda (tipo `REPOSICION_FONDO_GARANTIA`), tope la bolsa, idempotente; sin respuesta de garantía no se fondea (AP-CU22-06) | `:servicios:entregas:test --tests '*CU22DeduccionDeLaEntregaTest'` | PASS (4 pruebas) · `evidencia/m3-entregas.txt` |
| H1.S3.M3 (D23) | El asiento de la entrega acredita `RESERVA_RESPALDO` por esa deducción: vuelve al fondo | idem + `:servicios:nucleo-financiero:integrationTest --tests '*CU24EntregaConReposicionTest'` | PASS (1 prueba) |
| H1.S4.M1 (D24) | `garantia.fondo_devuelto` propone su asiento (D `RESERVA_RESPALDO` / H `SALDO_USUARIOS`); en cero no propone | `:servicios:garantia:test --tests '*CU29AsientoDelFondoTest'` · `integrationTest --tests '*CU29*'` | PASS (2 + 18) |
| H1.S4.M2 (D24) | El consumidor Kafka vuelve a escuchar `aportaya.garantia.fondo_devuelto` (respaldo/cobertura empresarial siguen sin consumidor, P-04) | `:servicios:nucleo-financiero:integrationTest --tests '*CU24FondoDevueltoEventosTest'` · `test --tests '*ConsumidorDeAsientosKafkaTest'` | PASS (3 + 145 de la suite) |
| H1.S5.M1 | Gates del módulo | ver `evidencia/gates.txt` | PASS |

## A medias
### D23 en producción — deuda cubierta por el fondo
- Qué anda: con un doble de `garantia` (3 niveles), la entrega descuenta una línea por deuda, nunca supera la bolsa, no duplica y explica cada línea en el asiento.
- Qué no anda: `garantia` no expone la deuda de un cupo; el adaptador por omisión (`DeudaDeGarantiaPendiente`) responde «no debe nada» y lo registra en el log. En producción NO se descuenta nada hasta que exista el adaptador real.
- Qué falta exactamente: un endpoint de `garantia` con la deuda viva por cupo (contrato versionado, regla 98.1), su adaptador HTTP con timeout y circuito en `entregas`, y que `garantia` anote la reposición como `movimiento_fondo` (hoy el mayor la ve, el fondo no).
- Dónde quedó: rama `claude/dec2-mayor-20261209`; compila y las suites del módulo están en verde.

### D24 — devolución del fondo
- Qué anda: el mayor registra la devolución del fondo una vez por evento y la reversa por contra-asiento.
- Qué no anda: el asiento es AGREGADO por fondo; la billetera de cada participante no se acredita (`Devolucion` identifica por `participanteId` de `grupos`, no por usuario). El saldo del mayor `SALDO_USUARIOS` y la suma de billeteras pueden divergir hasta entonces.
- Qué falta exactamente: que el evento lleve el usuario por beneficiario (o que `grupos` lo exponga) y un consumo que escriba la transacción de billetera como `ConsumoDeReembolsos`. Tampoco hay emisor de cobertura aplicada ni de recuperación acreditada (`garantia` no escribe esos `movimiento_fondo`).
- Dónde quedó: misma rama, compila.

## Pendiente
Ninguno fuera de lo anterior.

## Evidencia (regla 91.6)
Los importes son sintéticos. Salidas literales en `evidencia/` (`nucleo-integracion.txt`, `m3-entregas.txt`, `gates.txt`):
```text
ASIENTO | tarifas.comision_devengada | debe=11.30 haber=11.30 lineas=3 | consumido 2 veces -> asientos=1
ASIENTO | entrega con deuda cubierta por el fondo | debe=1000.00 haber=1000.00 lineas=3 | consumido 2 veces -> asientos=1 | reserva del fondo +100.00
ENTREGA | bruto=6000.00 deducciones=125.50 (2 lineas) neto=5874.50 | asiento D pozo=6000.00 = H desembolso 5874.50 + H reserva del fondo 125.50 | haber=6000.00
ASIENTO | garantia.fondo_devuelto | debe=40.00 haber=40.00 lineas=2 | consumido 2 veces -> asientos=1 | reserva 0 -> -40.00 | contra-asiento -> 0.00
REEMBOLSO | aporte 500 -> reembolso 200 | libro usuario=700.00 grupo=300.00 | contra-asiento D grupos 200 / H usuarios 200 | entregado 3 veces -> transacciones DEVOLUCION=1
```
1. **Asientos**: arriba, con debe = haber en cada uno.
2. **Idempotencia**: cada evento consumido dos veces → un asiento (`evento_consumido`); la deducción repetida no se escribe dos veces (`uq_deduccion_entrega_clave`, `CU22DeduccionDeLaEntregaTest`).
3. **Cuadre desde el mayor**: la reserva del fondo baja 40,00 con la devolución y sube 100,00 con la reposición, leído de `movimiento_contable` ⨝ `cuenta_contable` (consulta en las propias pruebas).
4. **Reversa**: la devolución del fondo reversada por `garantia.fondo_devuelto_reversada` deja la reserva en su valor previo (contra-asiento enlazado); el original no se toca. Ese evento no tiene emisor ni tema suscrito todavía.
5. **Redondeo**: ninguna operación divide aquí. La deducción recorta la última deuda al remanente de la bolsa (nunca se pierde: lo que no entra queda como deuda viva); el reparto del fondo es el de CU-29 (último beneficiario se lleva el residuo).
- Microservicios (98.8): saltos garantía → outbox → nucleo (devolución) y entregas ← garantía (deuda, doble). Contrato: `garantia.fondo_devuelto` regenerado (campo `asiento` nuevo, aditivo); `tarifas.comision_devengada` suma `cuentaCodigo` por partida (aditivo, el consumidor acepta el evento viejo). Duplicado: sí. Caída del dependido: sólo en el doble (garantía sin responder → AP-CU22-06); NO se apagó un servicio real.

## No cubierto
- Kafka real, traza con `correlationId` entre servicios y caída real de un servicio (98.8.4/98.8.5).
- Adaptador real de la deuda cubierta; acreditación por participante de la devolución del fondo.
- Cobertura aplicada y recuperación acreditada del fondo (D24): `garantia` no genera esos movimientos hoy.
- Pruebas visuales: no aplica (sin cambio de UI).

## Desvíos del plan
- `H1.S3.M1` y `M2` se probaron con `:entregas:test` (las pruebas de integración de ese módulo viven en `src/test`), no con `integrationTest`.
- `ConsumidorDeAsientosKafkaTest` se actualizó: fijaba exactamente dos temas; D24 agrega el de la devolución del fondo. La aserción de que respaldo y cobertura empresarial no se escuchan se mantiene.
- `registrar_esquemas.py extraer` mostró deriva previa en cuatro esquemas ajenos: se revirtió, no es de este trabajo.

## Riesgos residuales
- Divergencia temporal mayor ↔ billeteras por la devolución agregada del fondo (D24).
- Hasta el adaptador real, una entrega con deuda cubierta sale sin deducción en producción.

## Decisiones y ambigüedades
- A1 (confirmar con contabilidad/Pablo): origen del asiento de la devolución del fondo = `AJUSTE`; cuenta de contrapartida `SALDO_USUARIOS`.
- A2 (confirmar con contabilidad): el tipo de la deducción por deuda cubierta es `REPOSICION_FONDO_GARANTIA` y va a `RESERVA_RESPALDO`; el resto de tipos sigue con `DEDUCCION_<TIPO>`.
- A3: los códigos 1.2.01 / 4.1 / 2.2.01 viajan como constantes de la decisión D21 en `tarifas`; el mayor las valida contra su plan.
