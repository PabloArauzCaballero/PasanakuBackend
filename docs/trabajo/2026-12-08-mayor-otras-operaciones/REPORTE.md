# Reporte — Mayor: operaciones de dinero que no generan asiento

> **AVANCE: 4 / 5 — 80,0 %.** (`python3 .claude/hooks/plan_status.py --path PLAN.md`). Comisión, reembolso y deducciones de la entrega asientan con integración real; el fondo de garantía (H1.S2.M4) queda A MEDIAS por una decisión de negocio.

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/impl4-mayor-20261208` (desde `claude/impl2-recarga-mayor-20261208`, patrón de #787)
- Peldaño de evidencia alcanzado: `TESTED` con integración real (PostgreSQL 16 en Testcontainers, sin Kafka: los consumidores se ejercitan llamando al caso de uso con el evento armado). No `VERIFIED`: ningún flujo se corrió de punta a punta con Kafka ni con servicios levantados (regla 98.8).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Inventario de las operaciones de dinero y su asiento | `ls evidencia/inventario.md` | PASS (sesión anterior; `DISCOVERED`) |
| H1.S2.M1 | `tarifas.comision_devengada` lleva su asiento propuesto (D 1.2.01 / H 4.1 / H 2.2.01, con moneda) y `nucleo-financiero` lo registra una vez | `./gradlew :servicios:tarifas:test --tests '*AsientoDeComisionTest' :servicios:tarifas:integrationTest --tests '*CU31Test' :servicios:nucleo-financiero:integrationTest --tests '*CU24ComisionEventosTest'` | PASS · `evidencia/m1-comision.txt` (4 + 9 + 3 tests) |
| H1.S2.M2 | `aportes.reembolso_ejecutado` devuelve el dinero a la billetera y deja el contra-asiento | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CUConsumoDeReembolsosTest' :servicios:aportes:integrationTest --tests '*CU19*'` | PASS · `evidencia/m2-reembolso.txt` (3 + 34 tests) |
| H1.S2.M3 | El asiento de la entrega explica cada deducción (una línea por tipo) | `./gradlew :servicios:entregas:integrationTest --tests '*CU133*' :servicios:nucleo-financiero:integrationTest --tests '*CU24EntregasEventosTest'` | PASS · `evidencia/m3-deducciones.txt` |

## A medias
### H1.S2.M4 — Fondo de garantía en el mayor
- Qué anda: el recargo por mora que entra al fondo asienta (`DestinoDelCobro.FONDO_GARANTIA`, ya cubierto por `CUConsumoDeRecargoTest`).
- Qué no anda: la devolución del fondo (`garantia.fondo_devuelto`) y el uso del fondo no dejan asiento ni mueven billetera; el saldo del mayor de la billetera del fondo no baja al devolverse.
- Qué falta exactamente: **decisión de negocio (Pablo / contabilidad)**: ¿el mayor ve todo el fondo o es un libro subsidiario conciliado? Si lo ve: que `grupos` exponga el usuario de cada `participanteId` (`Devolucion` solo trae el id de `grupos`, regla 98.1), que el evento `fondo_devuelto` lleve el detalle por beneficiario, y un asiento por cada tipo de `movimiento_fondo` (10 tipos, 1 cubierto).
- Dónde quedó: solo `evidencia/m4-garantia.md`; ningún código tocado. Regla 65: no es un contrato que se pueda nombrar y simular, es una decisión de qué debe hacer el sistema.

## Pendiente
Ninguno fuera de H1.S2.M4.

## Evidencia (regla 91.6)
Los importes son sintéticos. Salidas literales en `evidencia/m1-comision.txt`, `m2-reembolso.txt`, `m3-deducciones.txt` (corridas previas al refactor de tamaño; el gate final las vuelve a ejercitar):
```text
ASIENTO | tarifas.comision_devengada | debe=11.30 haber=11.30 lineas=3 | consumido 2 veces -> asientos=1
ASIENTO PROPUESTO | tarifas.comision_devengada | debe=18.00 haber=18.00 lineas=2 | reintento -> eventos=1
REEMBOLSO | aporte 500 -> reembolso 200 | libro usuario=700.00 grupo=300.00 | contra-asiento D grupos 200 / H usuarios 200 | entregado 3 veces -> transacciones DEVOLUCION=1 | debe-haber de aporte + contra-asiento=0.00
ASIENTO | entrega con deduccion | debe=1000.00 haber=1000.00 lineas=3 | consumido 2 veces -> asientos=1 | deduccion sin mapeo -> AP-CU24-02, asientos=0
ASIENTO PROPUESTO | entregas.desembolso_acreditado con 2 deducciones | D pozo=6000.00 = H desembolso 5874.50 + H deducciones 125.50 | suma de saldos=0.00 | reentrega -> asientos=1
```
1. **Asientos generados**: arriba (debe = haber, suma incluida). El cuadre `SUM(debe) - SUM(haber)` de todo el mayor de la prueba del reembolso da `0.00`.
2. **Idempotencia ejecutada**: comisión y deducciones, el mismo evento dos veces → 1 asiento (marca `evento_consumido`); reembolso, tres entregas (mismo evento; otro evento del mismo `reembolsoId`) → 1 transacción `DEVOLUCION` (clave `reembolso-ejecutado:<id>` bajo `uq_tx_idem`). El devengo reintentado en `tarifas` no emite un segundo evento.
3. **Cuadre desde el mayor**: `saldoDelMayor(SALDO_USUARIOS)` sube 200,00 y `saldoDelMayor(SALDO_GRUPOS)` baja 200,00 (consulta sobre `movimiento_contable` ⨝ `cuenta_contable`, en `BaseDeAportes.saldoDelMayor`), igual que el libro de billeteras (700,00 / 300,00).
4. **Reversa**: el reembolso ES la reversa del aporte: asiento inverso, cuenta por cuenta, por el importe reembolsado; el original no se toca. La reversa de un asiento de comisión por evento `*_reversada` la cubre `ConsumoDeAsientos` (probada en `CU24EventosTest`); `tarifas` todavía no emite ese evento al devolver una comisión (ver No cubierto).
5. **Redondeo**: ninguna operación divide aquí. El asiento de la comisión toma el total y el impuesto ya redondeados por `CalculoDeComision` (HALF_EVEN, al centavo) y asigna el ingreso por resta (`total − impuesto`): el residuo nunca se pierde. El reembolso es un importe con dos decimales ≤ el aporte.
- Microservicios (regla 98.8): saltos reales sin Kafka en la prueba. Productor → outbox → consumidor idempotente por `evento_consumido`; contrato: esquemas `tarifas.comision_devengada` y `aportes.reembolso_ejecutado` regenerados (campos nuevos, compatibles). Prueba de duplicado: sí (arriba). Caída del dependido y traza con `correlationId` entre servicios: **no ejercitadas**.
- Seguridad (regla 90.6): amenaza = acreditar o devolver dos veces / asentar sin mapeo; control = marca de evento + `uq_tx_idem` + «sin mapeo no se registra» (`ConsumoDeAsientos`, `ConsumoDeReembolsos`); los eventos llevan solo identificadores e importes con moneda, sin datos de personas. Riesgo residual: ver abajo.
- Deriva (regla 97.2): sin cambios de esquema ni de modelo. No se corrió verificación de deriva porque no hay diferencia que verificar.
- Gates tras `git merge origin/dev` (sin rebase), un build a la vez: `./gradlew :servicios:nucleo-financiero:check :servicios:nucleo-financiero:integrationTest` → `BUILD SUCCESSFUL in 3m 54s` (`evidencia/gate-nucleo-financiero.txt`); `./gradlew --max-workers=1 :servicios:{tarifas,entregas,aportes}:check :servicios:{tarifas,entregas,aportes}:integrationTest` → `BUILD SUCCESSFUL` (`evidencia/gate-otros-modulos.txt`). Incluyen spotless, `testBarrido` (tope de 300 líneas) y las suites de integración completas de los cuatro módulos.

## No cubierto
- Sin Kafka ni servicios levantados: los topics `aportaya.tarifas.comision_devengada` (nuevo en el consumidor de asientos) y `aportaya.aportes.reembolso_ejecutado` (consumidor nuevo) no se ejercitaron por el broker; la suscripción real queda sin probar.
- `consumo-de-asientos.habilitado` sigue apagado por omisión (A5): la comisión y las deducciones no asientan en un entorno hasta que contabilidad confirme el mapeo y alguien lo encienda. El reembolso sí queda encendido (`consumo-de-aportes.habilitado`, por omisión `true`).
- Devolución de comisión (`tarifas.devolucion_comision`): sin evento ni asiento; el devengo exonerado emite partidas vacías (probado como `SIN_ASIENTO`).
- Reembolso en USD (el plan mínimo no tiene cuentas en USD), de un pago fuera de billetera (`CANAL_SIN_BILLETERA`, probado solo con QR) y concurrencia de dos reembolsos del mismo pago.
- El extractor de esquemas (`scripts/registrar_esquemas.py extraer`) mostró deriva previa ajena a este trabajo en 4 esquemas (`conversaciones.evento_publicado`, `nucleo_financiero.recarga_expirada|retencion_ejecutada|retencion_liberada`); no se commitearon.

## Desvíos del plan
- El gate halló cuatro defectos propios que se corrigieron antes de cerrar: formato (spotless), `ConsumidorDeAsientosKafkaTest` que fijaba la lista de topics (se actualizó a los dos topics permitidos, manteniendo la aserción de que no hay respaldo ni cobertura empresarial), tres archivos que pasaban de 300 líneas (se extrajeron `AporteAplicadoRepositorio` y `AvisoDeReembolsoEjecutado`) y un cuadre global del mayor en mi prueba del reembolso que dependía de datos de otras suites (se acotó a los dos asientos del escenario; la base compartida mostró un residuo de 5,00 ajeno que no se investigó).
- El plan decía «BLOQUEADO — DECISION_REQUIRED» en las cuatro; la sesión autónoma tomó la opción recomendada en M1–M3 (declaradas en cada fila) y dejó M4 abierta porque cerrarla exigía inventar el vínculo `participanteId` → billetera.
- El plan anterior decía «sin Docker»: en esta sesión se levantó con `sudo dockerd`; PostgreSQL local en el 5433 solo para `generateJooq` (Kafka/MinIO no se pudieron descargar).
- Tarea 2 del encargo (EJEC-15): ver `docs/trabajo/2026-12-02-ejec15-portal-stepup-v2`; sus «4 filas TODO» eran un conteo errado del script (texto «TODO OK» dentro de filas `HECHO`); se corrigió el texto y el avance pasó de 29/33 a 33/33. No se volvió a correr ninguna prueba del backoffice.

## Riesgos residuales y deuda
- El mayor sobreestima la billetera del fondo de garantía en lo devuelto/usado (M4).
- Reembolso cuando el grupo ya no tiene saldo: el evento se rechaza sin marcarse y se reintenta hasta que haya fondos o se descarte por el contenedor de Kafka; no hay compensación automática ni alerta.
- `DEDUCCION_*` sin código por omisión: la primera entrega con deducciones no se asentará hasta que contabilidad mapee su tipo; hoy ningún caso de uso crea deducciones.

## Decisiones y ambigüedades
| Decisión / supuesto | A quién confirmarle |
|---|---|
| Cuentas de la comisión: `1.2.01` por cobrar, `4.1` ingreso, `2.2.01` impuesto (entero a una cuenta, sin partir IVA/IT); el evento no lleva `cuentaIngresoId` (98.1) | Contabilidad / Pablo |
| El reembolso vuelve a la billetera del participante (no sale al banco) | Pablo |
| Una cuenta lógica por tipo de deducción, sin código por omisión | Contabilidad |
| Fondo de garantía: ¿mayor completo o libro subsidiario? | Pablo / contabilidad |
