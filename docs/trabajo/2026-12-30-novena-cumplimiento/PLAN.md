# Plan — Novena tanda, lote cumplimiento

- Fecha: 2026-12-30 · Rama: claude/f1-novena-cumplimiento-20261230
- Resultado observable: la configuración reservada del control de personas sale del repositorio; Cumplimiento (y nadie más) ve
  cuántos pedidos de autoridad vencieron; la alarma de medida sin aviso lleva a una lista.
- Kill-test: el servicio arranca con el control encendido y sin configuración; o un cargo ajeno a Cumplimiento ve el indicador.

## Alcance
- IN: `cumplimiento`, sus alarmas, su tablero y las pantallas de cumplimiento del portal. Comentarios de `DocumentoNormalizado`.
- OUT: historial de git; lógica de identidad, kyc, publicidad, núcleo, aportes, grupos, tarifas, erp.

## H3 — Configuración reservada (decisión 3)
**CA:** dado el control encendido sin configuración reservada, cuando el servicio arranca, entonces no arranca y dice qué variable falta; sin
configuración y apagado, arranca y todo cotejo falla cerrado.
**DoD:** unitarias e integración de `*cribados*` en verde; `test_generar_compose.py` y `verificar_*.py` sin fallas.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.M1 | Leer y validar la configuración del entorno | Ausente: vacía; incompleta o inválida: no arranca | `test --tests '*cribados*'` | TODO |
| H3.M2 | El cotejo usa la configuración; sin ella falla cerrado | 503 y ninguna fila | `integrationTest --tests '*cribados*'` | TODO |
| H3.M3 | La guardia la exige con el control encendido | No arranca | `test --tests '*GuardiaDelControl*'` | TODO |
| H3.M4 | La base recibe de la configuración lo que antes traía escrito | Sin dato no se reutiliza ninguna decisión | `integrationTest --tests '*DecisionAnterior*'` | TODO |
| H3.M5 | Comentarios y documentos sin el detalle | Ninguna descripción en el árbol actual | revisión con `grep` | TODO |
| H3.M6 | Compose y guía de despliegue con las variables, sin valores | Generado por el guion | `test_generar_compose.py` | TODO |

## H1 — Pedidos de autoridad vencidos en el tablero (decisión 1)
**CA:** dado un pedido vencido sin respuesta, cuando un cargo de Cumplimiento abre el tablero, ve la cantidad; otro cargo recibe 403 y no ve el indicador.
**DoD:** web e integración de `cumplimiento`; pruebas del portal.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.M1 | Cantidad en el servidor, solo cargos de Cumplimiento | 200 con la cantidad; otros 403 | `webTest` e `integrationTest` del caso | TODO |
| H1.M2 | Indicador en el portal | Sin el cargo no se pide ni se dibuja | pruebas del portal | TODO |

## H4 — Lista de medidas sin aviso (decisión 4)
**CA:** dado el enlace de la alarma, cuando Cumplimiento lo abre, ve las medidas sin aviso con cargando, datos, vacío y error.
**DoD:** pruebas del portal, typecheck y lint.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.M1 | Lista en la zona de participantes | Los cuatro estados | pruebas del portal | TODO |

## H2 — Pedido de datos en nombre de otra persona (decisión 2)
**CA:** dado un cargo que no es de Cumplimiento, cuando carga un pedido por otra persona, recibe 403.
**DoD:** prueba negativa por cargo en verde.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.M1 | Demostrar o completar la exigencia y su prueba negativa | 403 a los demás cargos | `webTest` del caso | TODO |

## Riesgos
| Riesgo | Mitigación |
|---|---|
| Al desplegar sin las variables, el cribado de contrapartes responde 503 | Queda escrito en `despliegue/TEST.md` y en el reporte |
