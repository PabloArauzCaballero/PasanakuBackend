> **AVANCE: 5 / 5 — 100 %.**

# Reporte — La página pública de tarifas muestra lo mismo que se cobra

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h28` (sobre la condición 98, `…-h18`)
- Peldaño: `TESTED`, por HTTP dentro del servicio, con PostgreSQL y el rol real de la base.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Una sola cuenta para cotizar, cobrar y simular (`PrecioDeUnaOperacion`) | `*CU30*` | PASS sin cambiar las pruebas de la cotización |
| H1.S1.M2 | `GET /comisiones/costo`, sin sesión: ocho importes dan al centavo y línea por línea lo mismo que cotizar; no guarda ni emite | `*CU30SimulacionPublica*` | PASS |
| H1.S1.M3 | Otros hechos (incluido el turno), otra moneda o importe fuera de rango: 400. Sin tarifa: error, nunca cero | `*CU30SimulacionPublica*` | PASS |
| H1.S1.M4 | Límite de pedidos por IP en los tres archivos de Kong | `scripts/test_generar_gateway.py` | PASS, 39 |
| H1.S1.M5 | Regresión de `tarifas` y `auditoria`, y barrido del repo | corredores, `testBarrido` | 0 fallas |

## A medias
ninguna

## Pendiente
ninguna de este plan. Fuera de él: la página (E12), y sumar el cobro del turno cuando el usuario decida su tarifa (condición 147).

## Dinero (regla 91.6)
| Punto | Respuesta |
|---|---|
| Asientos | No genera ninguno: es solo lectura |
| Idempotencia | No escribe; pedirlo muchas veces no cambia nada (se cuentan cotizaciones y eventos antes y después) |
| Cuadre | Simular y cotizar dan igual en 0,01; 99,99; 270,27; 333,33; 1.234,56; 13.513,51; 13.513,52 y 999.999,99 |
| Reversa | No aplica |
| Redondeo | El de la tarifa; la prueba usa 0,37 %, que no da cuentas redondas |

## Seguridad (regla 90.6)
| Punto | Respuesta |
|---|---|
| Amenaza | Que una ruta sin sesión muestre reglas de negocios o proveedores, o sirva para cargar la base |
| Control | El contrato cierra los hechos y el importe; Kong limita por IP; caché de cinco minutos |
| Prueba | Los rechazos de M3; el límite, solo en los archivos generados de Kong |
| Riesgo residual | El límite no se ejercitó con un Kong encendido |

## Evidencia
[evidencia/pruebas.txt](./evidencia/pruebas.txt). Sin cambio visual.

## No cubierto
- Kong encendido, la página real y TEST.

## Desvíos del plan
- El cobro del turno salió del contrato: su tarifa está sembrada cien veces más alta y publicarla mostraría un precio falso.

## Riesgos residuales y deuda
- `verificar_tarifas.py` (CI) falla si la web muestra un tarifario distinto del que se cobra (pedido de R1). Compara los valores por omisión: una variable cambiada solo en el servidor no la ve.
- Con caché de cinco minutos, un tarifario recién publicado puede tardar ese rato en verse.
- Con el tarifario actual, cargar y retirar son gratis: la página muestra 0,00.
- El IVA incluido se calcula como hasta ahora; el método correcto se define en la condición 155.

## Decisiones y ambigüedades
- La tarifa del turno (0,30 % parejo o por tramos) la decide el usuario.
