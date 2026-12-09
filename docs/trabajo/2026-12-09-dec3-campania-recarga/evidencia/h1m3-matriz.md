# H6.S8.M1 — matriz de la campaña `campania_todo.py` contra el stack local (2026-12-09)

Stack: 8 servicios (identidad, entregas, aportes, cumplimiento, organizador, grupos, nucleo-financiero, auditoria) con JAR construido
desde esta rama, Postgres 16 con `sql/aplicar.sql` + semillas + dev, Kafka, proxy por ruta (`proxy_local.py`, sustituto de Kong).
Salida literal: `h1m3-campania-todo.txt`. Clasificación según regla 80.4.

| Paso | Resultado | Clase | Causa (con evidencia) |
|---|---|---|---|
| H2.S1.M6 sondas | USR1/USR2/USR90 entran (200); USR91/USR8/USR9 → 422 | TEST_BUG | son operadores con TOTP (`operadores.json`); el guion los loguea sin factor |
| H3.S2 CU-20 crear grupo | 400 `AP-VAL-02` | TEST_BUG (D25) | el cuerpo manda `organizadorId`; D25 eliminó al organizador profesional |
| H3.S5 CU-10/12 usuario sin grupo | 422 `AP-CU10-05` / `AP-CU12-02` | TEST_BUG + ENVIRONMENT | login USR8 sin factor; `tarifas` no estaba arriba (cotización); se corrigió después (ver `h2m2-postman.txt`, `h7-local-recarga.txt`) |
| H3.S6 CU-12 por alias | sin errores 4xx | — | — |
| H3 CU-90/69/68/60/21/64/74 | 400 `AP-VAL-02` (postular organizador), 404 sorteo suelto, 410 `AP-CU21-11` ×4, 422 `AP-CU64-01` | TEST_BUG (D25, D28) | CU-90 retirado (D25); `cobrarAporte` retirado → 410 (D28); sorteo suelto de CU-60 se quitó en EJEC11 |
| H3 CU-90/61/62/22/11 | 400 `AP-VAL-02` | TEST_BUG (D25) | postulación de organizador |
| H3.S10 CU-62 permuta | 404 | TEST_BUG | ruta `/turnos/permutas` ya no existe con ese nombre en el contrato |
| H3.S9 CU-64 traspaso G2 | 400/422 `AP-VAL-01`, `AP-CU64-01`, `AP-CU63-06` | TEST_BUG | cuerpos de acuerdo viejos; el camino positivo se demuestra en `h1m1-cu63-cu64.txt` (31 tests de integración) |

Conclusión: la corrida corrió completa y sin 5xx; ninguna fila es PRODUCT_BUG. Los fallos son del guion (contrato anterior a D25/D28 y
operadores con TOTP). Los caminos vigentes están cubiertos por H7.S1.M3 (alta→KYC→login), H7.S2.M1 (cola), H5.S4.M5 (CU-63/64) y la recarga.
