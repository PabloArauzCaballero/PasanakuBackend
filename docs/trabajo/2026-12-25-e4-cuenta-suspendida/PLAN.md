# Plan — La pantalla de una cuenta suspendida (E4, condición 70)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`apps/movil`) · Predecesor: `2026-12-25-e4-descargo-por-mora`
- Resultado observable: quien entra con la cuenta suspendida ve qué pasa, hasta cuándo y qué puede hacer, y no se choca con ningún rechazo suelto.
- Kill-test: con una sesión limitada, cualquier ruta de la app que el servidor no abre lleva a esta pantalla.

## Alcance
- IN: `apps/movil/lib/pantallas/cuenta_suspendida/`, el reclamo `alcance` de la sesión, la regla de rutas y la barra; el formulario compartido con el caso por mora.
- OUT: el servidor (E17 publica «mi medida», E1 abre el pago), la pantalla de aportar (E2), el chat de soporte (E5).
- Ambigüedades:
  - ¿Puede pagar? Lo decide el usuario; la pantalla le pregunta al servidor y no lo adivina. E1 lo deja en dos interruptores.
  - ¿Por dónde pide ayuda? Resuelto: E5 lo deja hecho y apagado; CU-134 A-4 (Pablo, 2026-11-26) lo bloquea mientras no se decida otra cosa.
  - ¿Puede pagar? Resuelto por A-4: solo la cuota y con saldo; cargar queda bloqueado. La pantalla ya lo cumple.
  - Campos de «mi medida»: los acordados por mensaje con E17. A verificar cuando la publique.

## H1 — La persona entiende qué pasa y puede defenderse
**CA:** Dada una cuenta suspendida, cuando la persona entra, entonces ve su situación, la fecha límite y las acciones que tiene, y ninguna otra pantalla le devuelve un error.
**DoD:** suites de la app en verde, capturas miradas y recorrido con E17 y E1 reales.
**Estado:** HECHO

### H1.S1 — Entrar
**CA:** la sesión limitada llega siempre a la pantalla. **DoD:** `acceso_a_rutas_test`, `cuenta_suspendida_test`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Leer `alcance` del token | Solo RESTRINGIDO limita; ilegible no | `cuenta_suspendida_test.dart` | HECHO |
| H1.S1.M2 | Llevar a la pantalla lo que el servidor no abre | Una ruta nueva cae ahí sola | ídem | HECHO |

### H1.S2 — Ver y responder
**CA:** texto por causal, plazos, descargo y apelación. **DoD:** ídem. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Sin expediente, siempre el mismo texto neutro | No nombra el silencio ni cambia según la respuesta | ídem | HECHO |
| H1.S2.M2 | Con expediente: motivo permitido, plazo y estado | Cada estado dice qué sigue | ídem | HECHO |
| H1.S2.M3 | Responder y apelar | Corte conserva lo escrito; reintentar usa la misma clave | ídem | HECHO |
| H1.S2.M4 | Mis cuotas, según lo que abra el servidor | Abierto: se pagan; cerrado: lo dice sin error | ídem | HECHO |
| H1.S2.M5 | Una cuota con el pago en proceso ofrece «Ver cómo va» y no pagar otra vez | No se ofrece un segundo pago | `cuenta_suspendida_test.dart` | HECHO (`pagoEnProceso` de aportes 3.0.0) |
| H1.S2.M6 | Botón de soporte solo si el servidor lo tiene encendido | `listarMisTickets` 403 `AP-SEG-02`: sin botón ni promesa; encendido: abre, lee y contesta, sin foto ni cierre | `cuenta_suspendida_test.dart` | HECHO; el interruptor sigue apagado en todos los entornos (CU-134 A-4) |

### H1.S3 — Cierre
**CA:** se ve bien y funciona con los servicios reales. **DoD:** capturas y recorrido. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Mirarla en tres anchos y dos temas | Sin desbordes | capturas | HECHO |
| H1.S3.M2 | Recorrido contra el DOBLE de `GET /identidad/medidas-cuenta/mia` y de lo que abre E1, en tres niveles: correcto (medida con plazo), límite (sin medida, plazo vencido, pago cerrado) e inválido (503, 403, 404, forma desconocida) | Entrar, responder, apelar y ver las cuotas, sin un error suelto | `flutter test test/cuenta_suspendida` → 13 PASS | HECHO |
| H1.S3.M3 | Repetir el recorrido con E17 y E1 reales: el doble no reemplaza esta integración | Suspender, responder, pagar y volver | `evidencia/` | HECHO — 2026-12-30: suspender, responder, pagar y volver contra los servicios reales, por API (13 casos, 0 mal) y por la app web con capturas miradas → `evidencia/H1.S3.M3-suspension-real.txt`, `guiones/`. Sin teléfono ni lector de pantalla |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| E17 publica otra forma | La pantalla cae al texto neutro | Lectura tolerante; se simulan correcto, límite e inválido (regla 65) y se repite con lo real |
