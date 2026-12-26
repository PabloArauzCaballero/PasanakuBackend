# Plan — Sin conexión al comprar, y el grupo que ya empezó

- Fecha: 2026-12-26 · Repos afectados: PasanakuBackend (app Flutter) · Predecesor: `2026-12-25-e4-botones-sin-llamada`
- Resultado observable: quien compra sin señal lee si la compra se hizo, si no se hizo o si no se sabe; quien abre un grupo iniciado lee «En curso».
- Kill-test: comprar con la red cortada antes de mandar y buscar «lo último que vimos» en la hoja.

## Alcance
- IN: la hoja de compra de la tienda, sus textos de devolución, el estado del grupo en su detalle, y el rechazo por varios intentos al cambiar la contraseña.
- OUT: pagar con QR, transferir y retirar (E2); el servidor.
- Ambigüedades: la orquestadora propuso «Estamos verificando si se hizo». La app no verifica sola, así que dice «todavía no sabemos» y ofrece «Mis compras». A confirmar con ella.

## H1 — La app dice lo que pasó
**CA:** Dado un corte, cuando ocurre antes o después de mandar la compra, entonces el mensaje es el de ese caso. **DoD:** pruebas dirigidas, suite, goldens, accesibilidad y recorrido con servicios reales. **Estado:** HECHO

### H1.S1 — Textos y estado
**CA:** ningún mensaje afirma algo que no se sabe. **DoD:** los de abajo. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Grupo `CONFORMADO` se muestra «En curso» | No dice «listo para empezar» | `flutter test test/pasanaku/detalle_ux_del_grupo_test.dart` → verde | HECHO |
| H1.S1.M2 | Corte antes de mandar la compra | «No se hizo la compra ni se movió tu saldo», salvo que haya otra en duda | `flutter test test/alianzas/compra_en_duda_test.dart` → verde | HECHO |
| H1.S1.M3 | Corte o respuesta ilegible después de mandarla | «Todavía no sabemos», con «Ver mis compras», y la clave se conserva | `flutter test test/alianzas` → verde | HECHO |
| H1.S1.M4 | La devolución puede tardar hasta un día más (condición 250) | Los tres textos lo dicen | `flutter test test/alianzas` → verde | HECHO |
| H1.S1.M5 | Varios intentos al cambiar la contraseña, `AP-CU04-05` | Dice desde cuándo se puede volver a probar y da la salida | `flutter test test/identidad/cambiar_clave_test.dart` → verde | HECHO |
| H1.S1.M6 | Recorrido de la compra con servicios reales | Una sola compra tras perder la respuesta | navegador contra el armado local → `evidencia/recorrido.txt` | HECHO |
| H1.S1.M7 | El aviso de un fallo se ve a 360 px después de escribir, en «Cambiar contraseña» y «Verificación adicional» | El título del aviso se puede tocar | `flutter test test/identidad` → verde; en rojo sin el arreglo en la segunda | HECHO |
| H1.S1.M8 | Una compra devuelta dice «Sin entrega, plata devuelta»; y si al cambiar la contraseña se cierra esta sesión, el botón es «Volver a entrar» | Cierto si se canceló o venció; el botón lleva al ingreso | `flutter test test/alianzas test/identidad/cambiar_clave_test.dart` → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Decir que no se compró con otra compra en duda | La persona compra dos veces | Se mira si hay una en duda antes de afirmarlo; hay prueba |
