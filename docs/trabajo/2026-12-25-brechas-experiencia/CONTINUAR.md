# Continuar desde otra cuenta

Corte: 2026-12-25 22:45 (Bolivia), 02:45 UTC del 26. Antes de actuar, comprobá en GitHub lo que pudo cambiar.
Este repositorio es público: lo reservado no está acá, lo tiene el dueño del producto en un archivo privado.

## Leer en este orden

1. `docs/operacion/fusion/RETOMAR.md`, rama `claude/f1-retomar-20261226`: commits, vistos, orden y controles de fusión.
2. `REGLAS-SESIONES.md`, en esta carpeta: reglas y las 306 condiciones numeradas.
3. `docs/trabajo/2026-12-25-d1-pases/` (`PLAN-B.md`, `GUIA-DEL-PASE.md`, `PASOS-DE-LA-PERSONA.md`), rama `claude/d1-pases-20261225`.
4. `INVENTARIO.md`, `PLAN.md` y `SEGUNDA-TANDA.md`, en esta carpeta: qué se pidió.
5. El `REPORTE.md` de cada carril, en `docs/trabajo/2026-12-25-<carril>/` de su rama `claude/<carril>-20261225` o `-hN`.

## Estado

| Qué | Commit | Situación |
|---|---|---|
| `dev` | `0f9d66ea4` | entró #1200 a las 02:45 UTC |
| `test` | `a1cea2507` | se despliega sola al fusionar |
| `main` | `38e5fe977` | producción, sin este lote |
| Cuarta tanda, #1189 | `2f73f64ad` | ya no se fusiona aparte: está entera dentro de #1196 |
| Última tanda, #1196 | `61372503e` | **CI en rojo, no fusionar**: «E2E del backoffice, parte 2», 8 pruebas de pantallas angostas (altas, gasto, cobro, «Generar un estado» y la guía). La arreglan E14 y E16; el commit va a cambiar. Los siete vistos sobre `61372503e` están completos; se renuevan por la diferencia |
| Corrida chica | `04b7b7333` | la arma E5 sobre `61372503e` y entra dentro de #1196; ya trae la 303 final (`10556ae07`) |
| Avisos y anuncios, #1202 | `dcd6582cd` | borrador, paso 2 |
| Cuota con código, #1197 | — | borrador, paso 2; necesita la app de E2 |
| Todo junto a `test`, #1198 | — | borrador; no fusionar, reemplazarlo por el PR del pase |

Medido a las 22:38: realizado 842/953 tareas (88,4 %); de 1.486 cambios, aprobados 783 (52,7 %), en `dev` 461 (31 %),
en TEST 274 (18,4 %).

## Qué sigue

0. Arreglar esas pantallas sin tocar las pruebas, correr local las tres partes con `scripts/ci/correr_e2e_backoffice.sh`, y sumar en la
   misma punta lo de la corrida chica que ya tenga vistos: ahorra una CI entera.
1. Fusionar #1196 a `dev` cuando toda su CI esté verde, iPhone incluido, y los vistos cubran la diferencia con `61372503e`. Contiene
   #1189 y #1200. Unida a `dev` `0f9d66ea4` da su mismo árbol (`26dde56e33a4`); si `dev` se movió, repetir esa comprobación
   con `git merge-tree --write-tree origin/dev 61372503e` y, si difiere, unir `dev` y correr la CI de nuevo.
2. Esperar `dev` en verde, incluido «Punta a punta financiero», que no corre en los PR. Su verde solo
   prueba el envío de eventos: en nucleo-financiero ejecuta cero pruebas (305). El recorrido del dinero lo cubre T2 con servicios
   reales sobre el commit final, obligatorio antes de TEST.
3. #1017 (documentos).
4. Corrida chica: 285, 296, 262 (partes 2 y 3), 300, 299, 281, guion del operador, extracto de E4, texto de AP-CU11-25,
   303 (semillas de tarifas sin repetidos; obligatoria para el paso 1)
   y, si llega con vistos, 302.
   Escritos y en revisión: 303 `4d2f017f0`, AP-CU11-25 `b575dc935` y contrato «3» de la app `6381968a3`. Falta corregir el extracto
   (`89e12bcba` no entra así; detalle en el REPORTE de E4, rama `-h26`).
5. Comparación (275), ensayo de datos y ensayo del pase sobre el commit final de `dev`. PR a `test`.
6. Paso 1 de TEST. Objetivo: domingo 27, 08:00 a 14:00 de Bolivia, si están las personas y el servidor preparado.
7. Paso 2: visuales de app y webs, cuota con código, 286, 224 (bandeja), anuncios, alta y enlaces.
8. Pasada final de cada flujo en tres escenarios (ideal, límite y errores), repetida hasta que no quede nada grave.
9. Condiciones de PRODUCCIÓN y recién después `main`. Al retomarlas, la primera es la 298.

Sin confirmar que se haya empezado: 302 (invitar por número). Si no llega con vistos, va al paso 2 y el aviso a quienes prueban
dice que usen el enlace del grupo.
Decisión pendiente del dueño (producción, 268, E12 `-h32`): al último superusuario no se le puede quitar el rol; ¿se lo puede
suspender de urgencia, con aviso de que no queda ninguno?
El ensayo del pase sobre el commit final no está hecho: pasos en el REPORTE de T1, rama `claude/t1-permisos-reales-20261225-h28`.

Prueba de punta a punta (T2, rama de T2, `af7e0ee1d`, REPORTE y matriz v8), hecha sobre `50c9180b7`. Antes de abrir TEST falta, sobre
el commit final: quitar un acceso (276), la invitación con #1200, las devoluciones, y por el guion completo la recarga trabada y la
entrega del turno. Hallazgo abierto, no mueve plata: la entrega pagada queda sin fecha ni importe entregado; es la 304, paso 2, E1.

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
- No tocar los PR de Pablo, dependabot ni #972. #1200 ya está en `dev`. No fusionar #1199 aparte.
- `1e8b4b37d` y `3e5991fe2` no entran.
