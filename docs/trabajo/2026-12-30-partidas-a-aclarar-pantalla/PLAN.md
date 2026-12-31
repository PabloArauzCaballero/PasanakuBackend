# Plan — pantalla de partidas a aclarar (CU-29)

- Fecha: 2026-12-31 · Rama: claude/f1-partidas-a-aclarar-pantalla-20261230 · Predecesor: #1275
- Resultado observable: en el backoffice, quien tiene REPARTO_RECARGOS_PREPARAR propone devolver una partida y otra persona con
  REPARTO_RECARGOS_AUTORIZAR la autoriza viendo importe y destino; con el modelo A apagado la pantalla lo explica.
- Kill-test: `tareas-por-rol.spec.ts` sigue en rojo por las dos firmas sin pantalla.

## Alcance
- IN: la lectura abre con cualquiera de los dos permisos y dice `propuestaPorMi` (contrato garantia 7.5.0, decidido por el
  coordinador); pantalla, diálogo, ruta, menú, pruebas de UI y e2e.
- OUT: encender el modelo A; dar permisos a cargos; agregar la tarea a `tareas-que-no-cierran.txt` o a `CONDICIONALES`; datos de
  personas en la lectura.
- Ambigüedades: todos los rechazos del servidor salen con `AP-CU29-08`; en la lista ese código solo significa «apagado»; en una
  firma la pantalla nombra las causas posibles y vuelve a leer la lista. No se cambia el contrato de errores.

## H1 — La devolución de una partida se puede terminar desde el backoffice
**CA:** dado una partida pendiente, cuando una persona la propone y otra la autoriza, entonces las dos lo hacen desde la pantalla y
la que propuso no ve «Autorizar». **DoD:** `tareas-por-rol` y la suite del backoffice en verde, lint, e2e con capturas miradas.
**Estado:** EN CURSO

### H1.S1 — Servidor
**CA:** cualquiera de los dos permisos lee; el mismo actor sigue rechazado. **DoD:** pruebas de garantia en verde.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Lectura con cualquiera de los dos permisos | 401 sin sesión, 403 sin ninguno | `PartidasAAclararWebTest` | EN CURSO |
| H1.S1.M2 | `propuestaPorMi` calculado en el servidor | verdadero solo para quien propuso, que no autoriza | `CU29PartidaAAclararTest` | TODO |
| H1.S1.M3 | Contrato 7.5.0 y artefactos regenerados | `regenerar.sh` sin cambios | segunda corrida | TODO |

### H1.S2 — Pantalla
**CA:** cuatro estados, apagado explicado, sin doble envío, permisos iguales a los del servidor. **DoD:** specs, typecheck, lint.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Lista, diálogo de las dos firmas, ruta y menú | la pantalla cumple el CA | `partidas-a-aclarar.spec.ts` | TODO |
| H1.S2.M2 | Accesibilidad y teclado | sin violaciones axe, foco en el diálogo | spec a11y y e2e | TODO |
| H1.S2.M3 | Suite completa, typecheck, lint | verde | `yarn test`, `yarn lint` | TODO |
| H1.S2.M4 | E2E con capturas en tres anchos y dos temas | capturas miradas | `yarn e2e` dirigido | TODO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Esconder el botón se confunda con control | devolución por una sola persona | el rechazo está en el servidor y en la base, con prueba |
