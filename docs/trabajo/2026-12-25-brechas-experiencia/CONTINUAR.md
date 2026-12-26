# Continuar desde otra cuenta

Corte: 2026-12-25 22:45 (Bolivia), 02:45 UTC del 26. Antes de actuar, comprobá en GitHub lo que pudo cambiar.
Este repositorio es público: lo reservado no está acá, lo tiene el dueño del producto en un archivo privado.

## Leer en este orden

1. `docs/operacion/fusion/RETOMAR.md`, rama `claude/f1-retomar-20261226`: commits, vistos, orden y controles de fusión.
2. `REGLAS-SESIONES.md`, en esta carpeta: reglas y las 314 condiciones numeradas.
3. `docs/trabajo/2026-12-25-d1-pases/` (`PLAN-B.md`, `GUIA-DEL-PASE.md`, `PASOS-DE-LA-PERSONA.md`), rama `claude/d1-pases-20261225`.
4. `INVENTARIO.md`, `PLAN.md` y `SEGUNDA-TANDA.md`, en esta carpeta: qué se pidió.
5. El `REPORTE.md` de cada carril, en `docs/trabajo/2026-12-25-<carril>/` de su rama `claude/<carril>-20261225` o `-hN`.

## Estado

| Qué | Commit | Situación |
|---|---|---|
| `dev` | `0f9d66ea4` | entró #1200 a las 02:45 UTC |
| `test` | `2cb096d08` (entró #1199) | se despliega sola al fusionar |
| `main` | `38e5fe977` | producción, sin este lote |
| Cuarta tanda, #1189 | `2f73f64ad` | ya no se fusiona aparte: está entera dentro de #1196 |
| Paso 1 completo, #1196 | `5abea7ed5` | punta CONGELADA; CI desde las 04:31 UTC. Es `16d7ae1b8` (seis vistos, falta R1) sin la pieza `83e57687c` (313), que falló en la CI. Unida a `dev` `0f9d66ea4` da su mismo árbol. Vistos renovados: R1, R2, R4, R5, R6 y R7. Falta R3. **CI con un solo rojo** (`CU25ReaperturaDelPlazoTest`, garantía, 05:01 UTC): es la prueba, que falla entre las 04:00 y las 12:00 UTC, no el producto (314). E13 la corrige en #1196: sale un commit nuevo que cambia solo pruebas y se repite la CI |
| Avisos y anuncios, #1202 | `dcd6582cd` | borrador, paso 2 |
| Cuota con código, #1197 | — | borrador, paso 2; necesita la app de E2 |
| Todo junto a `test`, #1198 | — | borrador; no fusionar, reemplazarlo por el PR del pase |

Medido a las 22:38: realizado 842/953 tareas (88,4 %); de 1.486 cambios, aprobados 783 (52,7 %), en `dev` 461 (31 %),
en TEST 274 (18,4 %).

## Qué sigue

1. Fusionar #1196 a `dev` cuando toda la CI de `5abea7ed5` esté verde, iPhone incluido, con los vistos renovados. Si `dev` se
   movió, comprobar con `git merge-tree --write-tree origin/dev 5abea7ed5` que dé el árbol de ese commit; si difiere, unir `dev`
   y correr la CI de nuevo.
2. Esperar `dev` en verde, incluido «Punta a punta financiero», que no corre en los PR. Su verde solo
   prueba el envío de eventos: en nucleo-financiero ejecuta cero pruebas (305). El recorrido del dinero lo cubre T2 con servicios
   reales sobre el commit final, obligatorio antes de TEST.
3. #1017 (documentos).
4. Lo que quedó afuera de esa punta va al paso 2 (por ejemplo, el extracto de E4 si no entró: comprobarlo).
5. Comparación (275), ensayo de datos y ensayo del pase sobre el commit final de `dev`. PR a `test`.
6. Paso 1 de TEST. Objetivo: domingo 27, 08:00 a 14:00 de Bolivia, si están las personas y el servidor preparado.
7. Paso 2: visuales de app y webs, cuota con código, 286, 224 (bandeja), anuncios, alta y enlaces.
8. Pasada final de cada flujo en tres escenarios (ideal, límite y errores), repetida hasta que no quede nada grave.
9. Condiciones de PRODUCCIÓN y recién después `main`. Al retomarlas, la primera es la 298.

Decisión pendiente del dueño (302): por número invita solo quien administra el grupo; ¿o cualquier integrante activo? Queda lo primero.
Decisión pendiente del dueño (marca, 54): el enlace del grupo y el título de la app dicen «Aporteo»; el resto, «AportaYa».
Decisión pendiente del dueño (producción, 268, E12 `-h32`): al último superusuario no se le puede quitar el rol; ¿se lo puede
suspender de urgencia, con aviso de que no queda ninguno?
Ensayo del pase hecho por T1 con datos, ida y vuelta (`a1cea2507` a `7db59ce4c`): bien, corte 144 s y vuelta atrás 169 s. REPORTE en `39fc77825`,
rama `claude/t1-permisos-reales-20261225-h28`. Sin medir: cuánto tarda el servidor real en construir las imágenes (D1).

Prueba de punta a punta (T2, su rama, vuelta 17, sobre `7db59ce4c`, 17 servicios, base vacía): pasan el dinero completo con cada
pedido dos veces y el libro cuadrado, invitar por número, revocar, y servicios caídos. E4 vio las invitaciones en la app.
Base con datos sintéticos, de `test` `2cb096d08` a ese código (D1, `datos.sh`): bien, no se pierde ninguna fila y el libro cuadra. No es
una copia del TEST real: eso es el paso 3-B de la guía, en el servidor y antes del corte.
Hallazgo abierto, no mueve plata: la entrega pagada queda sin fecha ni importe entregado; es la 304, paso 2, E1.

## Trabajo que NO está en GitHub

App y visuales (E2), alta y chats (E7), visuales de las webs (E10) y enlaces (E9). Cada sesión dejó un `git bundle` en su
chat; el dueño los baja y los adjunta. E8 y E15 dejaron además respaldos de trabajo solo de producción. Se recuperan con
`git bundle verify <archivo>` y `git fetch <archivo> 'refs/heads/*:refs/heads/rescate/*'`.
El respaldo de E15 se apoya en ramas `-h19` y `-h21` de E15 y `-h18` de E11: no borrar ramas.

## Reglas que no se negocian

- A `dev`: PR propio, visto sobre el commit exacto, CI verde. Dinero, identidad y permisos, control completo.
- A `test`: solo quien coordina, con respaldo hecho, autodespliegue en pausa y las condiciones del paso 1 cumplidas.
- Al fusionar a `test`, ni el título del PR ni el mensaje pueden decir `[skip ci]`: no se construiría la app y TEST quedaría
  cerrado. Si «APK de prueba (Android)» no arranca, se lanza a mano sobre `test`. Ver el paso 5 de la guía (`aafaecd02`).
- Nunca saltear protecciones, borrar ramas, publicar secretos ni describir acá una falla abierta.
- No tocar los PR de Pablo, dependabot ni #972. #1200 ya está en `dev` y #1199 en `test`.
- `1e8b4b37d` y `3e5991fe2` no entran.
