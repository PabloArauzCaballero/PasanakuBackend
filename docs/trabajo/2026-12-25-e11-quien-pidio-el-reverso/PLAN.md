# Plan — El aviso de un reverso dice quién lo pidió y quién lo autorizó

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Predecesor: condición 172 (#1159), sobre e49283b03
- Resultado observable: `aportes` recibe, junto con el aviso de un reverso, los identificadores de quien lo pidió y de
  quien lo autorizó, para dejarlos junto a lo que falta devolver (condición 201, la escribe E15).
- Kill-test: reversar una cuota y mirar el evento: si no lleva los dos identificadores, no está hecho.

## Alcance
- IN: carga de `nucleo_financiero.transaccion_reversada`, su pacto con aportes y su prueba.
- OUT: lo que hace aportes con el dato (condición 201, E15). El motivo escrito no viaja: es texto libre y puede traer
  datos de una persona; queda en la solicitud del reverso.
- Ambigüedades registradas: ninguna.

## H1 — El aviso lleva a las dos personas
**CA:** Dada una cuota pagada por la billetera, cuando dos personas la reversan, entonces el aviso lleva sus dos
identificadores, distintos, y los mismos de la solicitud.
**DoD:** pruebas de CU-14 de nucleo y del consumidor de aportes en verde.
**Estado:** HECHO

### H1.S1 — Contrato y productor
**CA:** dos campos aditivos y opcionales; un aviso viejo se sigue leyendo.
**DoD:** los de sus microtareas.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Los dos campos en la carga y en el pacto | El aviso los lleva y coinciden con la solicitud | `CU14PactoConAportesTest` → verde | HECHO |
| H1.S1.M2 | Nadie que ya leía el aviso se rompe | Aportes y garantia leen el aviso con y sin los campos | pruebas de consumo de los dos → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un aviso ya emitido no los lleva | aportes no puede exigirlos | declarados opcionales en el pacto |
