# Reporte — garantia sabe si un reclamo frena una restricción

> **AVANCE: 1 / 5 — 20,0 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-marketplace-20261225-h7`
- Peldaño: `TESTED` en las pruebas dirigidas. Suites completas corriendo; sin recorrido con servicios reales.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `cumplimiento` contesta solo sí o no, con permiso propio | `:servicios:cumplimiento:webTest --tests '*FrenoDeReclamoPacto*'` | PASS, 3 pruebas; sin el permiso en la semilla falla: 403 en vez de 200 |

## A medias
### H1.S1.M2 — Cada consulta deja rastro
- Qué anda: tres consultas dejan tres filas y sin origen no hay respuesta (`CU52FrenoDeReclamoTest`, con el rol real de la base).
- Qué no anda: nada conocido.
- Qué falta exactamente: la suite completa de `cumplimiento`.
- Dónde quedó: esta rama; compila.
### H1.S2.M1 — Adaptador con credencial de servicio
- Qué anda: `EfectoDeReclamosPorHttpTest` y `CU27ReclamoEnCursoTest` pasan.
- Qué no anda: nada conocido.
- Qué falta exactamente: la suite completa de `garantia`.
- Dónde quedó: esta rama; compila.
### H1.S2.M2 — El ensayo usa la cuenta real
- Qué anda: `h14.py` restringe con el rol `SERVICIO_GARANTIA` y sin permisos agregados; se lee sin errores de sintaxis.
- Qué no anda: nada conocido.
- Qué falta exactamente: ejecutarlo.
- Dónde quedó: esta rama.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S3.M1 | TODO | que terminen las suites: el stack y las pruebas no corren a la vez |

## Evidencia
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- CI. Recorrido con los servicios levantados.

## Desvíos del plan
- ninguno

## Riesgos residuales
- Hoy nada llama a la restricción: con el permiso arreglado se puede restringir, pero no hay tarea ni pantalla que lo haga.

## Decisiones y ambigüedades
- El rastro usa el tipo `FICHA_PARTICIPANTE`, el más cercano de los que admite la tabla; la justificación dice para qué fue. Confirmar con R4.
- Quién dispara la restricción: consultado a la orquestadora.
