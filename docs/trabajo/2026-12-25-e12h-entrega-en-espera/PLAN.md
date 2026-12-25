# Plan — Quien espera su entrega sabe por qué no le llega

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Rama: `claude/e12-autenticador-20261225-h8` · Predecesor: `-h6` (avisos de dinero)
- Resultado observable: si vence la cuota y el grupo no terminó de aportar, a quien le toca cobrar le llega un aviso; cuando se
  completa y se pide el pago, le llega otro.
- Kill-test: dejar una cuota vencida sin pagar y que la beneficiaria no tenga ningún aviso.

## Alcance
- IN: evento nuevo de `aportes`, resolución del titular en `entregas`, dos avisos en `notificaciones`; `ALTA_CON_TUS_DATOS_INTENTADA` también en la app.
- OUT: la pantalla de la app (E2), la cobertura con el fondo de garantía, encender la entrega automática en producción.
- Ambigüedades registradas: «al vencer la cuota» se toma como el día siguiente al vencimiento, sin esperar la gracia (condición 62, orquestadora).

## Hallazgos
- `aportes.cuota_en_mora` sale recién al terminar la gracia y una vez por cuota: llega tarde y repetido para esto.
- `entregas.turno_del_grupo` ya guarda a quién le toca cada período, con su usuario.
- `entregas.desembolso_ordenado` se publica al pedir el pago y no dice de quién es ni de qué período.
- `entregas` solo recibe los turnos con la entrega automática encendida. En producción está apagada.

## Decisiones
- Tres pasos: `aportes` (dueño del recaudo) → `entregas` (dueño de a quién le toca) → `notificaciones`. Ninguno consulta a otro.
- El segundo aviso sale solo si antes salió el primero: a quien nunca esperó no se le dice que dejó de esperar.
- Los textos no dicen quién debe, cuánto falta, cuándo llega ni que alguien lo cubre.

## H1 — La beneficiaria se entera
**CA:** Dado un período vencido sin completar, cuando pasa el día del vencimiento, entonces la beneficiaria tiene un aviso, uno solo; y otro cuando se pide su pago.
**DoD:** pruebas con base real y roles `svc_*`; regresión de los cuatro servicios. **Estado:** HECHO
### H1.S1 — Eventos
**CA:** cada servicio publica lo que le toca. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `aportes.periodo_sin_completar`, una vez por período | dos corridas, un evento; completo, ninguno | `aportes:integrationTest --tests *PeriodoSinCompletar*` → verde | HECHO |
| H1.S1.M2 | `entregas.entrega_en_espera` con el titular | un evento por período; ya pedido, ninguno | `entregas:integrationTest --tests *EntregaEnEspera*` → verde | HECHO |
| H1.S1.M3 | `entregas.desembolso_ordenado` dice período y persona | campos nuevos en la carga | `CU133DesembolsoAutomaticoTest` → verde | HECHO |
### H1.S2 — Avisos
**CA:** dos avisos, en orden. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | «Tu entrega está en espera» | un aviso en la app y al teléfono, sin nombres ni fechas | `AvisosDeEntregaRepositorioTest` → verde | HECHO |
| H1.S2.M2 | «Pedimos el envío de tu entrega» | solo si antes esperó | el mismo → verde | HECHO |

## H2 — Todo aviso de seguridad queda en la app
**CA:** quien recibe «alguien intentó abrir una cuenta con tus datos» lo tiene también en la app. **DoD:** pruebas de `identidad` y `notificaciones`. **Estado:** DESCARTADO (E17)
### H2.S1 — Alta con tus datos
**CA:** correo y app. **DoD:** la tabla. **Estado:** DESCARTADO (E17)
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | El aviso queda en la app además del correo | un aviso en cada canal | prueba con base real → verde | DESCARTADO: lo hace E17 en su rama, que ya toca esa clase |

## H3 — Cierre
**CA:** revisable por R3. **DoD:** regresión, controles y reporte. **Estado:** HECHO
### H3.S1 — Gates
**CA:** todo en verde. **DoD:** salidas pegadas. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Regresión de `aportes`, `entregas` y `notificaciones` | 0 fallos | suites completas | HECHO |
| H3.S1.M2 | Reporte y pactos | escritos | `verificar_boveda.py` → OK | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Períodos viejos sin completar al desplegar | muchos avisos juntos | tanda diaria configurable; no sale si el pago ya se pidió |
| El turno no llegó a `entregas` | no se sabe a quién avisar | falla y reintenta; termina en la cola de fallos, visible |
