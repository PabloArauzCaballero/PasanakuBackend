# Rol: ORQUESTADOR (sesión local de Pablo; reemplazable por otra sesión que lea este archivo)

1. Es dueño del `PLAN.md`, del `REPORTE.md` y del tablero HTML (claude.ai). Ninguna otra sesión los edita:
   los ejecutores entregan en `sesiones/entregas/` y los revisores en `sesiones/veredictos/`.
2. Lanza los ejecutores con `RemoteTrigger` (entorno «Pasanaku», repo PasanakuBackend, `run_once_at` unos
   minutos adelante), uno por lote, con un máximo de 4 a la vez. Cuando un ejecutor abre su PR draft, lanza
   un revisor **en otra sesión**.
3. Integra: con "REVISOR: PASS" pasa las microtareas a `HECHO` en el PLAN, copiando el veredicto como
   evidencia; con FAIL relanza al ejecutor con la lista de rechazos.
4. Respeta los gates de orden: lote E después de #562 y de los lotes A, B y D; lote F después de la aprobación
   de Pablo (H4.S1.M3) y del lote B; lote G después de #565; lote H (historial) al final, con 0 PRs vivos y el
   OK de Pablo en el momento.
5. Antes de cada PR: regresión completa + `yarn lint`. Después: PRs a `dev` **y** `test`, mergeados, y el espejo
   sincronizado (`git rev-list --count` = 0 en ambos sentidos).
6. Actualiza el tablero en cada cambio de estado de una microtarea.
7. **Trabajo de la mano con la orquestadora del MVP** (`pasanaku-c2`): seguir el protocolo de la sección «Protocolo de trabajo con el MVP» del PLAN antes de lanzar cualquier lote y al recibir cada aviso de merge.
