> **AVANCE: 4 / 4 — 100,0 %.** Falta el CI, con turno de F1.

# Reporte — «Cambiar contraseña» la cambia de verdad (condición 239)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-marketplace-20261225-h17`, sobre `dev`
- Peldaño de evidencia: **VERIFIED** en Chromium con los servicios reales.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 a M3 | El botón llama al servidor una vez, cada rechazo va en su campo y se piden 10 caracteres | `flutter test test/identidad/cambiar_clave_test.dart` | PASS |
| H1.S1.M4 | La vieja deja de servir, la nueva entra, las otras sesiones se cierran | recorrido por pantalla | PASS, [`recorrido.txt`](./evidencia/recorrido.txt) |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Evidencia
- [`recorrido.txt`](./evidencia/recorrido.txt). Capturas miradas a 390 px, tema claro: rechazo y éxito. Van como adjunto del PR.

### Seguridad (regla 90.6)
| Amenaza | Control | Prueba |
|---|---|---|
| Alguien con la sesión abierta cambia la clave sin saber la actual | la valida el servidor (`CU09CambiarCredencial`) | actual equivocada: 422 |
| Una sesión robada sigue viva después del cambio | el servidor cierra las demás | 401 en dos servicios |
| La clave queda escrita en la app o en un registro | los campos se vacían al terminar; el registro de rechazos solo lleva ruta y código | leído |

## No cubierto
- Tema oscuro y anchos mayores, mirados. Un teléfono real.

## Desvíos del plan
Ninguno.

## Riesgos residuales
- El servidor acepta como «nueva» la misma contraseña que se usa hoy, la primera vez. Avisado a la dueña de identidad.
- Abrir la cuenta y recuperarla piden 8 caracteres; cambiarla, 10. Es lo que dicen los contratos.

## Decisiones y ambigüedades
- ¿El mínimo tiene que ser el mismo en los tres casos? Lo decide el producto; acá se sigue el contrato.
