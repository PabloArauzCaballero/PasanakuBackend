# Plan — A quien le aceptan el descargo no se le cobra el recargo (condición 261)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: condición 203 (#1186)
- Resultado observable: a quien le aceptan el descargo o la apelación por un atraso, el recargo impago deja de figurar en lo que debe; si ya lo pagó, Tesorería lo ve en una lista y se lo devuelven entre dos personas.
- Kill-test: `evidencia/recorrido-antes.txt`, el mismo recorrido con los servicios reales: hoy el recargo sigue pendiente y se puede pagar.

## Alcance
- IN: aviso de `garantia` a `aportes`, anulación del recargo impago, lista y pedido de devolución, aviso a la persona, descargos ya aceptados.
- OUT: devolución automática y expediente anulado por error nuestro (condición 263, PRODUCCIÓN); el recargo dormido de `garantia` (modelo A).
- Ambigüedades registradas: el recargo ya pagado no se devuelve solo (decisión de la orquestadora, a confirmar con Pablo).

## H1 — Sin recargo cuando le dan la razón
**CA:** Dado un recargo por mora, cuando se acepta el descargo o la apelación de ese atraso, entonces no se le cobra: impago se anula, pagado se devuelve.
**DoD:** suites de `garantia`, `aportes`, `notificaciones` y backoffice en verde; recorrido real; controles del CI.
**Estado:** HECHO

### H1.S1 — garantia avisa
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Publicar `garantia.atraso_desestimado` al aceptar descargo o apelación | Uno por expediente; el rechazo no publica | `:servicios:garantia:integrationTest --tests '*CU25AtrasoDesestimado*'` → verde | HECHO |
| H1.S1.M2 | Publicar los ya aceptados | Una vuelta los publica; la segunda, ninguno | ídem | HECHO |

### H1.S2 — aportes lo aplica
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Anular el recargo impago, una vez | `ANULADO`, no figura en lo que debe, puede salir del grupo | `:servicios:aportes:integrationTest --tests '*CU21RecargoPorDescargo*'` → verde | HECHO |
| H1.S2.M2 | No volver a crearlo, ni si el aviso llega antes | El trabajo diario no crea ninguno | ídem | HECHO |
| H1.S2.M3 | Pago en el medio, a la vez o parcial | Gana uno solo; lo pagado queda por devolver | ídem | HECHO |
| H1.S2.M4 | Lista y pedido de devolución entre dos personas | Quien pide no aprueba; devuelto, el recargo queda anulado | ídem + `webTest` | HECHO |

### H1.S3 — Que se vea
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Aviso a la persona | Un aviso por recargo, con el importe | `:servicios:notificaciones:integrationTest` → verde | HECHO |
| H1.S3.M2 | Pantalla de Tesorería | Cargando, vacía, error y con datos | `yarn test` del backoffice → verde | HECHO |
| H1.S3.M3 | Recorrido con servicios reales y consulta para D1 | Descargo aceptado: billetera en Bs 1.000, y devolución entre dos | `evidencia/recorrido-despues.txt` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Pagar y anular a la vez | Plata cobrada sin cuota | Los dos toman el candado de la cuota |
| `garantia` y `aportes` se actualizan en distinto orden | Evento perdido | Grupo nuevo que lee desde el principio |
