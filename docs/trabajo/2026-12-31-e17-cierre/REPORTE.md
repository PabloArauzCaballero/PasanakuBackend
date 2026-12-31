> **AVANCE: 7 / 7 — 100 %.**

- Fecha: 2026-12-31 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-e17-cierre-20261231`
- Peldaño: `TESTED`. Nada se probó con los servicios juntos ni en un ambiente desplegado.

El detalle de cada punto, los supuestos y las preguntas al dueño están en el
[reporte de E17](../2026-12-31-final-e17/REPORTE.md), sección «Cierre de la revisión».

## Completado
H1.S1.M1 a M7: ver la tabla del reporte de E17.

## A medias
ninguna

## Pendiente
Punto 2 de la revisión (qué cargo es la segunda persona): decisión del dueño; los permisos no se tocaron.

## Evidencia
`evidencia/firma-en-rojo.txt`.

## No cubierto
Servicios juntos, Kafka, Docker, humo de Postman, TEST y la CI. El punto 4 no se vio en rojo antes.

## Rojos de la primera CI del PR

| Rojo | Causa | Arreglo | Comprobado en local |
|---|---|---|---|
| `testBarrido` de inversiones | `CU123DosPersonasTest` tenía 306 líneas (límite 300) | Partida en flujo, pruebas en la base y lo común; mismas pruebas | 10 + 14 en verde, `testBarrido` en verde |
| E2E móvil, claro y oscuro | El botón «Actualizar administradores de grupos» no se partía y ensanchaba la página con las fuentes de Linux | El texto del botón puede partirse en esa sección | Reproducido en rojo a 340 px, verde después; 12/12 a los anchos de siempre |
| App: tres códigos sin texto (lo tapaba el rojo anterior) | `AP-CU68-13`, `18` y `19` son del backoffice | La prueba anota por qué no llegan a la app | 8/8 |
| `dart analyze` de `diseno_flutter` | No demostrada del todo: ver abajo | Ninguno | — |

### `characters` en `diseno_flutter`

- Demostrado: la corrida roja y la verde de `dev` tienen la misma versión de Flutter, las mismas claves de caché y el mismo
  hash de tarea de turbo. `characters` llega transitivo (así figura en el `pubspec.lock`, igual que en `dev`). El error
  exacto solo sale en local si `characters` falta en `.dart_tool/package_config.json` mientras analiza.
- Hipótesis: `diseno-flutter#typecheck` no depende de su propio `build`, que ahí mismo corre `flutter pub get`, así que
  pueden correr a la vez. En 71 análisis locales con `pub get` en paralelo no se reprodujo.
- No se declaró la dependencia: ya está resuelta en el lock, declararla no cambia lo que lee el analizador.
- Si vuelve a pasar: hacer que ese `typecheck` dependa del `build` del mismo paquete en `turbo.json`.

No cubierto en local: 16 comparaciones de imágenes de la app, que en Mac difieren (las referencias son de Linux).
