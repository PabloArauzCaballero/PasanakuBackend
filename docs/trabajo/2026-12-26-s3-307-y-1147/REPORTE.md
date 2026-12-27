# Reporte — Límites de las invitaciones por número (307) y esquemas de eventos (#1147)

> **AVANCE: 13 / 13 — 100 %.**

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/s3-307-y-1147-20261226` · Base: `2dd060be4`
- Peldaño de evidencia alcanzado: `TESTED`. Falta la CI, la revisión de otra persona y probarlo en TEST.

## Qué cambia
**307.** El tope ya existía: 20 invitaciones por persona en 24 horas (`politica_token`), contadas en la base de identidad con un candado por persona. No se inventó otro valor. Ahora todo número pasa por ese tope y recibe la misma respuesta. Quien ya integra el grupo se entera al canjear, y su enlace no se gasta. La app explica el límite, no ofrece reintentar, conserva lo escrito y lleva al enlace del grupo.

**#1147.** Se trajo `d520cff08` y se le enseñó al control a leer dos avisos escritos después: el de garantía que se vuelve a publicar con datos agregados y los de medidas de cuenta. Lo que no puede leer sigue dando rojo.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Todo número pasa por el tope y recibe la misma respuesta | `:servicios:grupos:webTest` | PASS, 262 |
| H1.S1.M2 | Un número suprimido tiene invitación y no se pide ningún envío | `:servicios:grupos:integrationTest` | PASS, 484 (base real) |
| H1.S1.M3 | El tope aguanta pedidos a la vez | `:servicios:identidad:integrationTest --tests '*CU69*'` | PASS, 29; `CU69EmisionYAuditoriaTest` 4 |
| H1.S2.M1 | La app explica el límite sin borrar nada | `yarn workspace @aportaya/movil test:suite` | PASS, 3198 en toda la app; 4 omitidas que ya estaban |
| H1.S2.M2 | Se ve bien en 360, 768 y 1280, claro y oscuro, y con letra al doble | 8 capturas miradas | PASS |
| H2.S1.M1 | Lo propio de #1147 sobre la base, tres choques resueltos | revisión del diff | PASS |
| H2.S1.M2 | 274 esquemas, 292 avisos leídos, 0 sin leer | `registrar_esquemas.py extraer --verificar` | PASS, 0 con deriva |
| H2.S1.M3 | El control ve cada falla puesta | `test_controles_en_rojo.py esquemas` | PASS, 4 vistas; `test_registrar_esquemas.py` 16 |
| H3.S1.M1 | Generados y guardias al día | `regenerar.sh`, `verificar_boveda.py`, `verificar_criterios.py`, `verificar_frontend.py movil` | PASS |
| H3.S1.M2 | Formato y barrido | `./gradlew spotlessCheck testBarrido` | PASS |
| H4.S1.M1 | Quien ya integra el grupo lo lee, también con el grupo lleno o con admisión humana, y su enlace no se gasta | `:servicios:grupos:integrationTest` y `webTest` | PASS, 491 y 264 |
| H4.S1.M2 | El control ve cuando el código deja de decir el tipo de un dato | `test_controles_en_rojo.py esquemas` | PASS, 5 vistas; `test_registrar_esquemas.py` 21 |
| H4.S1.M3 | 6 esquemas a mano y 9 datos sin confirmar, listados con tope que solo baja | `registrar_esquemas.py extraer --verificar` | PASS |

Contratos de grupos: 13 PASS. Unitarias de grupos: 160 PASS.

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
Sin el cambio, las pruebas nuevas dan rojo:
```text
grupos web           22 tests completed, 3 failed
grupos integración   15 tests completed, 1 failed
app                  +1 -3: Some tests failed.
esquemas             Ran 16 tests · FAILED (failures=4, errors=2)
                     descartes=2 · 8 con deriva · salida 1
```
- [`307-servidor-sin-el-cambio.txt`](evidencia/307-servidor-sin-el-cambio.txt) · [`307-servidor-en-verde.txt`](evidencia/307-servidor-en-verde.txt)
- [`307-app-sin-el-cambio.txt`](evidencia/307-app-sin-el-cambio.txt) · [`307-app-en-verde.txt`](evidencia/307-app-en-verde.txt)
- [`1147-sin-el-cambio.txt`](evidencia/1147-sin-el-cambio.txt) · [`1147-con-el-cambio.txt`](evidencia/1147-con-el-cambio.txt)
- [`307-ya-integra-sin-el-cambio.txt`](evidencia/307-ya-integra-sin-el-cambio.txt) · [`307-ya-integra-en-verde.txt`](evidencia/307-ya-integra-en-verde.txt)
- [`1147-sin-confirmar.txt`](evidencia/1147-sin-confirmar.txt): con `grupoId` como entero, el control anterior daba verde y ahora da rojo
- Artifact de capturas: ninguno publicado (no hay PR ni corrida de CI). Se regeneran con `yarn workspace @aportaya/movil test:capturas`.

## No cubierto
- El tope de punta a punta, con grupos e identidad reales a la vez: cada lado se probó por separado.
- Dispositivo real, lector de pantalla y TEST.
- Las suites completas de identidad y de los demás servicios.

## Desvíos del plan
- Las suites se corrieron por tarea y no con `build`.
- Se quitó la prueba `elTelefonoNoVaEnLaUrl` y una afirmación de `HechosCaidaTest`: probaban `usuarioDelTelefono`, que ya no existe. Grupos dejó de preguntar de quién es un teléfono.
- El control nuevo dejó a la vista seis avisos de `medida_cuenta_*` que nadie escucha. Se declararon en `eventos-sin-oyente.json`: uno informativo y cinco como huecos.
- Seis avisos vivos sin esquema lo ganaron, y seis esquemas viejos se pusieron al día.
- Pedido de la revisión: `encendidoCierraLaPuerta` pedía que la puerta cerrada no tocara nada; ahora admite una sola lectura, la de si ya integra el grupo.

## Riesgos residuales
- Al abrir su invitación, quien ya integra el grupo todavía ve la pantalla del grupo, y lee «Ya formás parte» al tocar «Unirme». Si el grupo ya inició, lee que la invitación no es válida. Cambiarlo es de la consulta del enlace y de la app; no se hizo.
- De 6 esquemas a mano y 9 datos nadie confirma que el código cumpla lo escrito. Están en `docs/auditoria-produccion/esquemas-sin-confirmar.json`.
- **CU-134:** nadie le avisa a la persona que se le propuso, decidió o levantó una medida; hoy el aviso se acredita a mano. Falta dueña.
- `cumplimiento.diligencia_elevada` y `erp.hecho_contable` tienen datos que pasan a obligatorios. Ya viajan siempre y nadie valida contra el esquema; un registro con compatibilidad hacia atrás podría rechazarlos.
- 60 tipos de aviso no tienen carga estable: los que además no tienen esquema a mano siguen sin contrato.
- `POST /usuarios/busquedas/por-telefono` de identidad quedó sin quien lo use desde grupos.

## Decisiones y ambigüedades
- A un número suprimido se le crea la invitación y AportaYa no le manda nada; el enlace lo comparte quien invita. Confirman F1 y Cumplimiento (310).
- A quien administra ya no se le dice «esa persona ya está en el grupo». Confirma F1.
- Las cinco faltas de oyente quedaron con dueña «por asignar». La asigna la orquestadora.
