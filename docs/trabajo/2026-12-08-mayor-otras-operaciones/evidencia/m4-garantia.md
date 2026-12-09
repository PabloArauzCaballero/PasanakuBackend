# H1.S2.M4 — Fondo de garantía y mayor (hallazgos por lectura de código, peldaño `DISCOVERED`)

- **Entra al mayor hoy**: el recargo por mora cobrado (`DestinoDelCobro.FONDO_GARANTIA`, cuenta lógica `RESERVA_RESPALDO`) por `aportes.aporte_cobrado` (`CUConsumoDeRecargoTest`).
- **No entra**: la devolución del fondo (`garantia.fondo_devuelto`, `CU29DevolverFondo.java:145`) y cualquier uso del fondo. El evento lleva solo `totalDevuelto` y la CANTIDAD de beneficiarios (no quiénes ni cuánto a cada uno).
- **Por qué no se cerró con un doble (regla 65)**: lo que falta no es un contrato nombrable sino una decisión de negocio y un dato que garantía no tiene:
  1. `DevolucionDelFondo.Devolucion` identifica por `participanteId` (id de `grupos`), no por usuario/billetera; `nucleo-financiero` no puede resolverlo sin leer datos de `grupos` (regla 98.1). Hace falta que `grupos` lo exponga o que el evento lo lleve.
  2. `movimiento_fondo.tipo` admite 10 tipos (`COBERTURA_APLICADA`, `EJECUCION_AVAL`, `CASTIGO_INCOBRABLE`, `RENDIMIENTO`…) y solo uno (`RECARGO_MORA`) llega al mayor. P-04 retiró a propósito los consumidores `garantia.*` (`ConsumidorDeAsientosKafka.java:44-48`).
  3. Decisión: ¿el mayor debe ver todo el fondo (entonces cada tipo necesita su asiento y su cuenta) o el fondo es un libro subsidiario con conciliación periódica (entonces el mayor sobreestima la billetera del fondo en lo devuelto/usado, y eso se declara)?
- **Consecuencia hoy**: la billetera de sistema del fondo acumula recargos y nunca baja al devolverse el fondo: el saldo del mayor de `RESERVA_RESPALDO` no refleja devoluciones.
