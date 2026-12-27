> **AVANCE: 10 / 10 — 100 %.**

# Reporte — El operador confirma su correo al entrar

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h16`
- Peldaño de evidencia alcanzado: TESTED

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El operador pide un código a su correo, lo escribe y queda confirmado y registrado para los avisos | `integrationTest --tests '*CU194ConfirmarMiCorreo*'` | PASS |
| H1.S1.M2 | Solo sobre la cuenta del token; un participante recibe 403 | `webTest` | PASS |
| H1.S2.M1 | Se lo pide antes de entrar; si el correo falla o no llega, puede seguir y se lo vuelve a pedir al próximo ingreso | `ng test`, `playwright test confirmar-mi-correo` | PASS, 8 recorridos |
| H2.S1.M1 | «Administradores sin correo confirmado» en el tablero de sistemas | `integrationTest --tests '*Indicadores*'` | PASS |
| H2.S1.M2 | Alarma ALR-06 cuando hay al menos uno | `:plataforma:comun-pruebas:check` | PASS |
| H2.S1.M3 | Al dueño «cambió tu acceso»; a cumplimiento «cambió el acceso de otra persona del equipo», sin nombre ni correo | `integrationTest --tests '*CU80Texto*'` | PASS |
| H3.S1.M1 | Con Gmail caído ningún `SUPER_ADMIN` sin confirmar entra con nada; otro cargo entra con contraseña y autenticador | `RescateSinCorreoRepositorioTest` | PASS |
| H3.S1.M2 | **Defecto corregido:** un `SUPER_ADMIN` sin autenticador lo activaba con un código de su correo y después no podía entrar, porque ese código no contaba como confirmación | la misma | PASS |
| H3.S1.M3 | Los pasos del rescate, en `docs/operacion/ingreso-al-backoffice.md` | lectura | Escrito; falta que lo revise D1 |
| H3.S1.M4 | El indicador baja al confirmar y registrar, sin tocar la base a mano | `CU194ConfirmarMiCorreoTest` | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
identidad       1076 pruebas, 0 fallos
notificaciones   499 pruebas, 0 fallos
auditoria        317 pruebas, 0 fallos
backoffice      1956 specs, 0 fallos; después del último ajuste de la guardia, 508 de ingreso, núcleo y layout
recorridos en navegador: 38, 0 fallos (correo, autenticador, shell, accesibilidad, restaurar sesión)
testBarrido de todos los módulos: 0 fallos · controles de la bóveda, contratos, criterios, seguridad y rol real: 0
esquema dos veces desde dev y desde test: diferencia 0 (solo cambian semillas)
```
- Artifact de capturas: `backoffice-capturas-<sha>` del CI, cuando corra. Revisadas a mano: móvil, tablet y escritorio, claro y oscuro.

### Seguridad (regla 90.6)
| Amenaza | Control | Prueba |
|---|---|---|
| Confirmar un correo ajeno | la cuenta y el correo salen del token; la huella del código es la del correo de esa cuenta | `codigoAjeno`, `cuerpoInvalido` |
| Adivinar el código | cinco intentos y se bloquea, aunque después venga el bueno | `codigoIncorrecto` |
| Llenar una casilla de correos | los mismos límites del alta | `limites` |

Riesgo residual: la pantalla se puede saltear. Es un pedido a la persona, no un control de acceso; por eso existe la alarma.

## No cubierto
- Gmail real y el servidor de TEST. En el navegador, las tres rutas las contesta un doble.
- La alarma no la corre nadie todavía en el servidor.

## Desvíos del plan
- Angular corre las guardias de una ruta a la vez y la del correo preguntaba de más. Ahora espera a la del autenticador; lo encontró el recorrido de esa pantalla.

## Riesgos residuales
- Sin `CONTACTO_LLAVES`, la alarma suena por todos los administradores: es cierto, no les llega ningún aviso.
- Quien no tiene correo cargado necesita que otra persona se lo cargue.

## Decisiones y ambigüedades
- «Seguir y confirmarlo la próxima vez» aparece después del primer pedido, no antes. También sirve si el proveedor dice que salió y nunca llegó. A confirmar con la orquestadora.
- Cuentan como administradores `SUPER_ADMIN`, `ADMIN_PLATAFORMA`, `SYSTEMS_ADMIN` y `RESPONSABLE_SEGURIDAD`. El pedido decía «superusuarios». A confirmar con la orquestadora.
- `identidad` 2.13.0 es el número que dio F1.
