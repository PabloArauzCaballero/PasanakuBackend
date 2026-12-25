# Plan — Simulador de pagos en el menú del backoffice, y clientes siempre regenerados en TestFlight

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Rama: `claude/e5-soporte-20261225-h5` · Predecesor: `2026-12-25-fechas-en-la-consulta`
- Resultado observable: en un ambiente de prueba, un operador con permiso encuentra «Pagos simulados» en el menú de Operación y desde ahí acredita una recarga o da por pagado o rechazado un retiro; en producción no ve la entrada ni la pantalla.
- Kill-test: con el servidor respondiendo 404 a las listas de prueba, si el menú muestra «Pagos simulados» o la ruta directa abre la pantalla, esto NO está hecho.

## Alcance
- IN: `apps/backoffice/src/app/{nucleo,layout,rutas/operacion}` (menú, sonda, pantalla del simulador), `scripts/testflight_ios.sh`.
- IN (agregado tras el CI): `verSimuladorDePagos` en `aportes`, para que el menú no averigüe con un 404.
- IN (agregado 2026-12-25): las cuatro operaciones de `nucleo-financiero` 3.40.0; E1 no las tenía escritas y se acordó hacerlas acá.
- OUT: la siembra de `RECARGA_ACREDITAR` (E13), «Sistemas › Errores» (entra al menú cuando #995 esté en `dev`).
- Ambigüedades registradas: con qué permiso simula el operador. Supuesto: `RECARGA_ACREDITAR` y `ENTREGA_EJECUTAR`, según lo indicado por la orquestadora. E13 y E1 lo confirmaron el 2026-12-25; `RECARGA_ACREDITAR` está en la rama `-h4` de E13, todavía fuera de `dev`.

## Hechos
| Hecho | Dónde |
|---|---|
| Las operaciones de prueba de dinero exigen `BILLETERA_OPERAR` y ser el titular: un operador no puede usarlas | rama de E1, `PagosDePruebaController.java` |
| La pantalla solo simula cuotas y ya pregunta al servidor si el simulador existe | `operacion.routes.ts`, `pagos-simulados.ts` |
| Operación ya tiene ocho pestañas, el tope que afirma `menu.spec.ts` | `nucleo/menu.ts` |
| El guion de TestFlight no regenera los clientes Dart si ya existen, y no se versionan | `scripts/testflight_ios.sh:57` |

## Contrato simulado (regla 65)
Pedido a E1 el 2026-12-25: `GET /pagos-de-prueba/operacion/{recargas|retiros}` y `POST …/recargas/{id}/pago`, `POST …/retiros/{id}/desembolso`.
- Correcto: 200 con órdenes; la acción devuelve el estado final.
- Límite: 200 sin órdenes; doble pulsación mientras viaja.
- Inválido: 404 (no hay simulador, o la orden no existe: sin código), 422 (orden ya terminada), 403, 500.

E1 aceptó rutas, permisos y respuestas el 2026-12-25.

## H1 — El operador simula desde el menú
**CA:** Dado un ambiente de prueba, cuando el operador abre «Pagos simulados», entonces ve solo lo que su permiso y el servidor habilitan y puede terminar una recarga o un retiro.
**DoD:** `ng test`, Playwright del simulador en tres anchos y dos temas con capturas miradas, gates del repo. **Estado:** HECHO
### H1.S1 — Menú y pantalla
**CA:** el menú y la ruta dependen del servidor. **DoD:** `ng test`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Sonda única por parte (cuotas, recargas, retiros) según el permiso | 404 en todas ⇒ no existe; sin permiso no se pregunta | `ng test` simulador | HECHO |
| H1.S1.M2 | Entrada en el menú, que solo se dibuja si el servidor lo tiene | con 404 el menú queda igual que hoy | `ng test` menú y guardias | HECHO |
| H1.S1.M3 | Recargas y retiros por simular, con sus acciones | correcto, límite e inválido | `ng test` simulador | HECHO |
| H1.S1.M4 | Prueba visual | seis combinaciones miradas | Playwright | HECHO |
| H1.S1.M6 | (agregada: el CI falló) Entrar al backoffice no deja errores en la consola | `verSimuladorDePagos` contesta 200 en todo ambiente; la precarga no pregunta | todos los E2E del backoffice; `*SimuladorDePagos*WebTest` | HECHO |
| H1.S1.M5 | Conectar con las operaciones reales | tipos del cliente generado y recorrido real | `ng test` + recorrido | HECHO |

### H1.S2 — Las operaciones del servidor (agregada: las escribe este trabajo, acordado con E1)
**CA:** Dado un operador con permiso en un ambiente de prueba, cuando contesta por el banco una recarga o un retiro ajeno, entonces sigue el mismo camino que un aviso real y queda anotado quién fue; fuera de pruebas, 404. **DoD:** `integrationTest` y `check` de `nucleo-financiero`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Listar y contestar recargas y retiros de otras personas | se mueve una sola vez y el asiento cuadra | `CU11SimulacionDeOperacionTest` | HECHO |
| H1.S2.M2 | Nadie contesta lo propio; cada permiso abre solo lo suyo | AP-CU10-11, AP-CU11-27, 403, y nada se mueve | ídem | HECHO |
| H1.S2.M3 | Rastro de lectura y bitácora de quién contestó, a quién y qué | una fila por acto; sin anotar no se simula | ídem | HECHO |
| H1.S2.M4 | En `production` no existen | 404 `AP-VAL-05` con todos los permisos y los dos interruptores puestos | `SimulacionDeOperacionEnProduccionWebTest`, `ArranqueSimulacionesTest` | HECHO |
| H1.S2.M5 | El menú pregunta con una operación que contesta 200 en todos lados y no abre datos de nadie | `verSimulaciones`; sin rastro al preguntar | ídem y `ng test` | HECHO |

## H2 — El IPA lleva siempre los clientes del commit
**CA:** Dada una Mac que ya compiló, cuando se corre el guion, entonces los clientes Dart se regeneran. **DoD:** abajo. **Estado:** HECHO
### H2.S1 — Guion
**CA:** no hay rama que saltee la generación. **DoD:** `bash -n` y corrida del paso con un cliente viejo. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Llamar siempre a `generateOpenApiClients` | un cliente alterado a mano vuelve a su contenido | `./gradlew generateOpenApiClients` tras alterar uno | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| E1 cambia rutas o nombres | la pantalla no encuentra el simulador (queda oculta, no falla) | rutas y tipos en un solo archivo |
| `RECARGA_ACREDITAR` sin sembrar | la parte de recargas no aparece | acordado con E13 |
