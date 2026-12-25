> **AVANCE: 8 / 8 — 100 %.**

# Reporte — El fondo de garantía ya no conserva plata devuelta si el reverso llega antes que el recargo

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h4`
- Peldaño de evidencia: `TESTED` (PostgreSQL real y rol `svc_garantia`; sin Kafka real ni servicios desplegados)

## Completado
| ID | Qué se logró | Verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | El error, reproducido: 225 donde debe haber 200 | pruebas antes del arreglo | 4 en rojo · `evidencia/H1-rojo.txt` |
| H1.S1.M2 | Tabla `garantia.reverso_sin_recargo` por el modelo (R-GAR-19), con RLS; el rol solo lee e inserta | `aplicar.sql` dos veces, humo | PASS · `evidencia/H1-esquema.txt` |
| H1.S1.M3 | El reverso adelantado se guarda y se resuelve en la transacción que anota el recargo | `CU29ReversoAntesDelRecargoTest` | PASS |
| H1.S1.M4 | Los dos eventos se serializan por transacción original | `CUReversoYRecargoALaVezTest`; sin el candado, 2 en rojo | PASS · `evidencia/H1-rojo.txt` |
| H1.S1.M5 | Duplicados, otra moneda y grupo sin fondo, sin doble efecto | ídem | PASS |
| H2.S1.M1 | Consulta que encuentra los fondos ya afectados | `CUFondosConRecargoYaDevueltoTest` | PASS: encuentra el dañado y no marca tres sanos |
| H2.S1.M2 | Otros consumidores con la misma forma | lectura | `evidencia/H2-otros-consumidores.md` |
| H2.S1.M3 | Suite de garantía y guardias | `evidencia/H1-suite.txt`, `H2-guardias.txt` | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
EN_ESPERA EN_ESPERA ANOTADO_Y_REVERTIDO DUPLICADO DUPLICADO  <- invertido y todo repetido
|RECARGO_MORA   |25.00|          225.00|TRANSACCION_BILLETERA|
|AJUSTE_CONTABLE|25.00|          200.00|REVERSO_TRANSACCION  |
|cabecera|desde_movimientos|
|  200.00|           200.00|
```
- Artifact de capturas: ninguno, sin cambio visual.

### Dinero (regla 91.6)
1. **Movimientos:** un `RECARGO_MORA` y un `AJUSTE_CONTABLE` por el mismo importe, en los tres órdenes: `evidencia/H1-movimientos-y-cuadre.txt`. Este cambio no
   escribe asientos del mayor: los del recargo y su reverso son de `nucleo-financiero`.
2. **Idempotencia:** 40 órdenes al azar con cada evento repetido, con el mismo y con otro `eventoId`; y 25 pares repetidos a la vez sobre un fondo.
3. **Cuadre:** la cabecera del fondo coincide con la suma de sus movimientos.
4. **Reversa:** es el caso que se arregla; nada se edita ni se borra.
5. **Redondeo:** no hay divisiones; el ajuste es por el importe exacto del recargo.

### Seguridad (regla 90.6)
- **Amenaza:** plata ya devuelta que el fondo cree tener y podría usar para cubrir o devolver.
- **Control:** candado por transacción original (`FondoRepositorio.serializarPorTransaccion`), índice único por original, solo inserción, y RLS que
  la reserva al proceso del sistema.
- **Prueba negativa:** `constanciaSellada`: el rol no edita ni borra, y una persona no la lee ni la crea.
- **Riesgo residual:** ver abajo.

## No cubierto
- Kafka real y los servicios desplegados. E12 ofreció correr su prueba con los dos eventos ya publicados.
- La consulta no se corrió en TEST: no accedo a ese servidor. No se sabe si hay fondos afectados.

## Desvíos del plan
- La primera prueba simultánea (150 rondas) pasaba también sin el candado, así que no lo demostraba. Se sumaron dos que fuerzan el cruce.
- `ComoElServicio` se copió idéntica de la rama de T1 (#989), que todavía no está en `dev`.

## Riesgos residuales
- Si el fondo ya gastó ese recargo, el ajuste choca con `saldo >= 0` y el evento se reintenta. Ya era así en el orden normal.
- La cifra de tablas selladas del humo (70) también la cambian otras ramas: quien entra segundo la corrige.

## Decisiones y ambigüedades
- **Los reversos que nunca tengan recargo no se borran:** siguen la retención de `movimiento_fondo`. Un recargo puede reprocesarse mucho después, y sin
  la fila volvería el error. Son solo identificadores, uno por original, y se guardan solo los de aportes (o los que no dicen su origen). Un reverso es
  un acto manual y autorizado, así que son pocos. A confirmar con R1.
- **Los fondos afectados no se corrigen acá:** si la consulta devuelve filas, hace falta un ajuste aprobado por una persona.
