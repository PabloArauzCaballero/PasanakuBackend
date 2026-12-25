> **AVANCE: 8 / 10 — 80 %.**

# Reporte — El rescate de una inversión no se paga con capital de otra persona (E11, P0)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225-h2`, sobre #976 (`4a6b2d7f`)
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
| H1.S2.M1 | Capital y rendimiento son dos instrucciones; suman el neto del comprobante | `*CU125*` | PASS |
| H1.S2.M2 | La persona lee cuánto volvió y cuánto falta; el reporte fiscal no dice que cuadra; un medidor cuenta los pendientes | `*CU125*`, `*CU128*` | PASS |
| H1.S2.M3 | `inversiones` manda la orden; el pacto se prueba de los dos lados | `contractTest`, `*Pacto*` | PASS |
| H1.S2.M4 | Invertir viene apagado (`AP-CU121-09`); órdenes ya creadas y rescates siguen | `*CU121Apagado*` | PASS |
| H2.S1.M1 | ADR-094 con las opciones para Contabilidad; ninguna cuenta ni asiento nuevo | `verificar_boveda.py` | TODO OK |

## A medias
@@MEDIAS@@

## Pendiente
Ninguna otra.

## Evidencia
```text
@@REG@@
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
4. **Reversa:** no hay operación nueva de reversa. Lo ya pagado de más se corrige con contra-asiento.
5. **Redondeo:** no cambia: half-even a centavos y el residuo del costo va al último rescate. El rendimiento es neto menos capital, sin residuo.

### Seguridad (regla 90.6)
- **Amenaza:** cobrar con plata ajena, por error o nombrando la orden de otra persona.
- **Control:** titular de la orden contra titular de la billetera y tope por orden, en el servicio y en la base.
- **Prueba negativa:** `CU12RescateDeOtroTest`: sin orden, orden inexistente y orden ajena.
- **Riesgo residual:** los rescates anteriores a este cambio no dicen su orden, así que el tope no los cuenta.

### Entre servicios (regla 98.8)
- **Saltos:** `inversiones` → `nucleo-financiero` (`POST /billetera/inversiones/acreditaciones`), un solo salto.
- **Libro caído o que rechaza:** la instrucción queda pendiente. Un rechazo por tope no abre el cortacircuitos.
- **Versiones cruzadas:** un `inversiones` viejo contra el libro nuevo no acredita nada y reintenta. No se pierde ni se duplica.

## No cubierto
- Los dos servicios corriendo juntos: cada lado se probó con PostgreSQL real y un doble del otro, unidos por el pacto. El aliado siempre fue un doble.
- `inversiones` con su rol de base `svc_inversiones`: sus pruebas usan el rol dueño. No cambié permisos ni sumé tablas.
- TEST y la app: no se tocaron. El mensaje nuevo llega en el campo que la app ya recibe, pero no lo miré en pantalla.

## Desvíos del plan
- Los códigos iban a ser 20 y 21. El 20 ya lo usa `grupos` para un alias repetido: quedaron 17 y 18.
- La regresión marcó dos archivos de más de 300 líneas: saqué `EnElLibro` y acorté `LibroDeBilletera`. El límite no se tocó.
- Nueve pruebas de `inversiones` afirmaban que la ganancia se cobraba en el momento. Ahora afirman que vuelve el capital y que la
  ganancia queda pendiente por el importe exacto. No se quitó ninguna.

## Riesgos residuales
- Un rescate con ganancia no termina hasta que Contabilidad defina cómo registrar lo que entrega el aliado.
- Si vuelve menos que el capital, la diferencia queda en la custodia y nadie la da de baja (ADR-094, punto 3).
- `CU12ContraTarifasRealTest.retiroConCosto` falló una vez y pasó en las siguientes: carrera del retiro (CU-11), ajena a este cambio. Avisado a E1.

## Decisiones y ambigüedades
| Tema | Supuesto tomado | Confirma |
|---|---|---|
| Cuenta de la plata invertida | Ninguna; opciones en ADR-094 | Contabilidad |
| Cuándo se reconoce el rendimiento | Solo cuando conste recibido | Contabilidad |
| Número ADR-094 | Tomado sin reserva | Orquestadora |

## Para desplegar
1. Correr `evidencia/antes-de-desplegar.sql`. Si devuelve filas, revisarlas antes.
2. Aplicar esquema; después `nucleo-financiero` y enseguida `inversiones`.
3. No cargar `INVERSIONES_ORDENES_HABILITADAS`: sin valor, invertir queda cerrado.
