# Plan — Pedir y atender los derechos sobre datos personales (CU-07, E18)

- Fecha: 2026-12-25 · Repos afectados: este · Predecesor: CU-07 en `servicios/auditoria` (sin pantalla)
- Rama: `claude/e18-derechos-de-datos-20261225`, sobre `dev` · Sin PR hasta que salga TEST
- Resultado observable: una persona pide desde la app ver, corregir, llevarse, oponerse o borrar sus datos, y ahí mismo ve el plazo y la
  respuesta. Quien atiende trabaja una cola en el backoffice y ve solo lo necesario.
- Kill-test: entrar a la app como participante y buscar dónde pedir los datos propios: hoy no existe.

## Hechos
- `POST /auditoria/derechos` es la única operación. La usa el personal, con `DATOS_SENSIBLES_LEER`; no hay lista, ni respuesta, ni pantalla.
- `solicitud_datos_personales` ya tiene tipo, estado, plazo guardado, respuesta, quién atendió y cuándo. La persona puede leer su propia fila.
- El plazo es configurable (`auditoria.derechos.dias-habiles-de-respuesta`, 15 días hábiles). La configuración no cita ninguna norma.
- `politica_retencion` dice qué se conserva, cuántos meses y con qué base legal. La base rechaza borrar lo que sigue bajo retención (R-SEG-06).
- La baja de la cuenta es otro trámite (CU-09) y ya tiene pantalla en la app.

## Alcance
- IN: pedir y seguir desde la app; cola y respuesta en el backoffice; rastro de cada lectura; plazo con su fuente a la vista.
- OUT: ejecutar el borrado en cada servicio, armar el paquete de datos automáticamente, cambiar la baja de la cuenta.
- Ambigüedades:
  - El plazo de 15 días hábiles no tiene norma citada. Supuesto: se muestra como «plazo de AportaYa, sin norma citada» del lado interno, y como compromiso del lado de la persona. A confirmar: Legal.
  - Quién atiende. Supuesto: quienes ya tienen `DATOS_SENSIBLES_LEER`. A confirmar: orquestadora y E13.
  - Qué se le contesta a quien pide borrar mientras el borrado no se ejecutó. Supuesto: la solicitud sigue en proceso. A confirmar: orquestadora.

## H1 — La persona pide y sigue su pedido
**CA:** Dado un participante con sesión, cuando pide un derecho desde la app, entonces ve su pedido con el plazo y, al resolverse, la respuesta.
**DoD:** suites de `auditoria` y de la app en verde; capturas miradas.
**Estado:** TODO

### H1.S1 — Servicio
**CA:** Cada uno ve y pide solo lo suyo. **DoD:** pruebas dirigidas con el rol del servicio. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Pedir lo propio | El titular sale del token; repetir la clave devuelve el mismo pedido | `:servicios:auditoria:integrationTest --tests '*CU07*'` → verde | TODO |
| H1.S1.M2 | Ver lo propio | Lista con estado, plazo y respuesta; nunca la de otra persona | el mismo → verde | TODO |
| H1.S1.M3 | Autorización negativa | Sin token 401; pedido ajeno no se distingue de uno inexistente | `:servicios:auditoria:webTest --tests '*Derechos*'` → verde | TODO |

### H1.S2 — App
**CA:** Cuatro estados resueltos y texto que se entiende. **DoD:** pruebas y capturas. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | «Mis datos» en el perfil | Se llega desde el perfil y se ven los pedidos | `bash apps/movil/scripts/test_front.sh` → verde | TODO |
| H1.S2.M2 | Formulario del pedido | Error en su campo, sin doble envío, lo escrito no se pierde | el mismo → verde | TODO |
| H1.S2.M3 | Pedir borrar dice qué se conserva | Antes de enviar se explica qué obliga la ley a guardar, con su base | el mismo → verde | TODO |

## H2 — Quien atiende resuelve
**CA:** Dada una solicitud abierta, cuando alguien habilitado la responde, entonces se cierra con esa respuesta y la persona la ve.
**DoD:** suites de `auditoria` y backoffice en verde; capturas miradas.
**Estado:** TODO

### H2.S1 — Cola y respuesta
**CA:** Cada lectura deja rastro. **DoD:** pruebas dirigidas. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Cola por vencimiento | Paginada, titular enmascarado, vencidas primero | `:servicios:auditoria:integrationTest --tests '*CU07*'` → verde | TODO |
| H2.S1.M2 | Abrir una solicitud | Muestra lo necesario para responder y deja rastro de quién la abrió | el mismo → verde | TODO |
| H2.S1.M3 | Responder | Respuesta obligatoria; dos a la vez resuelven una vez; nadie atiende la propia | el mismo → verde | TODO |
| H2.S1.M4 | Pantalla | Cola, detalle y respuesta en tres anchos y dos temas, con el plazo y su fuente | pruebas del backoffice y capturas miradas | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Prometer un borrado que no ocurrió | La persona recibe un dato falso | Una solicitud de borrado no se cierra como atendida sin constancia |
| La cola expone datos de más | Lectura innecesaria | Titular enmascarado en la lista; el detalle, con rastro |
| Faltan números de error y de regla | No se puede cerrar el contrato | Pedidos a F1 antes de usarlos |
