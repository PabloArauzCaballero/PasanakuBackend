# Continuar desde otra cuenta

Corte: 2026-12-25 22:45 (Bolivia), 02:45 UTC del 26. Antes de actuar, comprobá en GitHub lo que pudo cambiar.
Este repositorio es público: lo reservado no está acá, lo tiene el dueño del producto en un archivo privado.

## Leer en este orden

1. `docs/operacion/fusion/RETOMAR.md`, rama `claude/f1-retomar-20261226`: commits, vistos, orden y controles de fusión.
2. `REGLAS-SESIONES.md`, en esta carpeta: reglas y las 303 condiciones numeradas.
3. `docs/trabajo/2026-12-25-d1-pases/` (`PLAN-B.md`, `GUIA-DEL-PASE.md`, `PASOS-DE-LA-PERSONA.md`), rama `claude/d1-pases-20261225`.
4. `INVENTARIO.md`, `PLAN.md` y `SEGUNDA-TANDA.md`, en esta carpeta: qué se pidió.
5. El `REPORTE.md` de cada carril, en `docs/trabajo/2026-12-25-<carril>/` de su rama `claude/<carril>-20261225` o `-hN`.

## Estado

| Qué | Commit | Situación |
|---|---|---|
| `dev` | `bb206ad7e` | verde |
| `test` | `a1cea2507` | se despliega sola al fusionar |
| `main` | `38e5fe977` | producción, sin este lote |
| Cuarta tanda, #1189 | `2f73f64ad` | aprobada; al corte faltaban «Release iOS» y «Los cinco corredores» |
| Última tanda, #1196 | `61372503e` | CI corriendo; incluye #1189 y #1200. Conformes R4, R5 y R7. Faltan R1, R2, R3 y R6 |
| Corrida chica | `759e7cb77` | la arma E5 sobre `61372503e`; sin compilar entera, faltan el extracto y la 303 |
| Avisos y anuncios, #1202 | `dcd6582cd` | borrador, paso 2 |
| Cuota con código, #1197 | — | borrador, paso 2; necesita la app de E2 |
| Todo junto a `test`, #1198 | — | borrador; no fusionar, reemplazarlo por el PR del pase |

Medido a las 22:38: realizado 842/953 tareas (88,4 %); de 1.486 cambios, aprobados 783 (52,7 %), en `dev` 461 (31 %),
en TEST 274 (18,4 %).

## Qué sigue

1. Fusionar #1189 a `dev` cuando su CI esté toda en verde y `dev` siga en `bb206ad7e`. Esperar `dev` en verde.
2. #1017 (documentos).
3. #1196, con su CI en verde y los vistos que faltan sobre `61372503e`.
4. Corrida chica: 285, 296, 262 (partes 2 y 3), 300, 299, 281, guion del operador, extracto de E4, texto de AP-CU11-25,
   303 (semillas de tarifas sin repetidos; obligatoria para el paso 1)
   y, si llega con vistos, 302.
5. Comparación (275), ensayo de datos y ensayo del pase sobre el commit final de `dev`. PR a `test`.
6. Paso 1 de TEST. Objetivo: domingo 27, 08:00 a 14:00 de Bolivia, si están las personas y el servidor preparado.
7. Paso 2: visuales de app y webs, cuota con código, 286, 224 (bandeja), anuncios, alta y enlaces.
8. Pasada final de cada flujo en tres escenarios (ideal, límite y errores), repetida hasta que no quede nada grave.
9. Condiciones de PRODUCCIÓN y recién después `main`. Al retomarlas, la primera es la 298.

## Trabajo que NO está en GitHub

App y visuales (E2), alta y chats (E7), visuales de las webs (E10) y enlaces (E9). Cada sesión dejó un `git bundle` en su
chat; el dueño los baja y los adjunta. E8 y E15 dejaron además respaldos de trabajo solo de producción. Se recuperan con
`git bundle verify <archivo>` y `git fetch <archivo> 'refs/heads/*:refs/heads/rescate/*'`.
El respaldo de E15 se apoya en ramas `-h19` y `-h21` de E15 y `-h18` de E11: no borrar ramas.

## Reglas que no se negocian

- A `dev`: PR propio, visto sobre el commit exacto, CI verde. Dinero, identidad y permisos, control completo.
- A `test`: solo quien coordina, con respaldo hecho, autodespliegue en pausa y las condiciones del paso 1 cumplidas.
- Nunca saltear protecciones, borrar ramas, publicar secretos ni describir acá una falla abierta.
- No tocar los PR de Pablo, dependabot ni #972. No fusionar #1199 ni #1200 aparte: su cambio ya va en #1196.
- `1e8b4b37d` y `3e5991fe2` no entran.
