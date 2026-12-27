# Plan — avisos de ERP, huella de documento y salida de plata

- Fecha: 2026-12-27 · Repo: PasanakuBackend · Predecesor: 2026-12-27-freno-de-un-negocio y 2026-12-27-cierre-erp
- Resultado observable: quien confirma la cuenta de un proveedor la reescribe entera; el pago dice con qué cuenta salió; el
  motivo no filtra el número; una clave de huellas distinta entre identidad y kyc avisa.
- Kill-test: confirmar la cuenta con un número que no es y ver que quede PENDIENTE.

## Alcance
- IN: erp (cuentas y pagos a proveedor), su pantalla, kyc (huella), reglas de alerta, reporte de cierre-erp, recorrido de la
  salida de plata.
- OUT: nivel de KYC exigido al representante (decide Cumplimiento), monto del tope (decide el dueño), encender retiros o banco.
- Supuesto: «cuenta usada» de un pago que vuelve a cargar otro (R-CTB-57) es la del pago reemplazado.

## H1 — Cuenta de proveedor
**CA:** Dada una cuenta propuesta, cuando otra persona la confirma, entonces debe escribir el número completo y coincidir; el
servicio nunca lo devuelve. **DoD:** pruebas de erp y de la pantalla en verde, captura mirada. **Estado:** EN CURSO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Confirmar pide el número y lo compara | otro número = rechazo y sigue PENDIENTE | `./gradlew :servicios:erp:test` | TODO |
| H1.S1.M2 | El motivo con el número se rechaza (con espacios, guiones, puntos) | 422 y no escribe | idem | TODO |
| H1.S1.M3 | pago_a_proveedor guarda la cuenta usada | transferencia = vigente; efectivo y cheque = nula | idem + SQL dos veces | TODO |
| H1.S2.M1 | La pantalla pide el número al confirmar | error junto al campo; no se envía vacío | `ng test` + captura | TODO |

## H2 — Huella de documento
**CA:** Dado identidad y kyc con claves distintas, cuando entra un documento, entonces sale una alarma. **DoD:** pruebas de kyc
y contratos de alarmas. **Estado:** TODO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | kyc cuenta huellas con otra clave y comparaciones por resultado | contadores suben | `./gradlew :servicios:kyc:test` | TODO |
| H2.S1.M2 | Regla de alerta y procedimiento | contratos de alarmas en verde | `./gradlew :plataforma:comun-pruebas:contractTest` | TODO |
| H2.S1.M3 | Propuesta de recálculo de huellas ya cargadas | escrita en el reporte | lectura | TODO |

## H3 — Reporte y salida de plata
**CA:** El reporte dice lo que pasa sin tope; el recorrido muestra cada paso de la salida de plata. **DoD:** texto y corrida.
**Estado:** TODO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Reporte de cierre-erp: sin tope no hay segunda aprobación | dicho | `grep` | TODO |
| H3.S1.M2 | Recorrido de la salida de plata en pila desechable | cada paso con su respuesta; retiros apagados en el repo | salida pegada | TODO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| erp cambia el contrato de confirmar | pantalla vieja no confirma | versión mayor; erp y backoffice juntos |
