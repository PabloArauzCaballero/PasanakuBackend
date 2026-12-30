# Plan — Al terminar el grupo, cada uno recibe lo que le falta (E11)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesores: #1007, #1048 y el PR de cuotas de quien se retira
- Rama: `claude/e11-libro-asientos-20261225-h12`. Tercero de tres PR.
- Resultado observable: el grupo termina; quien cobró una bolsa corta recibe la diferencia y quien se retiró recibe lo que aportó, en su
  billetera, cada cosa con su línea y su asiento. Si no alcanza la plata, queda pendiente y a la vista de Tesorería.
- Kill-test: en `dev`, `grupos.retiro_liquidado` no lo escucha nadie: la solicitud queda «aprobada» y la plata no sale.

## La cuenta, con tres personas y cuotas de Bs 100
Entra 300 + 200 + 200 = 700. Sale 300 + 200 = 500. Quedan 200: 100 completan la bolsa del turno 2 y 100 vuelven a quien aportó una cuota
y se fue. Nadie gana ni pierde.

## Decisiones ya tomadas (orquestadora)
1. Primero se completan las bolsas cortas; después se devuelve a quien se fue. Al cierre del ciclo, no antes.
2. Cada pago con su asiento y su línea visible. Los centavos se asignan, no se pierden.
3. Si no alcanza, queda pendiente y visible; nunca figura pagado.

## Diseño
- `grupos` avisa el reparto (`grupos.reparto_del_cierre`) cuando el grupo termina: cuánto era la bolsa, de qué entrega fue cada turno y quién
  se retiró. No manda cuánto se entregó ni cuánto aportó cada uno: eso lo lee `nucleo-financiero` de su propio libro (regla 91.1.5).
- `nucleo-financiero` guarda una fila por pago (`reparto_del_cierre`), los paga en orden mientras alcance la billetera del grupo y reintenta
  los pendientes. Todo o nada por fila; no hay pagos parciales, así que no hay centavos que repartir.
- Si todavía no llegó el asiento de una entrega, no se calcula nada: contarla como «cero entregado» pagaría la bolsa dos veces.
- Los recargos por mora de «quien esperó» están en la billetera del grupo y no son de este reparto: se apartan.

## Alcance
- IN: evento, pacto, tabla, pago, reintento, consulta propia y consulta de Tesorería (servidor).
- OUT: la pantalla del backoffice y la de la app (van en un PR aparte); disolución (64-B, E7); recargos de quien esperó (E6).

## Ambigüedades
| Tema | Supuesto | Quién confirma |
|---|---|---|
| Quien se retira con una cuota VENCIDA | Decidido por la orquestadora el 2026-12-25 (provisorio): se anula si nadie la cubrió; si la cubrió el fondo, se descuenta. Va en un trabajo aparte | El usuario |
| A dónde va el pago | A la billetera de la persona, no al banco | La orquestadora |

## H1 — El reparto se paga
**CA:** Dado un grupo que terminó con una bolsa corta y una persona retirada, cuando corre el reparto, entonces cada uno recibe lo suyo una
sola vez y la billetera del grupo queda en cero.
**DoD:** pruebas con PostgreSQL y rol real, y el recorrido con servicios reales. **Estado:** HECHO (2026-12-30, plata-hecha)

### H1.S1 — Esquema y aviso
**CA:** el aviso sale una vez por grupo y no lleva importes calculados por otros. **DoD:** pruebas de `grupos` y pacto. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Tabla `reparto_del_cierre` y columna `turno.entrega_id` | Base nueva y base de dev iguales, aplicando dos veces | comparación de las tres bases → 0 diferencias | HECHO |
| H1.S1.M2 | `grupos` guarda de qué entrega fue cada turno | Queda al marcarlo cobrado | `*CU65CicloCompleto*` | HECHO |
| H1.S1.M3 | `grupos.reparto_del_cierre`, una vez por grupo terminado, también los que ya habían terminado | Un aviso por grupo | `*CU65Reparto*` | HECHO |

### H1.S2 — El pago
**CA:** repetido, desordenado, sin plata o sin billetera, nadie cobra dos veces ni figura pagado sin estarlo. **DoD:** pruebas de `nucleo-financiero`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Calcular la bolsa corta y lo aportado desde el libro | 100 y 100 en el ejemplo; sin el asiento de la entrega, se rechaza sin marcar | `*Reparto*` | HECHO |
| H1.S2.M2 | Pagar en orden, con asiento y línea | Debe = haber; billetera del grupo en 0 | ídem | HECHO |
| H1.S2.M3 | Sin plata o sin billetera queda PENDIENTE y se reintenta | Paga cuando llega la plata, una vez | ídem | HECHO |
| H1.S2.M4 | Aviso repetido y dos vueltas a la vez | Un solo pago | ídem | HECHO |

### H1.S3 — Quién lo ve
**CA:** la persona ve lo suyo y nadie más; Tesorería ve lo pendiente. **DoD:** pruebas web con roles y prueba negativa. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Consulta propia | Ajeno: no aparece | `*Reparto*WebTest*` | HECHO |
| H1.S3.M2 | Consulta de Tesorería, con bitácora | Sin permiso: 403 | ídem | HECHO |
| H1.S3.M3 | (agregada) Qué ve quien se fue mientras espera: estado, cuánto y desde cuándo | Ajeno: no aparece | `*CU65Reparto*`, `*GruposRetiroWebTest*` | HECHO |

### H1.S4 — Entrega
**CA:** la cadena entera cierra en cero. **DoD:** recorrido, regresión y PR. **Estado:** HECHO (2026-12-30, plata-hecha)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S4.M1 | Recorrido real con alguien que se va | B recibe 100, C recibe 100, grupo en 0, mayor cuadrado | `ciclo_central_recorrido.py --con-retiro` | HECHO |
| H1.S4.M2 | Regresión y controles | 0 fallos | suites | HECHO |
| H1.S4.M3 | (agregada, revisión de R1 en #1048) Varios pedidos de retiro a la vez | Uno creado; los demás, AP-CU65-01 | `*CU65RetiroContraElCiclo*` | HECHO |
| H1.S4.M4 | PR | Abierto | URL | HECHO (2026-12-30, plata-hecha): PR #1162 fusionado, `9ab76f4d8c` en `dev` (ancestro de `origin/dev`, comprobado con git).  |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Alguien se retira con una cuota vencida | Ese período no se completa y el grupo no termina nunca | Trabajo aparte: la cuota se anula y el período se completa |
| La persona cierra su billetera mientras espera | No hay a dónde pagarle | Queda PENDIENTE con su motivo, a la vista |
