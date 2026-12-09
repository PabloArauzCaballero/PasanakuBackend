# Evidencia de dinero (regla 91.6) — recarga acreditada por el Sistema

Todo contra PostgreSQL real (Testcontainers); solo el banco es un doble. Salidas: `h3s1m2-sistema.txt`, `h3s2m1-consulta-concurrencia.txt`, `h4s3m3-escenarios.txt`, `h8s1m1-regresion-modulo.txt` (integrationTest 689/0).

1. **Asientos:** `CU10AcreditacionSistemaTest.sistemaAcredita` y `CU10AsientoEspejoTest`: asiento con `SUM(debe) - SUM(haber) = 0`, enlazado a la transacción de billetera (debe: custodia, haber: `SALDO_USUARIOS`). Con el actor Sistema la transacción nace sin autor humano.
2. **Idempotencia ejecutada:** `CU10SimulacionEscenariosTest.pagadoDosVeces` (dos réplicas + tesorería en paralelo y repetición después: 1 crédito, 1 asiento, 1 evento `recarga_acreditada`); `CU10ConsultaConcurrenciaTest.dosReplicasUnSoloMovimiento` (1 movimiento y UNA consulta al banco: la segunda réplica salta la fila bloqueada); `repetirNoAcreditaDosVeces` (AP-CU10-05). Respaldo en base: `uq_tx_idem`.
3. **Cuadre:** `CU10AsientoEspejoTest.asientoDeLaRecarga`: delta del mayor (pasivo con personas) = saldo de la billetera = 450.
4. **Reversa:** `CU10AsientoEspejoTest` (CU-14): contra-asiento `REVERSADO` con líneas invertidas; las dos cuentas vuelven al valor previo.
5. **Redondeo:** no hay división; el importe es el de la orden con 2 decimales, el residuo no existe.

**No cubierto:** el asiento y la reversa se ejercitaron con el banco de prueba, no con un banco real; en TEST (Coolify) no se corrió esta sesión.
