> **AVANCE: 6 / 6 — 100,0 %.**

# Reporte — El IVA se calcula con la regla del día de la factura

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h33` (sobre la condición 146, `…-h28`)
- Peldaño: `TESTED`, con PostgreSQL y el rol real de la base. **Nadie cobra comisiones todavía.**

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Una sola cuenta con los dos métodos: 10,50 da 1,37 por dentro y 1,21 por fuera. Neto más impuestos es el total en 5.001 importes | `*ImpuestosDelImporte*` | PASS ([salida](./evidencia/pruebas.txt)) |
| H1.S1.M2 | La factura calcula su IVA en el servidor con la fecha en que nació la comisión, en hora de Bolivia. Correcta a los dos lados del cambio; uno informado que no coincide se rechaza (AP-CU32-05) | `*CU32MetodoDelIva*` | PASS ([salida](./evidencia/pruebas.txt)) |
| H1.S1.M3 | `GET /facturas/impuestos` para publicidad y contabilidad; una persona, 403. Con la fecha de la factura original sirve para la nota de crédito | `*FacturasController*`, `*CU32MetodoDelIva*` | PASS ([salida](./evidencia/pruebas.txt)) |
| H1.S1.M5 | Un despliegue no deshace el método: la semilla solo carga en una base sin impuestos, y la base rechaza dos versiones del mismo impuesto que se pisan (R-TAR-26). Las repetidas iguales que ya haya se cierran; si dos dicen cosas distintas, el despliegue frena | base real, dos días y dos despliegues | PASS ([salida](./evidencia/semilla.txt)) |
| H1.S1.M6 | Sumar al neto y sacar del total usan la misma base con varios impuestos; sin el IVA de hoy cargado no se cotiza | `*ImpuestosDelImporte*`, `*CU32MetodoDelIva*` | PASS ([salida](./evidencia/pruebas.txt)) |
| H1.S1.M4 | Regresión de `tarifas` y `auditoria`, y barrido del repo | corredores, `testBarrido` | PASS ([salida](./evidencia/pruebas.txt)) |

## A medias
ninguna

## Pendiente
ninguna de este plan. Fuera de él: que E8 (publicidad) y E14 (ERP) usen la consulta.

## Dinero (regla 91.6)
| Punto | Respuesta |
|---|---|
| Asientos | La forma no cambia: por cobrar = ingreso + impuesto. Con una comisión de 10,50 el impuesto pasa de 1,21 a 1,37 si rige «por dentro» |
| Idempotencia | Es una consulta; la factura sigue siendo una por comisión |
| Cuadre | Neto más impuestos = total, comprobado centavo a centavo de 0,00 a 50,00 |
| Reversa | La nota de crédito guarda solo el monto. Con la fecha de la factura original la consulta devuelve el método con que se cobró |
| Redondeo | Cada impuesto al centavo; con el tercer decimal en 5 o más, sube (1,365 → 1,37). Lo que sobra queda en el neto |

## Evidencia
[evidencia/pruebas.txt](./evidencia/pruebas.txt). Sin cambio visual.

## No cubierto
- Con los servicios reales ni en TEST. Ninguna factura real.

## Desvíos del plan
ninguno

## Riesgos residuales y deuda
- Al desplegar sobre una base con dos versiones distintas que se pisan, el despliegue frena y lo dice: lo resuelve Contabilidad.
- La nota de crédito no guarda su propio IVA: hay que decidirlo con Contabilidad antes de emitir la primera.

## Decisiones y ambigüedades
Para Contabilidad, antes de cobrar la primera comisión. **Con la fila que está cargada hoy, el IVA de una comisión de 10,50 pasa de 1,21 a 1,37 al entrar este cambio: tiene que ser una decisión, no un efecto del despliegue.**
- confirmar que hoy rige «por dentro» y si ya salió el decreto de la Ley 1733. No se cargó ninguna fila «por fuera»;
- confirmar el redondeo: la regla de «5 o más sube» es la de Impuestos para declaraciones (RND 102500000013), que no cubre facturas;
- confirmar la base del IT: el seeder lo trae `SOBRE_PRECIO` y el de demostración lo calcula sobre el total.
