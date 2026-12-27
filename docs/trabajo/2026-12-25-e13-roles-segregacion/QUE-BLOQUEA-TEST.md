# Operaciones sin pantalla: qué traba un recorrido en TEST

Revisado leyendo el código de la unión de TEST (644fd0352) el 2026-12-25, sobre la clasificación de A1 (`TAREAS-SIN-PANTALLA.md`, 1d551bcfa). No se ejercitó en vivo.
Traba: algo que se puede empezar en TEST y que nadie puede contestar desde una pantalla.

## Traban
| Qué | Quién lo empieza | Quién lo contesta | Qué hace falta |
|---|---|---|---|
| **Apelación de un incumplimiento** | La persona, desde la app («Apelar» en el detalle de su caso) | Cumplimiento: `INCUMPLIMIENTO_RESOLVER`, y otra persona que la que resolvió el descargo | **La pantalla.** No conviene apagar el inicio: la apelación es un derecho de la persona. Sin respuesta el caso no queda firme: no se la sanciona, y tampoco se cierra |
| **Coincidencia de cribado** | El personal, al cribar a un negocio | Cumplimiento: `CRIBADO_RESOLVER` | La pantalla **ya existe** en la rama de E7 (`cumplimiento/coincidencias`, `claude/e7-kyp-proveedores-20261225`, último cambio 0a567ef8d). Traba si esa rama no llega a TEST; mientras, no probar altas de negocio con coincidencia |

## No traban
| Qué | Por qué |
|---|---|
| Levantar una restricción de cobranza | Restringir a alguien solo lo puede pedir un servicio y hoy ninguno lo pide: nadie llega a estar restringido. Aceptar el descargo o la apelación la levanta sola |
| Segunda revisión de diligencia | El primer paso (elevar la diligencia) tampoco tiene pantalla: no hay nada que quede esperando. **Consecuencia:** en TEST nadie sube de nivel desde el backoffice |
| Pedido de datos personales | La app no ofrece pedirlo. Lo registra el personal con `DATOS_SENSIBLES_LEER` |
| Verificación de titularidad | La llama el servicio de entregas, no una persona |
| Disputa de pago | La app no la ofrece; la registra Soporte. Es la primera pantalla de la segunda tanda |
| Reembolso por aprobar | La app no ofrece pedirlo |

## Las que mueven dinero: no se habilitan
Doble firma que les corresponde, para cuando el usuario decida quién:
- Reembolso, reverso y devolución de comisión: pide una persona, aprueba otra. Quien es parte del movimiento no decide.
- Acreditar una recarga: la acredita Tesorería y la concilia otra persona.
- Anular un desembolso: la pide Operaciones y la autoriza quien no lo ejecutó.
- Bloqueo por autoridad: lo registra Cumplimiento con el oficio y lo confirma otra persona.
- Compras y presupuesto: las reglas de E14 ya separan quien pide, quien registra la factura y quien aprueba.
- Cierre de liquidación: lo prepara Contabilidad y lo cierra otra persona.

Moderar una reseña, cerrar una alerta de riesgo, revocar una insignia y compensar un evento de reputación son decisiones de una persona: van a la segunda tanda. Las 6 de `SUPER_ADMIN` esperan la decisión del usuario.
