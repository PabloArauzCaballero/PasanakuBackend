# Plan — La app dice cuando la invitación no se creó (`AP-CU69-20`)

- Fecha: 2026-12-26 · Repos afectados: este · Predecesor: #1200 (servidor, contrato grupos 3.9.0)
- Resultado observable: quien invita y recibe el 503 `AP-CU69-20` lee que no se envió nada, conserva el teléfono escrito y «Volver a intentar» manda la invitación de nuevo.
- Kill-test: contestar 503 y mirar si la pantalla dice «Invitación creada» o si el botón no pide nada.

## Alcance
- IN: texto del código, título y reintento en `pantalla_invitar.dart`, su prueba.
- OUT: servidor (#1200) y el resto de los rechazos de invitar, que siguen igual.
- Ambigüedades registradas: ninguna.

## H1 — La invitación que no se creó se dice y se reintenta
**CA:** Dado un 503 `AP-CU69-20`, cuando la persona invita, entonces ve que no se creó, no pierde lo escrito y puede mandarla otra vez.
**DoD:** H1.S1 cerrada y la suite de la app en verde.
**Estado:** HECHO

### H1.S1 — Texto y pantalla
**CA:** el de H1. **DoD:** las cuatro filas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Texto propio del código | No cae en el genérico del 503 | `flutter test test/pasanaku/pantalla_invitar_sin_crear_test.dart` → verde | HECHO |
| H1.S1.M2 | Reintentar la manda de nuevo | Dos pedidos, misma clave y mismo teléfono | el mismo archivo → verde; sin el cambio, 2 en rojo | HECHO |
| H1.S1.M3 | Regresión de la app | Nada más cambia | `yarn workspace @aportaya/movil test:front` → verde | HECHO |
| H1.S1.M4 | Mirar la pantalla en el navegador | Se lee bien en tres anchos y dos temas | capturas miradas | HECHO |

`SIMULACION-65`: el servidor es un doble declarado del contrato 3.9.0. Correcto: 503 y después 201. Límite: dos 503 seguidos. Inválido: 409 definitivo, que no se reenvía.

## H2 — Mirada aparte de la 269 (salir de un grupo) por pantalla
**CA:** Dado un grupo real, cuando la persona pide su retiro, entonces los importes son los del servidor y lo que lee antes y después de confirmar dice lo mismo.
**DoD:** las tres filas, con servicios reales sobre 50c9180b7.
**Estado:** A MEDIAS

### H2.S1 — Recorridos
**CA:** el de H2. **DoD:** las tres filas. **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Salir sin deber nada y salir con una cuota aportada | Mismo importe en previa, hoja y resultado | recorrido de navegador con servicios reales | HECHO |
| H2.S1.M2 | Salir debiendo una cuota | Dice cuánto debe, deja pagar y volver a pedirlo | recorrido de navegador con servicios reales | A MEDIAS |
| H2.S1.M3 | El reparto al terminar el grupo | La pantalla dice lo que dice `/billetera/repartos` | recorrido de navegador con servicios reales | A MEDIAS |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Reintentar duplica la invitación | Dos invitaciones | Misma `Idempotency-Key` en los dos pedidos |
