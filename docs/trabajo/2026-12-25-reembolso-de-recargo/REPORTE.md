> **AVANCE: 9 / 9 — 100 %.**

# Reporte — Reembolsar un recargo por mora también descuenta el fondo de garantía

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h5`, apilada sobre #1002
- Peldaño de evidencia: `VERIFIED` (cinco servicios, Kafka y PostgreSQL reales; el servidor de TEST no)

**El error era real.** Con los servicios sin tocar, la persona pagó un recargo de Bs 25 y se lo reembolsaron: la billetera del fondo bajó a 50 y
`garantia` siguió creyendo que había 75. No había ningún control que lo impidiera.

## Completado
| ID | Qué se logró | Verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | El error, reproducido por la API | recorrido con servicios reales | `evidencia/H1-antes-servicios-reales.txt` |
| H1.S1.M2 | Núcleo publica `reembolso_aplicado` en la misma transacción que devuelve la plata | `CUReembolsoDeRecargoTest` (núcleo) | PASS |
| H1.S1.M3 | Garantía lo descuenta en cualquier orden, en partes, repetido y a la vez | `CUReembolsoDeRecargoTest` (garantía, rol real) | PASS |
| H1.S1.M4 | Pacto compartido por los dos lados | pruebas `pacto con …` | PASS |
| H1.S1.M5 | La consulta de fondos afectados ve también los reembolsos | `CUFondosConRecargoYaDevueltoTest`, y el caso real de M1 | PASS |
| H1.S1.M6 | El recorrido, ya arreglado | recorrido con servicios reales | `evidencia/H1-despues-servicios-reales.txt` |
| H1.S1.M7 | Suites y guardias | `evidencia/H1-suites.txt`, `H1-guardias.txt` | PASS |
| H1.S1.M8 | El destino sale de la billetera que recibió el cobro (hallazgo P1 de R1) | `limite: el recargo de quien espero…` en los dos servicios; recorrido 4 | PASS · `evidencia/H1-hallazgos-de-R1.txt` |
| H1.S1.M9 | Un reembolso ya aplicado no se reversa con CU-14 (hallazgo P2 de R1) | `rechaza: AP-CU14-01…` | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
antes    reembolsados 25.00 (billetera del fondo / fondo en garantia): 50.00 75.00
despues  RECARGO_MORA|25.00|115.00|TRANSACCION_BILLETERA
         AJUSTE_CONTABLE|10.00|105.00|REEMBOLSO
         AJUSTE_CONTABLE|15.00|90.00|REEMBOLSO
```
En el recorrido posterior el fondo sigue 25 arriba de su billetera: es el caso dañado antes del arreglo, que no se corrigió a propósito y que la
consulta señala.
- Artifact de capturas: ninguno, sin cambio visual.

### Dinero (regla 91.6)
1. **Asientos:** no cambian. Núcleo ya escribía el contra-asiento (D fondo / H saldo de usuarios); ahora además avisa. En `garantia`, un `AJUSTE_CONTABLE`
   por cada devolución, que apunta a su transacción.
2. **Idempotencia:** el mismo aviso repetido, y la misma devolución con otro `eventoId`, descuentan una vez: 43 órdenes distintos y 60 rondas a la vez.
3. **Cuadre:** cabecera del fondo = suma de sus movimientos, en cada prueba; fondo = billetera en el recorrido real.
4. **Reversa:** es el caso que se arregla. Nada se edita ni se borra.
5. **Redondeo:** no hay divisiones; cada parte se descuenta por su importe exacto.

### Entre servicios (regla 98.8)
- **Saltos:** `aportes` (CU-19) → `nucleo-financiero` (devuelve y avisa) → `garantia` (descuenta). Todo por outbox y Kafka.
- **Dependido caído:** con `garantia` apagada mientras se cobra y se reembolsa, al encenderla queda bien.
- **Inconsistencia posible:** entre que núcleo devuelve y `garantia` lee el aviso, el fondo muestra de más. Dura lo que tarde Kafka.

### Seguridad (regla 90.6)
- **Amenaza:** cubrir una cuota con plata que el fondo ya no tiene.
- **Control:** `IngresoAlFondo.reembolsar`, con candado por transacción original y clave única por devolución.
- **Prueba negativa:** otra moneda, importe cero, más de lo cobrado, y el reembolso de una cuota común no tocan el fondo.
- **Riesgo residual:** abajo.

## No cubierto
- El servidor de TEST. Crear los dos temas nuevos de Kafka lo hace `despliegue/host/crear-topicos.sh`; lo corrí en local.

## Desvíos del plan
- La primera versión deducía «es del fondo» del tipo de la transacción. R1 mostró que el recargo de quien esperó usa el mismo tipo y va al grupo:
  `garantia` habría anotado plata que nunca recibió. Se sumaron M8 y M9 al plan.

## Riesgos residuales
- **Si el fondo ya gastó el recargo**, el descuento choca con `saldo >= 0` y el evento se reintenta hasta la cola muerta. Ya pasaba con el reverso (R1, P2).
- `test_listar_topicos.py` falla en `dev` por tres archivos ajenos a este cambio.

## Decisiones y ambigüedades
- **Un reembolso no se reversa:** deshacerlo solo en núcleo dejaba la cuota pendiente en `aportes` y el fondo descuadrado. Si fue un error, la persona
  vuelve a pagar la cuota. A confirmar con Pablo.
- **Falta una decisión de negocio:** quién cubre la diferencia cuando el fondo ya gastó un recargo que hay que devolver. A confirmar con Pablo.
- **Desplegar primero `garantia` o `nucleo-financiero` da igual:** el aviso espera en Kafka. Los reembolsos anteriores al despliegue no se avisan: los
  encuentra la consulta.
