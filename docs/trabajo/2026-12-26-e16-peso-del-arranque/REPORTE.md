# Reporte — La primera carga del backoffice entra en su tope

> **AVANCE: 4 / 4 — 100 %.** La primera carga baja de 569,97 a 465,73 kB. Queda una unitaria roja que ya fallaba en la base.

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e16-peso-del-arranque-20261226`
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Los textos de las explicaciones salen de la primera carga; el enlace «Ver procedimiento» sigue | `ng build`, recorrido de la guía | PASS |
| H1.S1.M2 | El cliente de auditoría sale de la primera carga; el buscador sigue | `ng build`, recorrido de la cabecera | PASS |
| H1.S1.M3 | Con la descarga cortada, la pantalla sigue, el enlace lleva a la guía entera y al navegar se recupera | `nota-de-la-vista.spec.ts` 7/0, `shell.e2e.ts` con la red cortada para ese archivo | PASS |
| H1.S1.M4 | Navegar con un pedido en vuelo que después falla ya no deja el enlace sin sección: se pide una vez más. En la CI fallaba por eso; era un defecto de la pantalla, no de la prueba | `nota-de-la-vista.spec.ts` 8/0 y `shell.e2e.ts` 15/0 en tres vueltas; rojo antes en los dos | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
antes:   Initial total 569.97 kB (150.78 kB comprimido) · ERROR bundle initial exceeded maximum budget
después: Initial total 465.73 kB (128.77 kB comprimido) · build completo, sin aviso de tope
typecheck 0 · lint 0 · accesibilidad 121/0 · recorridos 19/0
unitarias: 2374 pasan, 1 falla: tareas-por-rol.spec.ts «no aparece ninguna tarea nueva sin terminar»
           la misma falla está en la base sin este cambio
```
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- El tiempo de carga real en un servidor. Se midió el peso, no los segundos.

## Desvíos del plan
ninguno

## Riesgos residuales
- Tras publicar otra versión, un panel abierto pide archivos que ya no están: el enlace queda en la guía entera hasta recargar.
- «Ver procedimiento» aparece un instante después de la cabecera.
- Volver a importar desde `nucleo/` o `layout/` un archivo que use el cliente generado mete ese cliente en la primera carga. Lo frena el tope del build.

## Decisiones y ambigüedades
- El tope de `angular.json` no cambió. Para medir el estado previo se levantó solo en la copia local.
