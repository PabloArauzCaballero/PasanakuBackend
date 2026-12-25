> **AVANCE: 3 / 3 — 100 %.**

# Reporte — El comprobante del retiro del negocio con su fecha

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h20` (sale de `dev` 971a29d0a)
- Peldaño: `TESTED`, con el rol real del servicio. Falta verlo en la pantalla.
- No cambia importes ni asientos: corrige una lectura.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Las pruebas de socios corren con `svc_nucleo_financiero`; cayeron cuatro | `integrationTest --tests '*socios*'` | 66 pruebas, 4 fallas sin el arreglo |
| H1.S1.M2 | El pedido y su reintento traen la fecha de la orden | `*CU149RetiroDelSocio*` | PASS |
| H1.S1.M3 | Regresión de `nucleo-financiero` | cinco corredores | 0 fallas |

## Las cuatro que cayeron
| Prueba | Qué era |
|---|---|
| `CU149RetiroDelSocioTest` (reintento) | **El defecto**: la fecha venía vacía |
| `CU149ReversaDeRetiroPagadoTest` y `CU148MayorDelSocioTest` | De la prueba: reversaba con la sesión de un participante. En producción lo hace el backoffice, y con esa sesión pasa. Con la equivocada la base rechaza y no se mueve nada |
| `CU148RetencionConSocioTest` | De la prueba: leía la retención sin sesión |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
[evidencia/pruebas.txt](./evidencia/pruebas.txt). Sin capturas: no hay cambio de pantalla.

## No cubierto
- La pantalla del portal con este servidor (la reprodujo E9).
- La pantalla muestra «31 dic 1969» cuando la fecha viene vacía. Este arreglo evita el caso; que no invente una fecha es de la pantalla.

## Desvíos del plan
ninguno

## Riesgos residuales y deuda
- La lectura pasa por encima de la política de fila, acotada a la orden y a la cuenta que la autorización ya comprobó.

## Decisiones y ambigüedades
- No se amplió la política de fila de `orden_retiro`: le mostraría las órdenes del negocio a más gente de la necesaria. Ambigüedades: ninguna.
