# H2.S1.M1 — tabla «pantalla · acción · texto visto · código real · HTTP» (app web, stack local, 2026-12-09)

Contra el identidad local real (pasarela `ensayo/proxy_cors.py`). Cuentas sintéticas del seed de desarrollo.

| Pantalla | Acción | Texto visto | Código real | HTTP |
|---|---|---|---|---|
| Ingreso | celular y contraseña correctos | «Tu billetera» (saldo, movimientos) | — | POST /sesiones 200 |
| Ingreso | contraseña mala | «El celular o la contraseña no coinciden.» + «Referencia: <trazaId>» | AP-CU04-01 | POST /sesiones 422 |
| Ingreso | celular inexistente | el mismo texto (no revela si el celular existe) | AP-CU04-01 | POST /sesiones 422 |
| Billetera | pasan ~16 min con la app abierta | sin cambio visible; la sesión sigue | — | GET /billetera/{id}/saldo 401 → POST /sesion/refrescar 200 → se reintenta (ver h10-s2-m3-registro.txt) |
| Alta fase 1 | «Continuar» con datos válidos | «Confirmar correo» | — | POST /usuarios/verificaciones/correo 202 |
| Alta fase 1 | pedir otro código para el mismo correo | «Pediste varios códigos. Esperá un momento y volvé a intentarlo.» + Referencia | (rate limit) | POST … 422 |
| Alta (código) | código correcto | Fase 2 «Tu identidad» | — | POST …/confirmacion 200 |
| Alta (cualquier paso) | guardar borrador | sin texto (la app lo absorbe) | — | PUT …/borrador **401** (hallazgo) |
| Perfil | abrir «Tu identidad» de una cuenta sin verificación cargada | «No pudimos ver cómo va tu verificación. Revisá tu conexión y probá de nuevo.» + «Reintentar» | — | GET /usuarios/{id}/verificacion **404** (hallazgo: es «no hay registro», no un problema de conexión) |
| Cierre de sesión | «Cerrar sesión» | portada en 0,8 s | — | DELETE /sesion 204 |
| (arranque) | cualquier carga | — | — | GET /version 404 (la pasarela de ensayo no tiene esa ruta: ENVIRONMENT) |

Nota de método: dos corridas iniciales mostraron AP-CU04-01 con credenciales correctas; se debió a que el guion tipeaba sin esperar el foco del campo (la contraseña llegaba incompleta). Con esperas, 4 de 4 ingresos correctos entraron y los 3 incorrectos fallaron como arriba. No se encontró un bloqueo de cuenta.
