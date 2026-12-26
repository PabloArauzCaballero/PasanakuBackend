# Plan — Armador de tableros: repetir Enter no toca el indicador de al lado (condición 316)

- Fecha: 2026-12-26 · Repo: PasanakuBackend · Base: `dev` 2dbb9fbc1 · Paso 2 de TEST · Revisa: R6 u otra sesión
- Resultado observable: en «Armar un tablero», quien mantiene o repite Enter agrega o quita un solo indicador.
- Kill-test: con dos Enter seguidos sobre «Agregar», el tablero queda con dos indicadores.

## Hechos
- `armador.ts` lleva el foco al «Agregar» siguiente (o al «Quitar» de la fila que ocupó el lugar). El segundo Enter cae ahí.
- Al mover, el foco queda en la misma fila; solo cambia de botón en las puntas, y un segundo Enter deshace el movimiento.

## Alcance
- IN: teclado (Enter y Espacio) en el armador. OUT: doble clic del mouse, y el lugar al que va el foco, que ya está aprobado.
- Decisión: después de llevar el foco a OTRO botón, durante 500 ms ese botón no se activa con el teclado (los demás sí: si la persona se movió, lo eligió), y la repetición automática
  de una tecla apretada nunca activa un botón. 500 ms es el tiempo de doble clic por omisión de Windows. Seguir agregando a ritmo normal anda igual.

## H1 — Un Enter, un indicador
**CA:** dado el foco en «Agregar X», cuando la persona repite o mantiene Enter, entonces se agrega solo X y el foco queda en el siguiente.
**DoD:** `tableros-foco.e2e.ts` y las unitarias de `propios` en verde, typecheck y lint.

### H1.S1 — Freno en el armador
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Prueba que muestra la falla | Falla en `dev` | `playwright test tableros-foco` en rojo por esto | HECHO |
| H1.S1.M2 | Freno en `foco-del-armador.ts`, usado por `armador.ts` | Dos Enter: uno solo; igual al quitar y en la punta al mover | la misma prueba en verde | HECHO |
| H1.S1.M3 | Sin regresión | Lo que ya andaba sigue igual | unitarias de `propios`, `tableros-*.e2e.ts`, typecheck y lint | HECHO |

## Riesgos
| Riesgo | Mitigación |
|---|---|
| Que se pierda un Enter a propósito | Solo dentro de los 500 ms; el foco sigue visible y el siguiente Enter anda |
