# Reporte — Revisión independiente R4

> **AVANCE: 7 / 8 — 87,5 %.**

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/r4-revision-20261225`
- Peldaño alcanzado: `TESTED` en lo completado, por suites locales. Nada se probó en un servidor.
- Cada visto vale solo para el commit escrito y está sujeto a su CI completa. Si el código cambia, vuelve a revisión.
- El detalle reservado no está en este archivo: lo tiene la orquestadora.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | **#1196, última unión para TEST: CONFORME en `a2145cef349939a94e8a188d1266908f55bb9e3f`**. Reemplaza a los de `a40bdfc84`, `5abea7ed5`, `16d7ae1b8` y `61372503e` | tareas `test`, `webTest`, `contractTest` e `integrationTest` | PASS, ver Evidencia |
| H1.S1.M2 | #1201 (299): conforme en `c5b65fb87e4e59d727f3d507025c0cc4ff04bded` | `despliegue/host/pruebas/probar_choque_del_esquema.sh` | `fallos: 0` |
| H1.S1.M3 y M4 | Corrida chica: conforme en `6d8dae67539` (285, 296, 262 partes 2 y 3, 299, 300 y contrato «3»). El visto de `759e7cb77` se retiró: tenía en rojo una prueba de contrato que R4 no había corrido | suites y prueba de acceso ajeno | PASS |
| H1.S1.M7 | 303: conforme en `c1d62f3a0bc1423fa966d4d26586c9e6ba5f00b1` | esquema y siembra dos veces, controles | PASS |
| H1.S1.M8 | 302: conforme en `18e035a6c809c0129ed9d56a4d7b107f71bc5d3a`. Los de `043a4db38` y `f4b6e333a` no valen | suites de los tres servicios | PASS |
| H1.S1.M5 | 116, 120, 216 y 218: la punta `61372503e` no empeora respecto de `test` (`a1cea2507`). Por lectura | `git diff origin/test 61372503e` en los archivos que deciden cada tema | Sin pérdida de controles |

### Otros vistos vigentes
| Destino | Qué | Commit |
|---|---|---|
| TEST | Contrato «3» de la app, por lectura | `6381968a3c87d0ca4a13ed090232bd9ab7bb169f` |
| TEST | #1189 | `2f73f64ad97e88223902d9c5d9450baf25d9dc31` |
| TEST | #1193 (209) | `1ce683ec43f4c1c840942ba9deafcfc726bc7dec` |
| TEST | 262, parte 1 | `a8bb4bfea78ffa824248edf785ab9cbf21fc25e1` |
| TEST | 258 | `4e693df23c65d87451e40cb7ce5119cfe7e8d2f4` |
| TEST | Cuota con segundo factor | `f4ba6eaa720bf6390f1a264380527f35c5918b46` |
| TEST | 228 con #1191 | `8c8f86192fd2ed261e4a62789f7a7fec36d60c93` |
| PRODUCCIÓN | 125 | `2db18f79d64423e7f6dd318f37e04b9b68f90e06` |
| PRODUCCIÓN | 190 y 196 | `921c58cb7dca98935dee547bcca5539e666b13be` |
| PRODUCCIÓN | 189, solo su último commit | `850a772c6c760a12fa792a7dd398eeeabcc0e863` |
| PRODUCCIÓN | 173, por lectura | `cb2906999dedb0e0cd37aa946f94943f3c532f47` |
| PRODUCCIÓN | 214 | `17fee4237cd2ba9a19f87c3d64c6ee9dd1bdb784` |
| PRODUCCIÓN | 243, por lectura | `58c2b35cc8fd50581d4e39dd81cbfe07faae7fda` |
| PRODUCCIÓN | 255 | `433d665eef4d662983a5d97a23c53f5a178a776b` |
| PRODUCCIÓN | 259 | `3351966b304f10c768aab808900dab2cf84be92c` |
| PRODUCCIÓN | #1138 | `4f47902302427079814377230082141caf5cecaf` |
| PRODUCCIÓN | #1185 | `9f37d2b44b3059fa10a2da6d7decce79dace739f` |

Quedaron sin efecto, reemplazados por los de arriba: #1023 `f02c0632d`, 258 `9c383692c`, 280 `73e5698ae`.

## A medias
ninguna

## Pendiente
| Qué | Punta | Qué falta |
|---|---|---|
| 92 · 102 | `1ace9e0ec` · `19cf8138e` | Suites |
| 247 · 248 (diseño) · 266 | `7afb5674a` (las dos primeras) · `c603a03ca` | Diferencia y suites |
| 230/240 · 236 | `e59ece0c7` · `4ab9b8286` con `17062f93b` | Diferencia y suites |
| 253 | `cb34e7f5a` | Suite de grupos |
| 191 · 282, 293 y -h24 | `268f13c7a` · `83fb8073d` | Lectura de lo nuevo y suites |
| #1154 · #1195 | `931477506` · `5cbccc645` | Corrección en curso · lectura y suites |
| #1168 | `0b4645c8c` | Terminar la lectura |
| Reclamos (184) | `967d2e099` | Corrección de E5 |

Todo lo de PRODUCCIÓN está en pausa por indicación de la orquestadora.

## Evidencia
```text
ad6d00b34  (61372503e solo suma archivos de la app y sus documentos)
  nucleo-financiero  test 289 · webTest 246 · integrationTest 1339 · contractTest 30 · 0 fallas
  transparencia      test 67  · webTest 82  · integrationTest 234  · contractTest 5  · 0 fallas
  grupos             test 158 · webTest 257 · integrationTest 482  · contractTest 11 · 0 fallas
  identidad          test 353 · 0 fallas
26e19ad9f  (mismo árbol que la unión local que se corrió; después identidad solo cambió una línea de una prueba)
  identidad          webTest 269 · integrationTest 704 · contractTest 26 · 0 fallas
759e7cb77
  conversaciones     test 29  · webTest 140 · integrationTest 209  · contractTest 1  · 0 fallas
  notificaciones     test 214 · webTest 98  · integrationTest 389  · contractTest 1  · 0 fallas
  publicidad         test 158 · webTest 212 · integrationTest 514  · contractTest 24 · 0 fallas
  comun-archivos 17 · comun-dominio 169 · 0 fallas
  adjunto de un chat: quien lo atiende lo abre; otro negocio, ventas, ex miembro y otro cliente: no encontrado
18e035a6c unido con 6d8dae675 (7db59ce4c solo suma pantallas, pruebas de navegador y documentos)
  grupos 915 · identidad 1354 · notificaciones 704 · 0 fallas
7db59ce4c
  comun-pruebas      contractTest 78 · testBarrido 11 · 0 fallas
a40bdfc84  (05:33 a 05:43 UTC)
  contractTest de todo el proyecto 261 · sagaTest 8 · garantia, integración de CU-25 115 · 0 fallas
```
- Artifact de capturas: ninguno, R4 no cambia pantallas.

## No cubierto
- La app ejecutada: en este entorno no hay Flutter.
- Las pruebas del panel de la 276, y `probar_reconstruir.sh` de la 299.
- Un servidor real, de TEST o de PRODUCCIÓN.

## Desvíos del plan
- H1.S1.M7 y M8 se sumaron durante la revisión.
- La revisión de PRODUCCIÓN se cortó por pedido de la orquestadora, para cuidar la cuenta.

## Riesgos residuales
- `test_listar_topicos.py` dio rojo una vez y verde en 11 corridas siguientes, sin cambios. Causa sin encontrar.
- Toda app instalada que diga contrato 2 va a pedir actualizar al desplegar Kong: la nueva tiene que estar publicada antes.
- Los vistos de PRODUCCIÓN son de ramas atrasadas: al unirlas hay que mirar la diferencia y repetir sus suites.

## Decisiones y ambigüedades
- Usuario: si alguien con la cuenta suspendida puede bajar su propio extracto. Hoy no puede.
- Usuario: 301, si los chats de un negocio se separan por sucursal.
