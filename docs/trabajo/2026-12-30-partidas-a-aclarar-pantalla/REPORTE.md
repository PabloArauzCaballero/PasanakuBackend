# Reporte — pantalla de partidas a aclarar (CU-29)

> **AVANCE: 7 / 7 — 100 %.**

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
| H1.S2.M3 | Suite completa, typecheck, lint | `ng test`, `yarn typecheck`, `yarn lint` | 3104, 0 fallas (antes de la revisión); 887 al cierre; typecheck y lint en verde al cierre |
| H1.S2.M4 | Capturas en 360, 700, 834 y 1440 px, claro y oscuro, miradas | e2e `visual-partidas-a-aclarar` | 48/48 |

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
Capturas en `.playwright/backoffice/visual/partidas/` (no versionadas): `datos.{movil,angosto,tablet,escritorio}.{light,dark}.png`.

La tabla tapaba la situación en 700 y 834 px (visto en rojo con la comprobación `nadaTapado` del e2e): `ap-tabla-de-datos` no parte
los `code`, así que el ajuste de ancho anterior no surtía efecto. Ahora el identificador se muestra abreviado (entero al copiar y en
el diálogo) y el origen va debajo, en la misma columna.

## No cubierto
- El modelo A sigue apagado: nada probado contra un entorno encendido.
- En 700 px el botón de copiar pasa a la línea de abajo del identificador; no tapa nada.

## Desvíos del plan
Ninguno de alcance.

## Riesgos residuales
Todos los rechazos del servidor salen con `AP-CU29-08`: en una firma la pantalla nombra las causas posibles.

## Decisiones y ambigüedades
La lectura con cualquiera de los dos permisos y `propuestaPorMi` los decidió el coordinador. Sin permisos nuevos a ningún cargo.
