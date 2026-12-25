# Plan — La persona se entera de lo que se resolvió sobre ella (condición 75)

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Predecesor: `2026-12-25-e12n-avisos-apagados` (#1114)
- Resultado observable: quien reclama, quien recibe una sanción y quien tiene un expediente sobre su cuenta recibe un aviso con lo que se decidió y cómo seguir
- Kill-test: se responde un reclamo y a la persona no le llega nada

## Alcance
- IN: los eventos ya publicados que hoy nadie avisa; campos aditivos en el productor para saber de quién son
- OUT: pantallas nuevas en la app; hechos de la UIF, casos y alertas de cumplimiento (**nunca** se avisan) y saldo bloqueado por autoridad
- **Va después de TEST y sin PR hasta entonces** (orquestadora, 2026-12-25)
- Ambigüedades registradas: H3

## Hallazgos
- Solo `identidad.medida_cuenta_*`, `garantia.usuario_restringido` y `cumplimiento.diligencia_observada` dicen de quién son. Los demás traen un identificador que `notificaciones` no puede resolver.
- Las causales de una medida de cuenta excluyen lavado, mora y orden de autoridad (`CausalDeMedida`): avisar no alerta a nadie investigado.
- La app no tiene pantalla para una sanción de organizador ni para una medida de cuenta: el aviso lleva a Ayuda.

## H1 — Reclamos, sanciones y expedientes de cuenta
**CA:** cada resolución avisa una vez a su persona. **DoD:** la tabla. **Estado:** TODO
### H1.S1 — Productores (aditivo)
**CA:** el evento dice de quién es. **DoD:** la tabla. **Estado:** TODO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `cumplimiento`: `usuarioId` y `codigo` en respondido, prorrogado e instancia resuelta | están en el evento | pruebas de CU-52 y CU-53 → verde | TODO |
| H1.S1.M2 | `organizador`: `usuarioId` en sanción y apelación resuelta | están en el evento | `CU93Test` → verde | TODO |
| H1.S1.M3 | `identidad`: `resultado` en la decisión de la medida | está en el evento | pruebas de CU-134 → verde | TODO |
### H1.S2 — Avisos
**CA:** el texto dice qué pasó y cómo seguir, sin motivo libre ni datos de otros. **DoD:** la tabla. **Estado:** TODO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Lectura, textos y pantalla bloqueada | cada pacto avisa a su persona; un evento viejo, a nadie | `LecturaDeResolucionesTest` → verde | TODO |
| H1.S2.M2 | Regresión de los cuatro servicios | 0 fallos | suites completas | TODO |

## H2 — Restricción por deuda y recargo
**CA:** la persona sabe que quedó restringida, que puede pagar igual, y cuándo se le levantó. **DoD:** la tabla. **Estado:** TODO
### H2.S1 — Garantía y aportes
**CA:** un aviso por hecho. **DoD:** la tabla. **Estado:** TODO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | `garantia.usuario_restringido` y `restriccion_levantada`, cuando entre #1065 (E4 está cambiando ese código) | un aviso por restricción | prueba con el pacto → verde | TODO |
| H2.S1.M2 | `aportes.recargo_generado` | un aviso por recargo, con su importe solo en la app y el correo | prueba con el pacto → verde | TODO |

## H3 — A mucha gente a la vez
**CA:** está decidido a quién y por dónde. **DoD:** la decisión escrita. **Estado:** BLOQUEADO (DECISION_REQUIRED)
### H3.S1 — Decisiones
**CA:** respuesta registrada. **DoD:** la tabla. **Estado:** BLOQUEADO (DECISION_REQUIRED)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Incidente con datos personales: el sistema guarda cuántos afectados hay, no quiénes | se sabe a quién avisar | DECISION_REQUIRED: quién arma la lista y cómo se carga | BLOQUEADO |
| H3.S1.M2 | Cambio de tarifas a todos | se sabe por qué canal | DECISION_REQUIRED: el correo no alcanza (tope de 500 por día) | BLOQUEADO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El texto libre de un analista llega a la persona | datos de terceros | el aviso nunca lo incluye |
