> **AVANCE: 10 / 28 — 35,7 %.**

# Reporte — Detección de umbral UIF y eventos sin datos sensibles (E18)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e18-uif-eventos-20261225`
- Entrega 1 de 2: solo H0. H1 a H3 van en otro PR.
- Peldaño de evidencia: H0 en REGRESSION_VERIFIED en local. No se probó en el servidor de TEST. H1 a H3 en `TODO` en esta rama.

Alcanzar un umbral de la UIF no frena la operación de la persona: se completa como cualquier otra y queda un registro para
Cumplimiento. El formulario que exige declaración nace con el motivo «declaración pendiente».

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H0.S1.M1 | Carga, retiro, transferencia y aporte se completan justo debajo, en y sobre el umbral, con 0 o 1 registro | `integrationTest --tests '*CU41OperacionesEnElUmbral*'` | PASS, `evidencia/H0.S1-pruebas.txt` |
| H0.S1.M2 | Dos operaciones a la vez: se completan las dos y queda un registro | el mismo | PASS |
| H0.S1.M3 | Por HTTP, la respuesta no se distingue de la de una operación común | `integrationTest --tests '*CU41EnElUmbralPorHttp*'` | PASS |
| H0.S1.M4 | Se aplica sobre una base con el esquema de dev y datos, dos veces | `psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql` | PASS, `evidencia/H0.S1.M4-migracion.txt` |
| H0.S1.M5 | Regresión y verificadores | ver «Evidencia» | PASS |
| H0.S1.M6 | La ventana siguiente empieza en la operación posterior a la que alcanzó el umbral, por la secuencia del libro | `integrationTest --tests '*CU41VentanaSiguiente*'` | PASS, `evidencia/H0.S1.M6-ventana.txt` |
| H0.S1.M7 | La secuencia del libro es el orden en que se confirman las transacciones; varias a la vez quedan todas contadas | `integrationTest --tests '*CU41VentanaSiguiente*'` | PASS, `evidencia/H0.S1.M7-orden-y-pendientes.txt` |
| H0.S1.M8 | Si no se puede evaluar, la operación se completa y queda pendiente con su constancia | `integrationTest --tests '*CU41ControlNoFrena*'` | PASS, el mismo |
| H0.S1.M9 | Alarma ALR-07 para Cumplimiento, con su procedimiento | `ensayo_alarmas.sh` | PASS, el mismo |
| H0.S1.M10 | El costo del control no crece con las operaciones ajenas; ocho a la vez de tipos mezclados quedan exactas | `integrationTest --tests '*AcumuladoDeUnaPersona*' --tests '*CU41MuchasALaVez*'` | PASS, `evidencia/H0.S1.M10-costo.txt` |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1, H2, H3 (todas sus microtareas) | TODO | Es la entrega 2: el motor en cumplimiento, la pantalla, el control y los eventos |

## Evidencia
```text
./gradlew :servicios:nucleo-financiero:integrationTest      -> BUILD SUCCESSFUL, 944 pruebas, 0 fallos
./gradlew :servicios:cumplimiento:integrationTest           -> BUILD SUCCESSFUL, 423 pruebas, 0 fallos
./gradlew :servicios:nucleo-financiero:test                 -> 172 pruebas, 0 fallos
./gradlew :plataforma:comun-pruebas:testBarrido, contractTest y testBarrido de nucleo-financiero -> BUILD SUCCESSFUL
verificar_boveda.py, verificar_seguridad.py -> TODO OK
verificar_criterios.py, verificar_rol_real.py, verificar_matriz_negativa.py -> salida 0
```
- Artifact de capturas: ninguno, sin cambio visual.

### Dinero (regla 91.6)
No cambia ningún importe, asiento ni redondeo: cambia lo que se escribe en el registro de cumplimiento al confirmar.
- **Asientos y cuadre:** `CU10AsientoEspejoTest` y `CUConsumoDeAportesTest`, dentro de la regresión.
- **Saldo exacto:** cada caso compara el saldo antes y después con el importe movido.
- **Idempotencia:** `CU10Test` (mismo webhook tres veces) y `CU12Test` (misma clave dos veces). El registro es único por
  transacción y umbral (R-UIF-13).
- **Reversa:** sin cambios; `CU14Test` en la regresión.
- **Redondeo:** el que ya existía, dos decimales en `fn_fx_a_usd`.

### Seguridad (regla 90.6)
1. **Amenaza:** que la respuesta o un error le revele a la persona que su operación generó un registro.
2. **Control:** el registro se escribe sin alterar la respuesta; la tabla sigue reservada por política de fila.
3. **Prueba:** `CU41EnElUmbralPorHttpTest` compara la forma de las dos respuestas y busca palabras que la delaten.
4. **Resultado:** PASS.
5. **Riesgo residual:** la prueba compara campos y texto, no tiempos de respuesta.

## No cubierto
- Retiro y aporte por HTTP: se probaron en el libro. Se los pasé a A1.
- El servidor de TEST.
- En la prueba HTTP son dobles declarados el token, la comisión y a quién apunta un alias.

## Desvíos del plan
- El plan empezaba por el motor en cumplimiento. La orquestadora pidió este PR primero.

## Riesgos residuales
- La evaluación corre dentro de la transacción, con el turno del libro tomado. Con 64 personas distintas a la vez y 5
  conexiones el servidor confirma 136 operaciones por segundo; sin ella, 444. La entrega 2 la saca de la transacción.
- El reintento de las pendientes lo corre una persona según `ALR-07`; la entrega 2 lo hace solo.
- La secuencia del libro puede saltar números, como ya pasaba con una transacción deshecha.

## Decisiones y ambigüedades
- La ventana siguiente cuenta desde la operación posterior a la que alcanzó el umbral. Supuesto conservador hasta que
  Cumplimiento lo confirme; el corte está en un único lugar, `fn_uif_acumulado`.
- «Declaración pendiente» usa el motivo del registro (CU-41 5a, art. 52 par. II). A confirmar con Cumplimiento.
- El resto, en la tabla de ambigüedades del plan; las lleva la orquestadora a Cumplimiento.
