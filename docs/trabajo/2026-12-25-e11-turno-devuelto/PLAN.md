# Plan — El banco devuelve una entrega y el turno deja de figurar cobrado (E11)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesores: #1048 (el ciclo termina) y #1064 de E6 (la devolución del banco)
- Rama: `claude/e11-libro-asientos-20261225-h11`. Entra junto con #1064.
- Resultado observable: el banco devuelve la plata de un turno; ese turno deja de figurar cobrado, su período vuelve a estar abierto, el
  grupo no termina hasta que se pague de nuevo, y a quien se había ido le vuelve a corresponder lo que aportó.
- Kill-test: en `dev` nadie escucha `entregas.turno_devuelto`: el turno sigue `COBRADO` y el grupo termina como si la persona hubiera cobrado.

## Alcance
- IN: el oyente en `grupos`, el orden entre avisos, quién cobró, y de quién es un turno devuelto.
- OUT: la devolución misma, el asiento y el pago nuevo (E6); el reparto del cierre (PR 3).

## Decisiones técnicas
- Los dos avisos viajan por temas distintos y pueden llegar al revés: decide la fecha. `turno` guarda la última entrega confirmada
  (`confirmado_en`, ya existía) y la última devolución (`devuelto_en`, nueva).
- `turno.cobrado_por` (nueva) dice quién cobró. La marca de #1048 no se borra (el registro es de solo agregar): deja de valer cuando ese
  turno ya no figura cobrado. Si no hay `cobrado_por` (cobros anteriores), la marca sola alcanza, como hoy.
- Un turno devuelto de alguien que se retiró **después** de cobrar y pagar todo sigue siendo suyo: se le vuelve a pagar. Si se retiró
  **antes** de cobrar, el turno queda sin dueño y le corresponde lo que aportó, como a cualquiera que se va.

## H1 — El turno devuelto
**CA:** Dado un turno pagado que el banco devolvió, cuando llega el aviso, entonces el turno vuelve a estar pendiente y el grupo espera.
**DoD:** pruebas con PostgreSQL y rol real. **Estado:** HECHO (2026-12-30, plata-hecha)

### H1.S1 — El oyente y el esquema
**CA:** repetido o desordenado, el resultado es el mismo. **DoD:** `*CU65TurnoDevuelto*`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Columnas `cobrado_por` y `devuelto_en` | Base nueva, de `test` y de dev iguales, dos veces | comparación de las tres bases | HECHO |
| H1.S1.M2 | El turno vuelve a pendiente y el período a abierto | El grupo no termina; con el pago nuevo, sí | `*CU65TurnoDevuelto*` | HECHO |
| H1.S1.M3 | Avisos al revés y repetidos | La devolución vieja no deshace el pago nuevo; la que llega antes que su entrega la anula | ídem | HECHO |
| H1.S1.M4 | Quien se fue antes de cobrar recupera lo suyo; quien se fue después sigue siendo dueño de su turno | Se anuncia la devolución · el titular es esa persona | ídem | HECHO |
| H1.S1.M5 | Lectura del aviso contra el pacto, en un oyente propio | Lo incompleto se rechaza | `*ConsumidorDeTurnos*` | HECHO |

### H1.S2 — Entrega
**CA:** nada se rompe. **DoD:** regresión y PR. **Estado:** HECHO (2026-12-30, plata-hecha)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Regresión de `grupos` y controles | 0 fallos | suites completas | HECHO |
| H1.S2.M2 | PR | Abierto | URL | HECHO (2026-12-30, plata-hecha): PR #1208 fusionado, `01862b914a` en `dev` (ancestro de `origin/dev`, comprobado con git).  |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El grupo ya terminó cuando llega la devolución | No se reabre | El turno queda pendiente y el pago nuevo lo vuelve a marcar |
