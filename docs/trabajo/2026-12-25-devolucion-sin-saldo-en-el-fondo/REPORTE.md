> **AVANCE: 6 / 6 — 100 %.**

# Reporte — Cuando el fondo ya gastó un recargo que hay que devolver

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h6`, apilada sobre #1008
- Peldaño de evidencia: `TESTED` (PostgreSQL real y rol `svc_garantia`)

## Completado
| ID | Qué se logró | Verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | Reproducido: con Bs 10 en el fondo y Bs 25 a descontar, el evento falla en cada intento | pruebas sin el arreglo | 5 en rojo · `evidencia/H1-rojo.txt` |
| H1.S1.M2 | Tabla `garantia.devolucion_sin_saldo` (R-GAR-20), de solo inserción | esquema dos veces, humo | PASS · `evidencia/H1-esquema.txt` |
| H1.S1.M3 | Queda un pendiente, el saldo no cambia y el evento se cierra | `CU29DevolucionSinSaldoTest` | PASS |
| H1.S1.M4 | Suite de garantía y guardias | `evidencia/H1-suite.txt`, `H1-guardias.txt` | PASS |
| H1.S1.M5 | Con un pendiente abierto, el fondo no se reparte ni se cierra (R1, P2) | `CU29DevolucionSinSaldoTest`, `CUCierreDelCicloTest` | PASS |
| H1.S1.M6 | El pendiente sale como advertencia en el registro (R1, P2) | lectura del consumidor | código escrito |

## A medias
ninguna

## Pendiente
ninguna dentro de este plan. Fuera de él: la alarma para Tesorería (rama `-h3`) y la herramienta para resolver el pendiente, que espera la decisión.

## Evidencia
Ver la columna de verificación. Artifact de capturas: ninguno, sin cambio visual.

### Dinero (regla 91.6)
1. **Movimientos:** si alcanza, un `AJUSTE_CONTABLE` por el importe entero; si no, ninguno y una fila en `devolucion_sin_saldo`.
2. **Idempotencia:** el mismo aviso repetido, con otro `eventoId`, y aunque el fondo vuelva a tener saldo, no crea otro ni se descuenta solo.
3. **Cuadre:** la cabecera del fondo no se toca cuando queda pendiente.
4. **Reversa:** a la persona se le devuelve todo en `nucleo-financiero`; eso no cambia.
5. **Redondeo:** no hay divisiones ni descuentos parciales.

### Seguridad (regla 90.6)
- **Amenaza:** borrar o cambiar un pendiente para esconder un faltante. **Control:** solo inserción por permiso, trigger y RLS.
- **Prueba negativa:** `sellado`: el rol del servicio no puede editarlo ni borrarlo. **Riesgo residual:** abajo.

## No cubierto
- Kafka real y servicios desplegados en este caso puntual (el camino es el mismo que se recorrió en #1008).

## Desvíos del plan
ninguno

## Riesgos residuales
- Mientras el pendiente no se resuelve, el fondo sigue usando el saldo que le queda.
- Hasta que entre la alarma, el pendiente se ve en la base y como advertencia en el registro.
- **Un pendiente sin resolver frena la devolución del fondo a todo el grupo.** Es lo prudente, pero exige que alguien lo resuelva: por eso hace falta la decisión.

## Decisiones y ambigüedades
- **DECISION_REQUIRED (Pablo):** quién cubre la diferencia. Supuesto: nadie automáticamente; lo resuelve Tesorería.
