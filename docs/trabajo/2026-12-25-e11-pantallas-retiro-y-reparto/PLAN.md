# Plan — Pantallas: por qué no puedo salir del grupo y qué me corresponde al terminar (E11)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: -h14 (el servidor exige la cuota vencida) y -h12 (el reparto)
- Rama: `claude/e11-libro-asientos-20261225-h15`, con #983 (soporte) unida: el botón de soporte abre su pantalla de tickets.
- Resultado observable: en la app, quien no puede salir ve cuánto debe, la paga o habla con soporte; quien estuvo en un grupo que terminó
  ve qué recibe, por qué y desde cuándo. En el backoffice, Tesorería ve lo que espera y el motivo.
- Kill-test: hoy la app muestra «esta operación ya se hizo o cambió» ante cualquier rechazo del retiro, y el reparto no tiene pantalla.

## Hallazgos
- `solicitarRetiroProvider` vive toda la sesión: el rechazo o el resultado de un grupo se ve al abrir el retiro de otro.
- `GET /billetera/repartos` no trae el nombre del grupo. La app ya lo tiene: `mis-retiros` y `participaciones` (que incluye los terminados).

## Alcance
- IN: app (retiro, «Lo que te toca», acceso desde Grupos) y backoffice (repartos por revisar, solo lectura).
- OUT: avisos (E12), descuento de la cuota (producción), cualquier acción de Tesorería sobre un reparto: se pagan solos.

## H1 — Quien no puede salir sabe por qué y qué hacer
**CA:** Dada una persona con una cuota vencida, cuando pide salir, entonces ve el importe, el botón para pagarla y el de soporte.
**DoD:** pruebas de pantalla, capturas miradas. **Estado:** HECHO
### H1.S1 — App
**CA:** el del hito. **DoD:** las filas. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El rechazo trae el importe del servidor y un texto propio por código | Siete códigos con texto; importe mal formado, sin importe | `test/unidad/errores_del_retiro_test.dart` | HECHO |
| H1.S1.M2 | La pantalla muestra el aviso, pagar y soporte | Los dos botones abren su ruta | `test/pasanaku/retiro_con_cuota_vencida_test.dart` | HECHO |
| H1.S1.M3 | El resultado de un grupo no aparece en otro | Al volver a abrir, está limpia | la misma | HECHO |
| H1.S1.M5 | Se confirma la cuenta que se vio; si cambió, se muestra de nuevo | AP-CU65-08 trae la cuenta nueva y no retira | la misma | HECHO |
| H1.S1.M4 | Antes de confirmar ve cuánto se le devolvería, por qué concepto y desde cuándo, sin prometer un día | Sin esa cuenta no se puede pedir | `test/pasanaku/retiro_con_cuota_vencida_test.dart` | HECHO |

## H2 — Cada uno ve lo que le corresponde al terminar el grupo
**CA:** Dado un grupo que terminó, cuando la persona abre la pantalla, entonces ve importe, motivo y estado de cada cosa, solo suya.
**DoD:** pruebas de pantalla, capturas miradas. **Estado:** HECHO
### H2.S1 — App
**CA:** el del hito. **DoD:** las filas. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Se arma la lista desde los dos servicios, sin repetir | Un retiro ya en reparto sale una vez | `test/unidad/lo_que_me_corresponde_test.dart` | HECHO |
| H2.S1.M2 | La pantalla con sus cuatro estados | Cargando, vacío, error y con datos | `test/pasanaku/lo_que_me_corresponde_test.dart` | HECHO |
| H2.S1.M3 | Se llega desde Grupos, también sin grupos vigentes | El acceso aparece si hay algo o si no se pudo leer | la misma | HECHO |
| H2.S1.M4 | Capturas en tres anchos y dos temas, y accesibilidad | Miradas, sin desbordes ni al 200 % | `test/goldens` y a11y | HECHO |

## H3 — Tesorería ve lo que espera
**CA:** Dado un pago que espera, cuando Tesorería abre la lista, entonces ve importe, motivo y desde cuándo, y no hay ningún botón que
mueva plata.
**DoD:** pruebas del backoffice, negativa por permiso, capturas miradas. **Estado:** HECHO
### H3.S1 — Backoffice
**CA:** el del hito. **DoD:** las filas. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Lista con cuatro estados y «ver más» | Los cuatro, con prueba | `yarn workspace @aportaya/backoffice test` | HECHO |
| H3.S1.M2 | Solo entra quien tiene `TESORERIA_OPERAR` | Sin permiso no está ni en el menú ni en la ruta | la misma | HECHO |
| H3.S1.M3 | Capturas y accesibilidad | Miradas | e2e visual | HECHO |
| H3.S1.M4 | Los grupos que no cerraron en cero o esperan un asiento, con motivo e importe | Donde no se sabe cuánto queda, no figura un cero | `cierres-por-revisar.spec.ts` | HECHO |

## H4 — Cierre
**CA:** todo en verde y reportado. **DoD:** REPORTE.md. **Estado:** A MEDIAS (falta el PR)
### H4.S1 — Regresión
**CA:** 0 fallos. **DoD:** suites. **Estado:** A MEDIAS (falta el PR)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Regresión de la app y del backoffice | 0 fallos | suites completas | HECHO |
| H4.S1.M2 | PR | URL | cuando F1 dé el turno | BLOQUEADO: espera a -h14 y a #983. DECISION_REQUIRED: el turno lo da F1 |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| #983 no entra antes | El botón de soporte no tendría pantalla | El turno de esta rama va detrás de #983 |
