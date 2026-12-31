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
servicio nunca lo devuelve. **DoD:** pruebas de erp y de la pantalla en verde, captura mirada. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Confirmar pide el número y lo compara | otro número = rechazo y sigue PENDIENTE | `./gradlew :servicios:erp:test` | HECHO |
| H1.S1.M2 | El motivo con el número se rechaza (con espacios, guiones, puntos) | 422 y no escribe | idem | HECHO |
| H1.S1.M3 | pago_a_proveedor guarda la cuenta usada | transferencia = vigente; efectivo y cheque = nula | idem + SQL dos veces | HECHO |
| H1.S2.M1 | La pantalla pide el número al confirmar | error junto al campo; no se envía vacío | `ng test` + captura | HECHO |

## H2 — Huella de documento
**CA:** Dado identidad y kyc con claves distintas, cuando entra un documento, entonces sale una alarma. **DoD:** pruebas de kyc
y contratos de alarmas. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | kyc cuenta huellas con otra clave y comparaciones por resultado | contadores suben | `./gradlew :servicios:kyc:test` | HECHO |
| H2.S1.M2 | Regla de alerta y procedimiento | contratos de alarmas en verde | `./gradlew :plataforma:comun-pruebas:contractTest` | HECHO |
| H2.S1.M3 | Propuesta de recálculo de huellas ya cargadas | entregada a quien coordina | mensaje enviado | HECHO |

## H3 — Reporte y salida de plata
**CA:** El reporte dice lo que pasa sin tope; el recorrido muestra cada paso de la salida de plata. **DoD:** texto y corrida.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Nota sobre la segunda aprobación en el reporte de cierre-erp | — | — | DESCARTADO: quien coordina decidió que no hace falta; se resuelve cargando el tope |
| H3.S1.M2 | Recorrido de la salida de plata en pila desechable | cada paso con su respuesta | salida pegada | HECHO · 2026-12-30: venta, cuenta verificada por otra persona, retiro pagado, freno (409 AP-CU149-06, nada se mueve), liberación por otro oficial y segundo retiro pagado, 28/28 con los asientos → `evidencia/03-salida-de-plata-en-la-pila.txt`. Dictamen sintético solo en la pila; su guardia no actúa en el perfil local |
| H3.S1.M3 | (agregada) La pantalla de Cumplimiento no arrastra la descarga de otro cargo | sale la línea de «tareas por rol» | `ng test` | HECHO |

### H3.S1.M2 · contrato simulado mientras se decide
Contrato: nucleo pregunta a publicidad si el negocio está frenado antes de cada salida de plata. Publicidad y cumplimiento son
**dobles**; corridas en `evidencia/02-salida-de-plata.txt` (24 pruebas). No reemplaza el recorrido con la pila completa.
- Aceptado: `FrenoPorHttpTest` «correcto: frenado y libre, con su version y el token de servicio».
- Límite: `FrenoPorHttpTest` «sin credencial de servicio no se pregunta y no se sabe» y `CU149NegocioFrenadoTest` «el freno y el despacho a la vez».
- Inválido: `FrenoPorHttpTest` «404, 403, 500, otro negocio, un campo que falta o una demora no son una respuesta».

## H4 — Tope de compra de Bs 10.000 (agregado: decisión del dueño)
**CA:** Dada la base recién sembrada, cuando se aprueba una compra de Bs 10.000 o más, entonces espera la segunda aprobación.
**DoD:** pruebas de `erp` y verificadores. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Tope cargado por la semilla mínima, sin pisar uno confirmado | sembrar dos veces no duplica ni pisa | `CU103TopeSembradoTest` | HECHO |
| H4.S1.M2 | El monto exacto ya exige la segunda | 9.999,99 una; 10.000,00 dos | `CU103TopeSembradoTest` | HECHO |
| H4.S1.M3 | Partir la compra también exige la segunda | dos chicas en siete días que juntas llegan | `CU103SegundaAprobacionTest` | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| erp cambia el contrato de confirmar | pantalla vieja no confirma | versión mayor; erp y backoffice juntos |
