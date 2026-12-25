> **AVANCE: 10 / 11 — 90,9 %.**

# Reporte — El rescate de una inversión no se paga con capital de otra persona (E11, P0)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225-h4`, apilada sobre #1002 (`43a7399c2`), que trae #989
- Peldaño: `TESTED`. PostgreSQL real en los dos servicios. Falta verlos juntos en un ambiente, con un aliado que confirme.

## Qué pasaba
Dos personas ponen 1000 cada una. La primera rescataba con ganancia y cobraba 1005,63. Los 5,63 salían del capital de la segunda,
que después no podía cobrar sus 1000. Reproducido por HTTP con el rol `svc_nucleo_financiero` (`evidencia/rojo.txt`).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Reproducido con dos personas y el rol real | `*CU12RescateDeOtro*` antes del cambio | 2 de 2 en rojo; ahora en verde |
| H1.S1.M2 | La base rechaza un rescate sin orden o por más que el capital de esa orden (`R-BIL-39`), también con dos a la vez | `*CU12Rescate*` | PASS |
| H1.S1.M3 | El libro lo rechaza antes, con código propio: `AP-CU12-17` (sin orden o de otra persona) y `AP-CU12-18` (excede) | ídem | PASS |
| H1.S1.M4 | Un reverso no paga dos veces el mismo capital (`AP-CU14-07`); un rescate reversado se puede volver a rescatar. Lo encontró R1 | `*CU14ReversoDeInversion*`, con dos operadores y el rol real, 15 rondas a la vez | PASS |
| H1.S2.M1 | Capital y rendimiento son dos instrucciones; suman el neto del comprobante | `*CU125*` | PASS |
| H1.S2.M2 | La persona lee cuánto volvió y cuánto falta; el reporte fiscal no dice que cuadra; un medidor cuenta los pendientes | `*CU125*`, `*CU128*` | PASS |
| H1.S2.M3 | `inversiones` manda la orden; el pacto se prueba de los dos lados | `contractTest`, `*Pacto*` | PASS |
| H1.S2.M4 | Invertir viene apagado (`AP-CU121-09`); órdenes ya creadas y rescates siguen | `*CU121Apagado*` | PASS |
| H2.S1.M2 | Generados al día y regresión de los dos servicios | `check`, `test`, `webTest`, `contractTest`, `testBarrido`, `integrationTest`; `sagaTest` después | PASS, abajo |
| H2.S1.M1 | ADR-094 con las opciones para Contabilidad; ninguna cuenta ni asiento nuevo | `verificar_boveda.py` | TODO OK |

## A medias
### H2.S1.M3 — REPORTE, PR y avisos
- Qué anda: reporte escrito, rama subida, PR abierto a `dev`.
- Qué no anda: el PR no se puede fusionar todavía.
- Qué falta exactamente: el CI en verde y la revisión de R1.
- Dónde quedó: `claude/e11-libro-asientos-20261225-h4`; compila y pasa toda su regresión.

## Pendiente
Ninguna otra.

## Evidencia
```text
exit 0
BUILD SUCCESSFUL in 7m 44s
nucleo-financiero test 161 fallos 0 salteadas 0
nucleo-financiero webTest 166 fallos 0 salteadas 0
nucleo-financiero contractTest 12 fallos 0 salteadas 0
nucleo-financiero testBarrido 4 fallos 0 salteadas 0
nucleo-financiero integrationTest 758 fallos 0 salteadas 0
inversiones test 36 fallos 0 salteadas 0
inversiones webTest 38 fallos 0 salteadas 0
inversiones contractTest 23 fallos 0 salteadas 0
inversiones testBarrido 2 fallos 0 salteadas 0
inversiones integrationTest 163 fallos 0 salteadas 0
```
- `evidencia/rojo.txt`: el defecto antes del cambio.
- `evidencia/esquema-en-base-existente.txt`: `aplicar-esquema.sh` (el que usa TEST) dos veces sobre una base con el esquema anterior.
  La primera agrega una columna y actualiza una restricción; la segunda, nada.
- `evidencia/antes-de-desplegar.sql`: qué mirar antes de desplegar.
- Artifact de capturas: ninguno, sin cambio visual.

### Dinero (regla 91.6)
1. **Asientos:** invertir y rescatar siguen sin asiento contable: falta la cuenta (ADR-094). El movimiento de billetera sí cuadra:
   custodia debe 300, persona haber 300 (`CU12RescateTest`).
2. **Idempotencia:** la misma clave, o el mismo rescate con otra clave, devuelve el mismo comprobante y acredita una vez.
3. **Cuadre:** dos parciales con ganancia devuelven 400 + 600 = 1000, lo invertido; quedan 36,00 y 59,40 pendientes.
4. **Reversa:** es CU-14, con dos personas. Escribe el espejo (custodia haber 1000, persona debe 1000) y el capital vuelve a la orden.
   Una inversión ya rescatada no se reversa. No hay contra-asiento en el mayor porque el original tampoco tiene asiento.
5. **Redondeo:** no cambia: half-even a centavos y el residuo del costo va al último rescate. El rendimiento es neto menos capital, sin residuo.

### Seguridad (regla 90.6)
- **Amenaza:** cobrar con plata ajena, por error o nombrando la orden de otra persona.
- **Control:** titular de la orden contra titular de la billetera y tope por orden, en el servicio y en la base.
- **Prueba negativa:** `CU12RescateDeOtroTest` (sin orden, inexistente, ajena) y `CU14ReversoDeInversionTest`.
- **Riesgo residual:** los rescates anteriores a este cambio no dicen su orden, así que el tope no los cuenta. Por eso la
  consulta previa es un paso obligatorio del despliegue.

### Entre servicios (regla 98.8)
- **Saltos:** `inversiones` → `nucleo-financiero` (`POST /billetera/inversiones/acreditaciones`), un solo salto.
- **Libro caído o que rechaza:** la instrucción queda pendiente. Un rechazo por tope no abre el cortacircuitos.
- **Versiones cruzadas:** un `inversiones` viejo contra el libro nuevo no acredita nada y reintenta. No se pierde ni se duplica.

- Con #989 y #1002 integrados se repitió la regresión completa de los dos servicios: 0 fallas. `inversiones` corre ahora con su
  rol real, `svc_inversiones`, y `verificar_rol_real.py` no marca huecos.

## No cubierto
- Los dos servicios corriendo juntos: cada lado se probó con PostgreSQL real y un doble del otro, unidos por el pacto. El aliado siempre fue un doble.
- TEST y la app: no se tocaron. El mensaje nuevo llega en el campo que la app ya recibe, pero no lo miré en pantalla.

## Desvíos del plan
- Se hizo primero sobre #976 (rama `-h2`, PR #1004, cerrado). La orquestadora pidió que entre antes: el código no dependía de #976 y
  se pasó a una rama desde `dev`. Solo cambió la base de las pruebas con el rol real, que en #976 usaba piezas de ese PR.
- Los códigos iban a ser 20 y 21. El 20 ya lo usa `grupos` para un alias repetido: quedaron 17 y 18.
- La regresión marcó dos archivos de más de 300 líneas: saqué `EnElLibro` y acorté `LibroDeBilletera`. El límite no se tocó.
- **`sagaTest` no estaba en mi regresión** y el CI la mostró en rojo: dos pruebas de `OrdenSagaTest` seguían la regla vieja. El
  producto no cambió. El cuadre global suma ahora los rendimientos pendientes leídos de `instruccion_libro` (7,20 = 8,00 menos
  0,80 de comisión) y da 20.000,00 exacto. El rescate con todo caído comprueba el capital una sola vez y 177,53 pendientes.
- Nueve pruebas de `inversiones` afirmaban que la ganancia se cobraba en el momento. Ahora afirman que vuelve el capital y que la
  ganancia queda pendiente por el importe exacto. No se quitó ninguna.

## Riesgos residuales
- Un rescate con ganancia no termina hasta que Contabilidad defina cómo registrar lo que entrega el aliado.
- Si vuelve menos que el capital, la diferencia queda en la custodia y nadie la da de baja (ADR-094, punto 3).

## Decisiones y ambigüedades
| Tema | Supuesto tomado | Confirma |
|---|---|---|
| Cuenta de la plata invertida | Ninguna; opciones en ADR-094 | Contabilidad |
| Cuándo se reconoce el rendimiento | Solo cuando conste recibido | Contabilidad |
| Número ADR-094 | Tomado sin reserva | Orquestadora |

## Para desplegar
1. **Obligatorio:** correr `evidencia/antes-de-desplegar.sql`. Con filas no se despliega `inversiones`: el archivo dice cómo
   resolver cada una (reverso con dos personas y nuevo crédito con su orden).
2. Aplicar esquema; después `nucleo-financiero` y enseguida `inversiones`.
3. No cargar `INVERSIONES_ORDENES_HABILITADAS`: sin valor, invertir queda cerrado.
