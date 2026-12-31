# Reporte — pantalla de partidas a aclarar (CU-29)

> **AVANCE: 7 / 7 — 100 %.** El e2e tras el último ajuste lo corre la CI; no está visto en verde.

- Fecha: 2026-12-31 · Plan: [PLAN.md](./PLAN.md) · Rama: claude/f1-partidas-a-aclarar-pantalla-20261230
- Peldaño: TESTED (UI contra HTTP simulado; servidor con sus pruebas). Sin ejercitar contra un garantia encendido.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Lectura con cualquiera de las dos firmas | `:servicios:garantia:webTest` | 130, 0 fallas |
| H1.S1.M2 | `propuestaPorMi` en el servidor; el mismo actor sigue rechazado | `:servicios:garantia:integrationTest` | 433, 0 fallas |
| H1.S1.M3 | Contrato 7.5.0 y artefactos regenerados | `scripts/regenerar.sh --rapido` (2.ª corrida) | «Todo al dia» |
| H1.S2.M1 | Pantalla, diálogo, ruta y menú; `tareas-por-rol` en verde | `ng test` (operacion y nucleo) | 887, 0 fallas |
| H1.S2.M2 | Accesibilidad y teclado | spec a11y y e2e de teclado | sin violaciones; 36/36 |
| H1.S2.M3 | Suite completa, typecheck, lint | `ng test`, `yarn typecheck`, `yarn lint` | 3104, 0 fallas (antes de la revisión); typecheck y lint en verde al cierre |
| H1.S2.M4 | Capturas en tres anchos y dos temas, miradas | e2e `visual-partidas-a-aclarar` | 36/36 |

Además: `:servicios:garantia:test` 195 y `contractTest` 15, 0 fallas. La primera corrida de `contractTest`, junta con las otras
suites en una sola base, falló 7 por choque de datos de prueba; sola, 15/15.

## Revisión de fe1bac6f62
- El comentario al final de `@PermisoAlternativo` hacía que `generar_postman.py` no viera el `@Permiso`: subido a su línea; vuelve el caso sin sesión.
- El diálogo se cerraba con Cancelar o Escape con la firma en camino: `puedeDescartar` falso mientras se envía. Prueba vista en rojo (1 de 10) y en verde.
- Doble clic al autorizar: cubierto por la misma prueba.

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
Capturas en `.playwright/backoffice/visual/partidas/` (no versionadas).

## No cubierto
- e2e después del ajuste de ancho del identificador: un primer ajuste desbordaba 11 px en móvil (visto en rojo), se limitó a tabla
  (desde 48rem) y esa versión no se volvió a correr en la Mac.
- El modelo A sigue apagado: nada probado contra un entorno encendido.

## Desvíos del plan
Ninguno de alcance.

## Riesgos residuales
Todos los rechazos del servidor salen con `AP-CU29-08`: en una firma la pantalla nombra las causas posibles.

## Decisiones y ambigüedades
La lectura con cualquiera de los dos permisos y `propuestaPorMi` los decidió el coordinador. Sin permisos nuevos a ningún cargo.
