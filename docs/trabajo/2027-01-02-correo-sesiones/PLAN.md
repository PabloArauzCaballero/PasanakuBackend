# Plan — correo desde el perfil y topes del código por WhatsApp

- Fecha: 2027-01-02 · Repos: PasanakuBackend · Predecesor: 2027-01-01-otp-whatsapp-endurecer (PR #1305)
- Nota: este archivo se escribió después de la primera tanda de código, no antes (desvío, ver REPORTE).
- Resultado observable: cambiar el correo cierra las otras sesiones y avisa en la app y al correo anterior; la respuesta
  no delata si el correo es ajeno; los topes de WhatsApp no superan los de la pasarela y reservan parte al ingreso.
- Kill-test: las pruebas nuevas pasan sin los arreglos.

## Alcance
- IN: los siete puntos del encargo, el tópico basura y la nota de `crear-topicos.sh`.
- OUT: encender WhatsApp, servidores, `docs/trabajo/2026-12-25-d1-pases`, lo fijado para el pase del 02/01.
- Supuesto: «dejando viva la actual» = igual que el cambio de clave de un participante (el personal no usa esta ruta).

## H1 — Correo desde el perfil y topes
**CA:** cada punto con una prueba que falla sin su arreglo. **DoD:** corrida en rojo sin arreglos y CI verde con ellos.

### H1.S1 — Microtareas (DoD: la prueba nombrada, en Actions)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Cerrar las demás sesiones | la otra queda revocada, la actual no | CU09CorreoDelPerfilTest | HECHO |
| H1.S1.M2 | Aviso en la app y al anterior por la cola | fila en bandeja y en cola | CU80CorreoCambiadoTest, CU09 | HECHO |
| H1.S1.M3 | Envío fuera de la respuesta | responde con el envío trabado | CU09CorreoDelPerfilTest | HECHO |
| H1.S1.M4 | La espera de 24 h antes de confirmar | texto visible en los dos pasos | correo_de_cuenta_test.dart | HECHO |
| H1.S1.M5 | Topes bajo los de la pasarela | compara los dos valores | test_topes_de_whatsapp.py | HECHO |
| H1.S1.M6 | Parte reservada al ingreso | entra con el alta agotada | CU04CelularSinOtroCanalTest | HECHO |
| H1.S1.M7 | Pasarela fuera de la transacción | se consulta sin transacción | CU04CelularSinOtroCanalTest | HECHO |
| H1.S1.M8 | Sin tópico `persona_` | ningún tópico termina en `_` | test_listar_topicos.py | HECHO |
| H1.S1.M9 | Nota de `crear-topicos.sh` | está en `despliegue/TEST.md` | `grep crear-topicos despliegue/TEST.md` | HECHO |

## Riesgos
| Riesgo | Mitigación |
|---|---|
| Envío en otro hilo: un fallo no se ve | la persona vuelve a pedir; queda en el log |
| Semillas nuevas sin aplicar en TEST | nota del próximo pase |
