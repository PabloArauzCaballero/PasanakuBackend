# Plan — Que los avisos por correo lleguen (E12 · 2)

- Fecha: 2026-12-25 · Rama: local, sobre `claude/e12-autenticador-20261225` · Predecesor: `2026-12-25-e12-autenticador` (H6.S1.M7)
- Resultado observable: quien confirmó su correo recibe por correo los avisos de seguridad de su cuenta.
- Kill-test: con el correo confirmado, `notificaciones` suprime el aviso con «El CORREO del destinatario no esta verificado».

## Hechos
- Ningún código de producción escribe `canal_vinculado` para `CORREO`; lo hacen solo los datos de desarrollo. `CanalPushRepositorio` lo hace para `PUSH`.
- No existe un evento de correo confirmado. `usuario.correo_verificado_en` nunca se completa; la prueba real es el token consumido.
- Hoy ningún camino cambia `usuario.correo` después del alta.
- La consulta de `notificaciones` a otros servicios está apagada y exige una cuenta de servicio con segundo factor.

## Alcance
- IN: evento nuevo en identidad, su trabajo, consumidor nuevo en `notificaciones`, variable en el compose, documentación.
- OUT: despacho, enrutamiento, proveedores, `CanalPushRepositorio`; una pantalla para cambiar el correo; la regla que suprime correos sin verificar.
- Decisión: el correo viaja **cifrado** (AES-256-GCM, `CONTACTO_LLAVES` por versión, con el id de la persona como dato asociado). La regla 90.2 no admite datos de contacto en claro en un evento, y la alternativa (consulta entre servicios) pide una cuenta de servicio que hoy no existe.

## H1 — El correo confirmado es un canal
**CA:** Dado una persona con el correo confirmado, cuando identidad avisa un cambio de acceso, entonces el correo sale. **DoD:** pruebas con el rol real y recorrido con el correo falso. **Estado:** HECHO
### H1.S1 — Identidad publica
**CA:** una sola vez por persona, sin el correo en claro. **DoD:** `CorreoDeContactoRepositorioTest`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Evento `identidad.correo_de_contacto_actualizado` en la transacción que marca el correo | el correo no aparece en la base ni en la carga | `CorreoDeContactoRepositorioTest` | HECHO |
| H1.S1.M2 | Trabajo que cubre a los confirmados nuevos y a los de antes | segunda corrida y dos réplicas: 0 eventos | `CorreoDeContactoRepositorioTest` | HECHO |
| H1.S1.M3 | Correo cambiado sin confirmar | publica que ya no hay correo | `CorreoDeContactoRepositorioTest` | HECHO |
### H1.S2 — Notificaciones registra
**CA:** idempotente, un canal activo por persona. **DoD:** `CanalCorreoRepositorioTest`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Vincular, reemplazar y desvincular | la casilla vieja deja de ser canal | `CanalCorreoRepositorioTest` | HECHO |
| H1.S2.M2 | No aflojar lo que la persona pidió ni la regla de verificado | bloqueado sigue bloqueado | `CanalCorreoRepositorioTest` | HECHO |
| H1.S2.M3 | Borde Kafka | sobre o carga ajena se rechaza | `ConsumidorDeCorreosDeContactoTest` | HECHO |
### H1.S3 — Cierre
**CA:** el aviso llega al correo falso. **DoD:** salida en `evidencia/`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Variable en el compose y guía | generadores sin diferencias | `generar_compose.py --coolify` | HECHO |
| H1.S3.M2 | Regresión de los dos servicios y gates | 0 fallos | Gradle y verificadores | HECHO |
| H1.S3.M3 | Recorrido real | avisos recibidos, incluida una cuenta confirmada antes | guion local | HECHO |
| H1.S3.M5 | Condiciones de la orquestadora: versión de llave, dato asociado y ADR (agregada en curso) | rotar no pierde mensajes; otra persona no descifra | `CifradoDeContactoTest` | HECHO |
| H1.S3.M6 | Lo suprimido antes no sale al cargar la llave (agregada) | 0 envíos | `CanalCorreoRepositorioTest` | HECHO |
| H1.S3.M7 | Cola de fallos de todos los oyentes, con control en CI (agregada) | un oyente ilegible hace fallar el control | `test_listar_topicos.py` | HECHO |
| H1.S3.M4 | Guía: si pierde el teléfono la única persona que aprueba | escrito | `docs/operacion/ingreso-al-backoffice.md` | HECHO |
