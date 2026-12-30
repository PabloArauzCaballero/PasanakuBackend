# Plan — Con un reclamo de entrega abierto, el dinero no vence solo (E11)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: PR #1004 (rescate de inversión)
- Rama: `claude/e11-libro-asientos-20261225-h3`, con PR propio a `dev`
- Resultado observable: si el negocio reclama que entregó, el saldo apartado de la compra queda quieto hasta que soporte lo paga al
  negocio o lo devuelve al cliente, una sola vez.
- Kill-test: abrir un reclamo, adelantar el reloj ocho días y correr el vencimiento: la plata no puede volver sola.

## Alcance
- IN: congelar y resolver en `nucleo-financiero`, solo para `SERVICIO_PUBLICIDAD`; que el vencimiento y la cancelación respeten el reclamo.
- OUT: quién abre el reclamo, los plazos y la pantalla de soporte (E3 y E5); cambiar `pagarAlAliado`.
- Contrato aprobado por la orquestadora, escrito por E3; E5 confirma los valores NEGOCIO y CLIENTE.
- Ambigüedad: el evento `retencion_liberada` lleva `motivo = RECLAMO_RESUELTO` en este caso, como pide el contrato. `publicidad`, el
  único consumidor, no mira ese campo: usa `referenciaTipo`.

## H1 — Congelar y resolver
**CA:** Dado un reclamo abierto, cuando pasa el plazo, entonces la retención sigue; cuando soporte decide, entonces la plata va a uno solo.
**DoD:** pruebas con el rol real, carreras y regresión. **Estado:** HECHO (2026-12-30, plata-hecha)

### H1.S1 — Datos y casos
**CA:** la base impide cerrar una retención en reclamo sin resolverlo. **DoD:** `integrationTest --tests '*Reclamo*'`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `reclamo_id` y `reclamo_resuelto_en`, regla R-BIL-40 | Cerrar sin resolver falla en la base | `*CU13Reclamo*` | HECHO |
| H1.S1.M2 | `congelarRetencionDeCompra` | Repetir da lo mismo; vencida, cerrada u otro reclamo se rechazan | ídem | HECHO |
| H1.S1.M3 | `resolverReclamoDeCompra` a favor del negocio | Mismo pago de siempre, asiento cuadrado, una vez | ídem | HECHO |
| H1.S1.M4 | `resolverReclamoDeCompra` a favor del cliente | Vuelve a su disponible, el mayor no cambia, una vez | ídem | HECHO |
| H1.S1.M5 | Vencimiento y cancelación respetan el reclamo; la entrega con código lo cierra | Tres casos | ídem | HECHO |
| H1.S1.M6 | Carreras: congelar y vencer; código y cliente; dos decisiones contrarias | Gana una sola en cada ronda | ídem | HECHO |

### H1.S2 — Entrega
**CA:** nada se rompe. **DoD:** regresión y PR. **Estado:** HECHO (2026-12-30, plata-hecha)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Generados, controles y regresión | 0 fallos | suites y scripts | HECHO |
| H1.S2.M2 | REPORTE, PR y aviso a E3, E5, R1 | PR abierto | URL | HECHO (2026-12-30, plata-hecha): PR #1213 fusionado, `cbc1d724d4` en `dev` (ancestro de `origin/dev`, comprobado con git).  |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un `nucleo-financiero` viejo corre el vencimiento con la regla nueva | La base rechaza y ese barrido falla entero | Falla cerrado; se despliega antes de que `publicidad` congele |

## Cierre 2026-12-27 (rama `claude/f1-cierre-ramas-20261227`)
El código de este plan entró a la rama del cierre, adaptado al vencimiento de retenciones de dev, con nucleo-financiero sin fallas (2092). H1.S2.M2 sigue A MEDIAS: por instrucción de este cierre no se abre PR.
