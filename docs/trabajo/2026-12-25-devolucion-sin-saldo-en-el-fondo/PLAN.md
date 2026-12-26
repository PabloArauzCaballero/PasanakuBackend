# Plan — Cuando el fondo ya gastó un recargo que hay que devolver

- Fecha: 2026-12-25 · Repo: PasanakuBackend · Rama: `claude/e6-observabilidad-proveedores-20261225-h6` · Predecesor: #1008 (va apilada sobre él)
- Resultado observable: si al fondo no le alcanza para descontar un recargo ya devuelto, queda un pendiente para Tesorería y el evento no reintenta para siempre.
- Kill-test: fondo con Bs 10 y un reverso de Bs 25; hoy la base lo rechaza y el evento falla en cada intento.

## Alcance
- IN: `servicios/garantia` (`IngresoAlFondo`), una tabla nueva por el modelo.
- OUT: la alarma y su procedimiento (van en la rama `-h3`, con las demás), una pantalla, y la herramienta para resolver el pendiente.
- Ambigüedad (DECISION_REQUIRED, preguntada a Pablo): quién cubre la diferencia. Supuesto mientras tanto: nadie automáticamente; lo resuelve una persona.

## Decisiones
| Decisión | Por qué |
|---|---|
| No se descuenta una parte: o todo, o pendiente | Una parte descontada sola sería decidir quién pone el resto |
| Un pendiente no se aplica solo aunque vuelva a haber saldo | Lo resuelve una persona; si no, un aviso repetido lo cobraría sin que nadie lo decida |
| Tabla `devolucion_sin_saldo`, de solo inserción | Está resuelto cuando existe el movimiento con la misma referencia: no hay un estado que se pueda desincronizar |

## H1 — El pendiente queda a la vista
**CA:** Dado un fondo que ya gastó un recargo, cuando llega su reverso o su reembolso, entonces el saldo no cambia, queda un pendiente y el evento se cierra.
**DoD:** pruebas con PostgreSQL y rol real, que fallan sin el arreglo. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducirlo | El evento falla y no queda marcado | prueba en rojo | HECHO |
| H1.S1.M2 | Tabla por el modelo, con RLS y permisos mínimos | Deriva en verde | `generar_ddl.py`, humo | HECHO |
| H1.S1.M3 | Dejar el pendiente y cerrar el evento | Un pendiente por devolución, también repetida o a la vez | `CU29DevolucionSinSaldoTest` | HECHO |
| H1.S1.M4 | Guardias, reporte y PR | Todo en verde | guardias | HECHO |
| H1.S1.M5 | No repartir ni cerrar el fondo con un pendiente abierto (R1) | AP-CU29-02 y AP-CU31-06 | las dos pruebas | HECHO |
| H1.S1.M6 | Que el pendiente se distinga en el registro (R1) | Sale como advertencia | lectura | HECHO |

SIMULACION-65: no aplica doble. Casos `aceptado` (alcanza justo), `limite` (falta un centavo; repetido; vuelve a haber saldo) e `invalido` (el rol no edita ni borra el pendiente).
