> **AVANCE: 7 / 7 — 100 %.**

# Reporte — «Solicitudes escaladas» muestra la cola real

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e5-soporte-20261225-h8`
- Peldaño de evidencia alcanzado: `TESTED` (la interfaz se probó con el servidor simulado)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Operación › Solicitudes escaladas pide `GET /grupos/solicitudes-escaladas` y muestra las filas | `ng test` | PASS |
| H1.S1.M2 | Quien no entra a Admisiones ve la cola sin enlaces que lo reboten, y a quién le toca | `ng test` | PASS |
| H1.S1.M3 | La explicación cuenta la regla de 48 h (antes hablaba de un puntaje de riesgo que no existe) | `ng test` | PASS |
| H1.S2.M3 | 24 capturas miradas: 4 casos × 3 anchos × 2 temas, consola limpia | `playwright test visual-solicitudes-escaladas` | PASS |
| H1.S2.M1 | Unitarias, tipos, lint y controles del CI | `ng test`, `yarn lint`, scripts de `scripts/` | PASS |
| H1.S2.M2 | Todos los E2E del backoffice | `playwright test --trace off` | PASS |
| H1.S2.M4 | Lista de pantallas que dicen «no disponible» (abajo) | búsqueda en `src/app` contra los contratos | hecha |

## A medias
ninguna

## Pendiente
ninguna

## Pantallas que dicen «no disponible» (solo lista, sin arreglar)
| Pantalla | ¿En el menú? | ¿Hay servidor? |
|---|---|---|
| Operación › Solicitudes escaladas | sí | **sí**: arreglada en este trabajo |
| Alerta de riesgo temprano de un grupo (`/cumplimiento/alertas/:id`, CU-97) | no | no |
| Detalle de un acta (`/cumplimiento/actas/:id`) | no | no; hay lista, no ficha |
| Reclamo en Cumplimiento (`/cumplimiento/reclamos/:id`) | no | sí, y manda a Operación › Reclamos |
| Cumplimiento › Cuentas destino | sí | pide el identificador a mano: no hay lista publicada |
| Alta de campaña (segmento y espacio) | sí | pide el identificador a mano: no hay lista publicada |

## Evidencia
```text
ng test --watch=false
 Test Files  314 passed (314)
      Tests  1931 passed (1931)

yarn typecheck && yarn lint
TODO OK

playwright test visual-solicitudes-escaladas --trace off
  24 passed (1.5m)

playwright test --trace off
  675 passed (26.5m)

12 verificadores y 6 generadores del CI: salida 0, sin archivos cambiados
```
- Capturas: no se versionan. Las genera `e2e/visual-solicitudes-escaladas.e2e.ts` en `.playwright/backoffice/visual/escaladas/`.

## No cubierto
- Los E2E corrieron antes de unir el `dev` del 25/12 a las 09:02; esa unión no trajo cambios de `apps/backoffice`.
- Contra un servidor real: la cola se probó con respuestas simuladas con la forma del contrato.
- La lista salió de buscar textos y contratos, no de entrar con cada cargo.
- La cola trae como mucho 200 filas (límite del contrato); la pantalla no avisa si hay más.

## Desvíos del plan
- El encargo decía «llevar la entrada a la cola real». No es una redirección a Admisiones: operación y soporte ven la
  entrada, pero Admisiones es solo de `ADMIN_PLATAFORMA` y los rebotaría.
- Se quitó el formulario para abrir por identificador: era el rodeo por no tener lista, y sigue en Admisiones.

## Riesgos residuales
- La misma cola se ve en dos lugares (acá y en Admisiones con el filtro «Escalada»). Comparten la consulta y la tabla.

## Decisiones y ambigüedades
- `OPERATIONS_MANAGER` tiene `SOLICITUD_INGRESO_RESOLVER`, pero decidir exige `ADMIN_PLATAFORMA` o ser el organizador.
  La orquestadora indicó (2026-12-25) que el servidor acepte ese permiso, salvo a quien participe u organice el grupo; lo
  hace E13. Hasta entonces esta pantalla no le ofrece resolver.
- Cuentas destino necesita un buscador (queda en la lista de E5) y el alta de campaña, listas (pasa a E8).
