# Plan — «Cambiar contraseña» la cambia de verdad (condición 239)

- Fecha: 2026-12-25 · Repo: PasanakuBackend · Predecesor: la prueba por pantalla de E4
- Resultado observable: desde el perfil, la persona cambia su contraseña, lo ve confirmado, la vieja deja de servir y sus otras sesiones se cierran.
- Kill-test: tocar «Guardar contraseña nueva» y que no salga ningún pedido al servidor.

## Alcance
- IN: la pantalla de cambiar contraseña y su llamada. OUT: recuperar la clave, la baja y el servidor.

## H1 — El cambio ocurre y se entiende
**CA:** Dada una persona con sesión, cuando guarda una contraseña nueva válida, entonces entra solo con la nueva. **DoD:** pruebas y recorrido con los servicios reales. **Estado:** HECHO

### H1.S1 — Llamar al servidor y decir qué pasó
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El botón llama a `cambiarClave`, una sola vez | dos toques, un pedido | `test/identidad/cambiar_clave_test.dart` | HECHO |
| H1.S1.M2 | Cada rechazo en su campo; sin respuesta, no se afirma nada | no se borra lo escrito ni se ve el texto del servidor | ídem | HECHO |
| H1.S1.M3 | La regla es la del contrato: 10 caracteres | con 9 no se puede mandar | ídem | HECHO |
| H1.S1.M4 | Recorrido real | la vieja da rechazo, la nueva entra, la otra sesión queda sin acceso y esta sigue | evidencia | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin clave de idempotencia, un corte deja la duda | la persona no sabe cuál usar | el aviso le dice que pruebe las dos |
