# Reporte — Sin conexión al comprar, y el grupo que ya empezó

> **AVANCE: 8 / 8 — 100 %.**

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-marketplace-20261225-h18`
- Peldaño de evidencia alcanzado: `REGRESSION_VERIFIED` en la app. CI no corrió: los commits llevan `[skip ci]`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Un grupo ya iniciado dice «En curso» | `flutter test test/pasanaku/detalle_ux_del_grupo_test.dart` | PASS |
| H1.S1.M2 | Sin señal antes de mandar: «No se hizo la compra ni se movió tu saldo» | `flutter test test/alianzas` | PASS |
| H1.S1.M3 | Corte o respuesta ilegible después: no se sabe, y se mira en «Mis compras»; la clave se conserva | `flutter test test/alianzas` | PASS |
| H1.S1.M4 | La devolución avisa que puede tardar un día más | `flutter test test/alianzas` | PASS |
| H1.S1.M5 | Varios intentos al cambiar la contraseña: desde cuándo volver a probar, y la salida por «¿Olvidaste tu contraseña?» | `flutter test test/identidad` | PASS |
| H1.S1.M6 | Recorrido con servicios reales | navegador | PASS, `evidencia/recorrido.txt` |
| H1.S1.M7 | El aviso de un fallo se ve también después de bajar a escribir | `flutter test test/identidad` | PASS |
| H1.S1.M8 | «Sin entrega, plata devuelta» y «Volver a entrar» | `flutter test test/alianzas test/identidad/cambiar_clave_test.dart` | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Dinero (regla 91.6)
- No cambia ningún importe ni asiento: cambian mensajes y cuándo se conserva la clave de idempotencia.
- Repetir: la compra sin respuesta quedó una sola vez, y reintentar usa la misma clave (`compra_en_duda_test.dart`).

## Evidencia
Ver [`evidencia/recorrido.txt`](./evidencia/recorrido.txt). Capturas miradas en 390 px claro; ninguna se versiona.

## No cubierto
- Un teléfono físico sin señal: se cortó la red en el navegador.
- `AP-CU04-05` contra el servidor nuevo: solo contra un doble del contrato.

## Desvíos del plan
ninguno

## Riesgos residuales
- Un error 5xx al comprar conserva la clave, pero muestra el texto general del error.

## Decisiones y ambigüedades
- «Todavía no sabemos» en vez de «Estamos verificando»: la app no consulta sola. A confirmar con la orquestadora.
