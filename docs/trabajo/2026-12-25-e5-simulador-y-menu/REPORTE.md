# Reporte — Simulador de pagos en el menú del backoffice, y clientes siempre regenerados en TestFlight

> **AVANCE: 12 / 12 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e5-soporte-20261225-h5`
- Peldaño de evidencia alcanzado: `VERIFIED` con el servicio real en local; en el servidor de TEST todavía no se probó.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El backoffice pregunta al servidor qué se puede simular, solo por lo que el permiso alcanza | `ng test` | PASS, `evidencia/corridas.txt` |
| H1.S1.M2 | «Pagos simulados» está en Operación › Recargas y desaparece si el servidor dice que no, contesta un error o no contesta | `ng test` y Playwright | PASS |
| H1.S1.M3 | El operador acredita una recarga y da por pagado o rechaza un retiro | `ng test` | PASS |
| H1.S1.M4 | Capturas en tres anchos y dos temas | `playwright test visual-pagos-simulados` | 42 de 42 |
| H1.S1.M6 | Entrar al backoffice no deja errores 404 en la consola, tampoco en producción | todos los E2E; `:servicios:aportes:{check,integrationTest}`; con el rol `svc_aportes`, `CU100SimuladorDePagosRolRealTest` | PASS |
| H1.S1.M5 | Desde el menú, con `nucleo-financiero` corriendo: una recarga acreditada, un retiro pagado y otro rechazado | recorrido con Playwright | PASS, `evidencia/recorrido-real.txt` |
| H1.S2.M1 | La recarga entra una vez aunque se repita o lleguen dos operadores a la vez; el retiro tiene un solo final | `integrationTest --tests '*CU11SimulacionDeOperacionTest'` | PASS |
| H1.S2.M2 | Nadie contesta lo propio y cada permiso abre solo lo suyo | ídem | PASS |
| H1.S2.M3 | Queda quién leyó, quién contestó, a quién y qué | ídem | PASS |
| H1.S2.M4 | En `production` las cuatro son 404, con todos los permisos | `*SimulacionDeOperacionEnProduccionWebTest` | PASS |
| H1.S2.M5 | El menú sabe qué se puede simular sin abrir la lista de nadie | `ng test` e `integrationTest` | PASS |
| H2.S1.M1 | El guion de TestFlight regenera siempre los clientes Dart | alterar un cliente y correr el paso de Gradle | el archivo volvió a su contenido |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
[evidencia/corridas.txt](./evidencia/corridas.txt) · [evidencia/recorrido-real.txt](./evidencia/recorrido-real.txt)

- Artifact de capturas: el del trabajo de frontend del CI del PR. Miré acá una muestra: claro en escritorio y tablet, oscuro en teléfono, y el menú de producción en escritorio.

## Seguridad y dinero
- Amenaza: que en producción se pueda acreditar sin un pago. Control: las operaciones no existen fuera de local/test, y eso lo decide el servidor. Ocultar el menú es comodidad, no una barrera.
- Doble envío: con una orden en viaje se bloquean todas las acciones, y el reintento después de un 500 lleva la misma clave de idempotencia (probado).
- Nadie se simula a su favor: ni el titular de la billetera, ni quien pidió el retiro, ni quien trabaja en el negocio dueño (AP-CU10-11, AP-CU11-27). Si no se puede saber si trabaja ahí, no se contesta (AP-CU11-28).
- Un retiro que todavía no está autorizado no se contesta, y la respuesta no queda guardada en el banco de prueba para después.
- Asiento de una recarga de 150,00: debe 150,00 = haber 150,00, dos líneas. Retiro de 100,00: debe 100,00 = haber 100,00.
- Idempotencia: la misma recarga contestada dos veces, y por dos operadores a la vez, deja el saldo en 1150,00 y no en 1300,00.
- Cuadre desde el mayor en el recorrido: 870,00 libres y 130,00 retenidos, más 150,00, menos 100,00 = 1050,00 libres.
- Reversa: un retiro rechazado libera la retención entera y no escribe asiento. No se agrega otro camino de reversa.
- Redondeo: no hay divisiones ni cálculos nuevos.
- Si no se puede anotar en la bitácora, no se simula.

## No cubierto
- El servidor de TEST. En el recorrido la sesión del operador y los otros servicios fueron dobles; `nucleo-financiero`, su base y su rol fueron reales.
- El guion de TestFlight no se corrió entero: necesita una Mac con Xcode. Se probó su sintaxis y el paso de Gradle.

## Desvíos del plan
- La primera versión averiguaba si había simulador con un 404. El CI la rechazó con razón (`entregas-automaticas.e2e.ts` exige la consola sin errores): cada operador con esos permisos los habría visto en producción. Salían del shell y de la precarga de pantallas, que corre las guardas sin navegar. No corrí todos los E2E antes de abrir el PR; ahora sí.
- La primera versión pedía la lista antes de saber si eran recargas o retiros, y fallaba. Lo detectaron las pruebas; ahora la clase llega como atributo fijo.
- La pantalla de cuotas pasó a `cuotas-simuladas.ts`. Su prueba dejó de comprobar el rótulo «Entorno de prueba», que ahora está en la pantalla contenedora y lo comprueban `ruta-del-simulador.spec.ts` y Playwright.

## Riesgos residuales
- Esta rama ya está unida con las corridas 8 y 9, que siembran `RECARGA_ACREDITAR`: tiene que entrar después de ellas.
- El doble del banco guarda en memoria: si el servicio se reinicia, un retiro en proceso se le vuelve a mandar y se puede contestar igual.

## Decisiones y ambigüedades
- Las cuotas simuladas se rigen por `PAGO_SIMULAR` en el servidor, el menú, la ruta y las pruebas. `ADMIN_PLATAFORMA` sin ese permiso recibe 403 y no ve la entrada.
- La bitácora dice «respuesta pedida»: se anota antes de contestar, así que puede quedar la de un pedido que después se rechazó.
- Se usan los interruptores que ya existían, `aportaya.recarga.qr.modo=prueba` y `RETIRO_DESEMBOLSO_MODO=prueba`, y no uno nuevo: con cualquiera de ellos, `production` no arranca (`GuardiaDeRecargaDePruebaTest`, `ArranqueSimulacionesTest`).
- La lista muestra solo lo que se puede contestar ahora: no trae recargas vencidas ni retiros a una cuenta que todavía está en espera.
- Operación ya tenía ocho pestañas, el tope. Por eso «Pagos simulados» va agrupado con «Recargas de saldo»; donde no hay simulador, el menú queda como antes.
- «Sistemas › Errores» entra al menú cuando #995 esté en `dev`.
