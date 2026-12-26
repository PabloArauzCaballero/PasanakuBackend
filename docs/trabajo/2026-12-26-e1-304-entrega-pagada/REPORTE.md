> **AVANCE: 8 / 8 — 100 %.**

# Reporte — 304, la entrega pagada guarda su fecha y su monto

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-304-entrega-pagada-20261226`
- Peldaño de evidencia: `VERIFIED` en `entregas` contra PostgreSQL real. No se aplicó a ningún servidor. Falta la revisión de otra persona.
- `RutasPorRolContratoTest`, de `plataforma`, fallaba en la base por otro cambio; se corrigió en la primera tanda.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Sin la escritura nueva, 3 de las 5 pruebas fallan | `integrationTest --tests '*CU28EntregaPagada*'` | 3 fallas, `evidencia/rojo-y-verde.txt` |
| H1.S1.M2 | Al confirmarse el pago, la entrega guarda la fecha y el monto de su orden acreditada | el mismo | PASS, 5 de 5 |
| H1.S1.M3 | Repetir la confirmación no cambia la entrega ni emite otro evento | el mismo | PASS |
| H1.S2.M1 | La corrección de las anteriores se genera y va en `aplicar.sql` | `python3 scripts/generar_ddl.py` | sin pendientes; segunda corrida sin diferencias |
| H1.S2.M2 | Completa desde la orden acreditada, no pisa, no inventa y cuenta | `integrationTest --tests '*CU28EntregaPagada*'` | PASS |
| H1.S2.M3 | `aplicar.sql` entero, repetido sobre una base con datos | `psql -f sql/aplicar.sql` | 1 completada, después 0; `evidencia/esquema-dos-veces.txt` |
| H1.S3.M1 | Suite completa de `entregas` | `evidencia/suite.txt` | 560 pruebas, 0 fallas, 0 salteadas; spotless en verde |
| H1.S3.M2 | Generados y bóveda al día | `regenerar.sh --rapido`, `verificar_boveda.py` | sin cambios; `TODO OK` |

## A medias
ninguna

## Pendiente
ninguno

## Evidencia de dinero (regla 91.6)
1. **Asiento.** No cambia: la propuesta es la misma. En la prueba, debe 6000.00 en `POZO_GRUPO`; haber 5874.45 en `DESEMBOLSO_CONFIRMADO` y 125.55 en la deducción. Suma 6000.00 de cada lado.
2. **Repetición.** La misma confirmación, y otra con distinta referencia, dejan la fila idéntica (versión incluida) y un solo evento.
3. **Cuadre.** `monto_efectivamente_entregado` es igual al haber de `DESEMBOLSO_CONFIRMADO` del evento: 5874.45. No se comparó contra el mayor, que es de `nucleo-financiero`.
4. **Reversa.** No aplica: no se mueve plata ni se escribe en el mayor. Hoy ningún código revierte una entrega pagada.
5. **Redondeo.** Ninguno: se copia `NUMERIC(14,2)` a `NUMERIC(14,2)`.

## No cubierto
- Cuántas entregas de TEST se completarían: no se consultó ni se aplicó en ningún servidor.
- `regenerar.sh` completo (clientes y ejemplos): no se tocó ningún OpenAPI.
- La pantalla «mi cobro» no se abrió. El campo `fechaEntrega` ya existía en su contrato y ahora llega con valor, pero ningún componente de la app lo muestra todavía.

## Desvíos del plan
- Las pruebas de las entregas anteriores quedaron en `CU28EntregaPagadaTest`, no en una clase aparte.
- `docs/Modelos/` no se regeneró: ya estaba atrasado y el generador reescribe unos 140 archivos ajenos a esto.

## Riesgos residuales
- Una entrega pagada con la versión anterior después de aplicar el esquema queda sin dato hasta el siguiente despliegue, que la completa.
- Si la fecha y el monto no se pudieran guardar, el pago no se acredita y se deshace entero. Antes, una entrega que no cambiaba de estado pasaba sin aviso.

## Decisiones y ambigüedades
- **Fecha.** Es la de la confirmación (`acreditada_en`): el aviso del proveedor no trae la del pago. A confirmar con el dueño.
- **Monto.** Es el de la orden acreditada. Si el proveedor informa otro, no se acredita. Si no informa ninguno, vale el de la orden, igual que en el asiento.
- **Sin pago confirmado.** Una entrega marcada como pagada sin orden acreditada queda vacía (fecha nula, monto 0) y sale contada al aplicar el esquema. Qué hacer con ellas lo decide el dueño.

## Pendiente, de la revisión independiente

La revisión aprobó `c530c87f6`. Quedan mejoras que no frenan el cambio:

- Si la entrega está en un estado inesperado, retener la orden y abrir una incidencia, como `RetencionEnVuelo`, con su prueba. Hoy la aplicación no llega a ese caso.
- Que la corrección de datos cuente también las entregas `AUTORIZADA` con su orden acreditada, y precise el texto del aviso.
- Que la corrección deje rastro por fila.
- Mostrar la fecha en «mi cobro» de la app.
