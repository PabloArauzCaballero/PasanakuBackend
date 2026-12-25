# Reporte — Simulador de pagos en el menú del backoffice, y clientes siempre regenerados en TestFlight

> **AVANCE: 6 / 7 — 85,7 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e5-soporte-20261225-h5`
- Peldaño de evidencia alcanzado: `TESTED`. La pantalla de recargas y retiros se probó contra un doble del contrato; el servidor todavía no tiene esas operaciones.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El backoffice pregunta al servidor qué se puede simular, solo por lo que el permiso alcanza | `ng test` | PASS, `evidencia/corridas.txt` |
| H1.S1.M2 | «Pagos simulados» está en Operación › Recargas y desaparece si el servidor contesta 404, 403 o 500 | `ng test` y Playwright | PASS |
| H1.S1.M3 | El operador acredita una recarga y da por pagado o rechaza un retiro | `ng test` | PASS contra doble |
| H1.S1.M4 | Capturas en tres anchos y dos temas | `playwright test visual-pagos-simulados` | 42 de 42 |
| H1.S1.M6 | Entrar al backoffice no deja errores 404 en la consola, tampoco en producción | todos los E2E; `:servicios:aportes:{check,integrationTest}`; con el rol `svc_aportes`, `CU100SimuladorDePagosRolRealTest` | PASS |
| H2.S1.M1 | El guion de TestFlight regenera siempre los clientes Dart | alterar un cliente y correr el paso de Gradle | el archivo volvió a su contenido |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M5 | BLOQUEADO | Que las cuatro operaciones de E1 estén en `dev`. Falta cambiar los tipos escritos a mano por los del cliente generado y hacer el recorrido con el servicio real |

## Evidencia
[evidencia/corridas.txt](./evidencia/corridas.txt)

- Artifact de capturas: el del trabajo de frontend del CI del PR. Miré acá una muestra: claro en escritorio y tablet, oscuro en teléfono, y el menú de producción en escritorio.

## Seguridad y dinero
- Amenaza: que en producción se pueda acreditar sin un pago. Control: las operaciones no existen fuera de local/test, y eso lo decide el servidor. Ocultar el menú es comodidad, no una barrera.
- Doble envío: con una orden en viaje se bloquean todas las acciones, y el reintento después de un 500 lleva la misma clave de idempotencia (probado).
- Asientos, cuadre y reversa (regla 91.6): este cambio no escribe en el mayor. Los tiene que mostrar el trabajo de E1.

## No cubierto
- Ninguna operación de recargas o retiros se ejercitó contra `nucleo-financiero`.
- El guion de TestFlight no se corrió entero: necesita una Mac con Xcode. Se probó su sintaxis y el paso de Gradle.

## Desvíos del plan
- La primera versión averiguaba si había simulador con un 404. El CI la rechazó con razón (`entregas-automaticas.e2e.ts` exige la consola sin errores): cada operador con esos permisos los habría visto en producción. Salían del shell y de la precarga de pantallas, que corre las guardas sin navegar. No corrí todos los E2E antes de abrir el PR; ahora sí.
- La primera versión pedía la lista antes de saber si eran recargas o retiros, y fallaba. Lo detectaron las pruebas; ahora la clase llega como atributo fijo.
- La pantalla de cuotas pasó a `cuotas-simuladas.ts`. Su prueba dejó de comprobar el rótulo «Entorno de prueba», que ahora está en la pantalla contenedora y lo comprueban `ruta-del-simulador.spec.ts` y Playwright.

## Riesgos residuales
- El menú muestra la entrada a quien puede simular cuotas. A Tesorería le aparece cuando `nucleo-financiero` publique qué simula (pedido a E1).
- `RECARGA_ACREDITAR` todavía no está en `dev`: hasta entonces la parte de recargas no se ve.

## Decisiones y ambigüedades
- Operación ya tenía ocho pestañas, el tope. Por eso «Pagos simulados» va agrupado con «Recargas de saldo»; donde no hay simulador, el menú queda como antes.
- «Sistemas › Errores» entra al menú cuando #995 esté en `dev`.
