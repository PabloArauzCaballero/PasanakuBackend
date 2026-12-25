> **AVANCE: 7 / 7 — 100,0 %.**

# Reporte — Una salida de plata termina en 20 segundos o no pasó

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h45`, sobre la corrida 4 (#1162)
- Peldaño de evidencia alcanzado: `TESTED`: PostgreSQL real, sin los servicios encendidos juntos ni TEST

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Vencido antes del `COMMIT`, se deshace; la base corta la espera de un bloqueo y una transacción quieta | `:plataforma:comun-datos:integrationTest` (`GestorConPlazoRepositorioTest`) | PASS, `evidencia/pruebas.txt` |
| H1.S1.M2 | Vencido, 503 `AP-CU00-04`; a tiempo no cambia nada; el guardado de la respuesta queda afuera | `:plataforma:comun-web:test` (`FiltroDePlazoTest`) | PASS, `evidencia/pruebas.txt` |
| H1.S1.M3 | Retiro con la billetera trabada y transferencia con `grupos` lento: no queda nada, y repetir con la misma clave lo hace una vez | `*TopeDeDuracion*` | PASS, `evidencia/pruebas.txt` |
| H1.S1.M4 | `AP-CU00-04` en el ADR-046, sin otro uso en ninguna rama remota | `git grep AP-CU00-04` | PASS, `evidencia/pruebas.txt` |
| H1.S1.M5 | Regresión de `plataforma`, `nucleo-financiero` y `aportes` | `check`, `webTest`, `integrationTest`, `contractTest`, `testBarrido` | PASS, `evidencia/pruebas.txt` |
| H1.S1.M6 | Si la base rechaza recién al confirmar, sale su propio error y no «no sabemos»: una restricción diferida y un disparador diferido | `*GestorConPlazo*` | PASS, `evidencia/pruebas.txt` |
| H1.S1.M7 | Los demás servicios, con la pieza apagada | `test`, `webTest` y `contractTest` de todos | PASS, `evidencia/pruebas.txt` |

## A medias
ninguna

## Pendiente
ninguna

## Dinero (regla 91.6)
1. **Asientos:** ninguno nuevo ni cambiado.
2. **Idempotencia:** el retiro vencido, repetido dos veces con la misma clave, deja una orden y el mismo identificador (`CU11TopeDeDuracionTest`).
3. **Cuadre:** después del corte el saldo sigue en 1000,00 libre y 0,00 retenido, sin orden; hecho una vez, 900,00 y 100,00. Se compara el saldo de la billetera, no el mayor: no hay asiento que cuadrar.
4. **Reversa:** no hay. Lo vencido se deshace antes de confirmarse.
5. **Redondeo:** no hay cálculo de importes.

## Seguridad (regla 90.6)
- Amenaza: que un retiro se confirme cuando la persona ya creyó que no salió y pidió otro.
- Control: `GestorConPlazo` y `FiltroDePlazo`.
- Prueba: las de la tabla.
- Riesgo residual: un pedido que se demora antes de llegar al servidor (condición 194).

## Evidencia
- `evidencia/pruebas.txt`.
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- Los 20 segundos reales: las pruebas usan plazos de 1,5 a 2 segundos.
- Con PgBouncer encendido, con el gateway delante, y en TEST.
- El pedido de pagar una cuota no tiene prueba propia del corte: usa las mismas piezas, y la suite de `aportes` corre con el plazo puesto.
- El guardado de la respuesta y la reserva de la clave no tienen plazo.
- La integración con base de `nucleo-financiero` y `aportes` completa es anterior al último cambio de `GestorConPlazo` (qué rechazos quedan en duda); después se repitieron las pruebas del tope y las de esa clase.
- La integración con base de los demás servicios: reciben la pieza apagada y la corre el CI.

## Desvíos del plan
- El código del 503 iba a ser `AP-CU00-02`, que ya quiere decir «en proceso», y después `AP-CU00-03`, que ya es de la condición 183 (E6). Se cambió por uno propio después de la regresión completa: se volvieron a correr `comun-web` entero, las pruebas del tope y `testBarrido`.

- R7 encontró que un rechazo de la base al confirmar también se contestaba «no sabemos», y la app podía repetir para siempre. Corregido con una lista cerrada de estados.

## Riesgos residuales
- Una operación legítima de más de 20 segundos se corta y hay que repetirla. Solo alcanza a pedidos con clave.
- Una operación en varias transacciones puede quedar con una parte confirmada: por eso se contesta «no sabemos todavía».

## Decisiones y ambigüedades
- 20 segundos en el servidor y 60 para preguntar: lo fijó la orquestadora. Ambigüedades: ninguna.
