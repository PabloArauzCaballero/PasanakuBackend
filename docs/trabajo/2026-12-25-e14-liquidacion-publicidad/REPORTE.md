# Reporte — Liquidación de publicidad: nada consumido queda sin cobrar (condición 104)

> **AVANCE: 16 / 16 — 100 %.** Unida con #998 (2010bae2d). La unión y sus dos agregados vuelven a revisión de R5 y R1.

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e14-liquidacion-publicidad-20261225`, apilada sobre #998
- Peldaño de evidencia alcanzado: `VERIFIED` en los servicios (procesos, base y Kafka reales); `TESTED` en la pantalla, con red simulada

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La base sólo acepta facturas de meses terminados, en hora de La Paz (R-PUB-50) | `CU114CierreYMonedaTest`, humo | PASS |
| H1.S1.M2 | Cada línea dice de qué mes es (R-PUB-51) | `CU114ConsumoTardioTest` | PASS |
| H1.S1.M3 | La cuenta por cobrar es por el importe y la moneda de su factura (R-PUB-52) | `CU114ConsumoTardioTest`, `CU114CuentaPorFacturaDePublicidadTest` | PASS |
| H1.S1.M4 | Una base con liquidaciones viejas sube sin cambiar ninguna fila | [salida](./evidencia/base-con-liquidaciones-viejas.txt) | PASS |
| H1.S2.M1 | Lo que llega tarde se cobra en la factura siguiente, una sola vez, aun con dos meses liquidados a la vez | `CU114ConsumoTardioTest`, `ConsumoSinFacturarTest` | PASS |
| H1.S2.M2 | `GET /publicidad/liquidaciones-pendientes` | `PublicidadListadosWebTest` | PASS |
| H1.S2.M3 | Control diario con métrica por hallazgo | `CU114ConsumoTardioTest` | PASS |
| H1.S3.M1 | La pantalla muestra lo que falta facturar y el total que se va a cobrar | vitest, 1934 | PASS |
| H1.S3.M2 | 3 anchos × 2 temas, cuatro estados | `visual-liquidacion.e2e.ts`, 18 | PASS, capturas miradas |
| H1.S4.M1 | Con los tres servicios y Kafka reales: el aviso repetido no abre otra cuenta; con ERP apagado la factura sale y la cuenta se abre al volver; con núcleo apagado se factura y se cobra | [salida](./evidencia/servicios-reales.txt) | PASS: 182,50 consumido, facturado y por cobrar |
| H1.S4.M2 | Dos millones de vistas y 60.000 clics de un año: 2,6 s la lista de todas las cuentas, 0,7 s liquidar una | [tiempos](./evidencia/tiempos-un-anio.txt) | PASS |
| H1.S5.M1 | Una cuenta con un mes facturado de más no se liquida (`AP-CU114-11`) y sale en la lista con el importe | `CU114FacturadoDeMasTest` | PASS |
| H1.S5.M2 | El importe es el acumulado redondeado una vez menos lo ya facturado; ninguna campaña pasa su gasto ni su presupuesto | `ConsumoSinFacturarTest`, 400 historias con fracciones | PASS |
| H1.S5.M3 | Unida con #998: contrato 4.2.0, sólo meses terminados | [salida](./evidencia/union-con-998.txt) | PASS |
| H1.S5.M4 | El control compara el gasto de cada campaña con sus cargos, sin tolerancia | `CU114ConsumoTardioTest` | PASS |
| H1.S5.M5 | La pantalla dice que la cuenta está frenada y no ofrece liquidar | `pantalla-de-liquidacion.spec`, `visual-liquidacion` | PASS, capturas miradas |

## A medias
ninguna

## Pendiente
ninguno

## Evidencia
[Controles](./evidencia/controles.txt) · [base con liquidaciones viejas](./evidencia/base-con-liquidaciones-viejas.txt)

**Qué pasa con las filas de antes.** Los controles nuevos rigen para lo que se escribe desde ahora. Una factura de un mes que
no terminó, una línea sin mes y una cuenta por otro importe quedan como están; la huella de las tres tablas es la misma antes
y después, y la cuenta se puede cobrar. La línea sin mes vale por el de su factura. A una factura que cobró de menos no se la
toca: la diferencia aparece en la consulta y va en la factura siguiente de la cuenta.

**Dinero (regla 91.6).** Asientos: ninguno; el ingreso se asienta al cobrar (CU-104). Repetición: un mes liquidado devuelve
`PERIODO_YA_LIQUIDADO` y lo atrasado no se cobra dos veces. Cuadre: `ConsumoSinFacturarTest` repite 400 historias de cinco meses
con fracciones y consumo tardío: lo facturado nunca pasa lo consumido y queda a menos de dos centavos.
Reversa: la factura no se edita ni se borra. Redondeo: una vez, sobre el acumulado; la fracción que falta pasa a la factura siguiente.

- Artifact de capturas: ninguno publicado todavía; se adjuntan al abrir el PR.

## No cubierto
- La subida de una base con liquidaciones viejas y el recorrido con los tres servicios se probaron antes de unir con #998, no después.
- La pantalla contra el servidor real.
- El cobro en el libro: en esta rama núcleo no consume el cobro del ERP. Con núcleo apagado se probó que facturar y cobrar no
  dependen de él, no que el asiento llegue después (0 asientos).
- El disparo programado del control; se probó la corrida, no la hora.

## Desvíos del plan
- R5 encontró que el redondeo por acumulado cobraba dos veces lo atrasado de una factura vieja sin líneas, desde la segunda
  liquidación. Corregido: el total viejo cubre sólo lo que ninguna línea cobró. Pruebas: `viejaConVariasDespues` y
  `conFacturasViejas`, 3.000 historias (corridas también con 40.000), en rojo antes del arreglo.
- El plan se escribió después de los primeros cambios, no antes (regla 20).
- Las reglas se numeraron 43 a 45, después 44 a 46, y quedaron 50 a 52, el rango asignado.
- Las pruebas de CU-114 consumían en el mes vigente y adelantaban el reloj: ahora consumen en un mes terminado.
- Se cambió la política de fila de `impresion_anuncio` y `clic_anuncio`: la misma condición, evaluada una vez por consulta y no
  una por fila. La lista tardaba 12 s con un año de datos. Prueba: `CU113CU114RolRealTest.soloElSistemaVeLasVistas`.

## Riesgos residuales
- Una cuenta frenada por un mes facturado de más queda así hasta que exista la nota de crédito, que es de E8 (H3.S1.M7).
- El ingreso por publicidad no llega al libro: núcleo no tiene quien lea los hechos del ERP, y el cobro no emite ese aviso.
- La consulta recorre todo el historial: el tiempo crece con las vistas acumuladas. Con varios años habrá que guardar
  el consumo por mes.
- Si ERP muere de golpe, Kafka espera unos 45 s antes de darle el tema al proceso nuevo. La cuenta se abre después; no se pierde.
- Que la cuenta por cobrar sea del mismo anunciante no se compara: publicidad y erp no comparten su identidad.
- El control diario avisa lo facturado de menos o de más, también lo viejo. No lista las cuentas por cobrar viejas que no
  coinciden con su factura: se cuentan con [esta consulta](./evidencia/contar-datos-viejos.sql), de sólo lectura.
- `AP-CU104-05` y `06` ya los usa la rama del ERP para otra cosa. Al unirlas, los de acá pasan a `07` y `08`; antes no se
  puede, porque el modelo exige códigos correlativos.

## Decisiones y ambigüedades
| Decisión tomada | A quién confirmar |
|---|---|
| Lo atrasado va en la próxima factura de la cuenta, no en una aparte | Contabilidad |
| Consumo viejo en otra moneda no traba los meses siguientes: no se factura y el control avisa | Contabilidad |
