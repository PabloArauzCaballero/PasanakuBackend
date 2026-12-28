> **AVANCE: 13 / 13 — 100 %.**

# Reporte — Reembolsos y reversos a la vista de Contabilidad (condición 180)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225-h20`
- Peldaño: `REGRESSION_VERIFIED` en los servicios y la pantalla por separado. Todo junto, con los servicios levantados: sin probar.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 · M2 | Listado de reversos pedidos en los cuatro estados, con los viejos sin solicitud; cada lectura deja rastro | `integrationTest --tests '*CU14SolicitudesDeReverso*'` | PASS, `evidencia/servidor-regresion.txt` |
| H1.S1.M3 | Un reembolso se abre en el libro por su identificador | `integrationTest --tests '*CU192*'` | PASS, ídem |
| H1.S1.M4 · M5 | La operación dice si se puede pedir su reverso; el permiso nuevo pide y no autoriza ni rechaza lo ajeno | `integrationTest --tests '*CU14PedirDesdeElLibro*'`, `webTest --tests '*ReversoCuatroOjos*'` | PASS, ídem |
| H1.S2.M1 · M2 | Listado de reembolsos según su historial, con motivo del rechazo y rastro | `integrationTest --tests '*CU19Listado*'`, `webTest --tests '*Reembolsos*'` | PASS, ídem |
| H2.S1.M1 a M4 | Pantalla Devoluciones, diálogo «Pedir un reverso», menú y accesibilidad | specs, `playwright test e2e/devoluciones.e2e.ts` | PASS, 31 de 31, `evidencia/front-y-verificadores.txt` |
| H3.S1.M1 · M2 | Regresión de núcleo, aportes, identidad y auditoría; lint, front, app y verificadores | ver evidencia | 0 fallos |

## A medias
ninguna

## Pendiente
ninguna dentro del plan. El PR espera el turno y la base que dé F1.

## Dinero (regla 91.6)
1. **Asientos**: no se agrega ninguno. Las dos rutas nuevas son `GET`; pedir un reverso solo escribe la solicitud y el saldo queda igual (`sePideUnaVez`).
2. **Idempotencia**: el mismo pedido dos veces devuelve la misma respuesta y deja una sola solicitud. En el navegador, el reintento tras un 503 lleva la misma clave.
3. **Cuadre**: los importes salen del movimiento original del libro; no se suma nada.
4. **Reversa**: la ejecuta CU-14, sin cambios; su regresión pasa, también la carrera entre rechazar y reversar (`CU19RechazoConReversaTest`).
5. **Redondeo**: no hay divisiones.

## Seguridad
- **Amenaza**: que quien pide termine autorizando, o que alguien sin el permiso vea devoluciones ajenas.
- **Control**: `REVERSO_SOLICITAR` no abre la segunda firma ni el rechazo; una persona con los dos permisos tampoco firma lo suyo. Los listados exigen `CONTABILIDAD_LIBRO_LEER`.
- **Prueba**: 401 y 403 por ruta, sin rastro ni lectura; cinco mutaciones detectadas (`evidencia/mutaciones.txt`).
- **Riesgo residual**: el rastro de un reembolso nombra a quien lo pidió. Hoy coincide con quien pagó; si algún día lo pide otra persona, habrá que preguntarle el dueño a `grupos`.

## Evidencia
- `evidencia/servidor-regresion.txt`, `evidencia/mutaciones.txt`, `evidencia/front-y-verificadores.txt`.
- Capturas: 30, en tres anchos y dos temas. Miré una selección: Devoluciones en los tres anchos, y muestras del vacío, de la falla de un servicio, del diálogo y de la cuota con QR. No se versionan; las publica la corrida de CI cuando haya PR.

## No cubierto
- Todos los servicios juntos y el humo.
- Los listados con volumen: no medí el plan de la consulta y no hay índice por fecha de pedido.
- Lector de pantalla real: solo axe y teclado.

## Desvíos del plan
- El permiso de pedir lo recibe también Tesorería: la regla D6 exige que Finanzas tenga los mismos permisos que Tesorería.
- `PagosController` pasó las 300 líneas: las rutas de reembolsos quedaron en `RutasDeReembolsos`, sin cambiar su comportamiento.
- Se corrigió `CU192OperacionesRealesTest`, que al unir las dos ramas había quedado sin declarar los dueños de las billeteras.

## Riesgos residuales
- Cambian los contratos de `nucleo-financiero` (3.32.0) y `aportes` (3.3.0): las versiones definitivas las da F1.
- Para desplegar: la semilla de permisos antes que los servicios, y los servicios antes que el backoffice.

## Decisiones y ambigüedades
- **A1** Quién pide un reverso: Contabilidad, Finanzas y Tesorería → usuario; la semilla, E13.
- **A2** Quién ve Devoluciones: quien ya lee el libro → usuario.
- **A3** Con qué asiento queda un reembolso pagado por fuera de la billetera → Contabilidad. Hoy no deja ninguno y la pantalla lo dice.
- No se agregó el par pedir/autorizar a la tabla de permisos incompatibles: esa lista pide una definición de negocio → usuario.
