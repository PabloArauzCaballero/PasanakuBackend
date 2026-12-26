# Diseño — Los dos primeros administradores de una base nueva (condición 290)

- Fecha: 2026-12-26 · Estado: **propuesta, sin código**. La revisan R4 y R5; decide el usuario.
- Para producción. En TEST sigue la siembra por lista (CU-197).

## El problema

En una base nueva nadie puede dar de alta a nadie: el alta la hace una persona que ya entra, y los actos delicados piden una
segunda. La siembra de CU-197 se ignora fuera de los perfiles de prueba, y así tiene que seguir: crea una cuenta por cada cargo.
Hace falta una salida que se use **una sola vez** y que no quede como puerta.

## La propuesta

Un arranque que corre **una persona, en el servidor**, con la misma imagen de identidad. No es un guion de SQL, no se dispara al
desplegar y no hay ninguna dirección web que lo ejecute.

| Punto | Regla |
| --- | --- |
| Cuántas cuentas | Exactamente dos, de dos personas distintas. Una sola no podría aprobar nada |
| Cargo | `INTERNAL_IDENTITY_ADMIN`: administra usuarios internos, roles y accesos, y no opera ni ve dinero |
| Ficha | Las dos nacen con ficha de personal (nombre, departamento, cargo) |
| Clave | Ninguna. Cada persona recibe su invitación (72 horas, un uso) y define su clave y su autenticador |
| Segundo factor | Autenticador obligatorio. Se niega si el entorno admite el código por correo para el personal |
| Datos de las personas | Se escriben al correrlo, por pantalla. No van en variables, ni en el historial, ni en el repositorio |
| Rastro | Un evento en la bitácora por cada cuenta y uno por el arranque: cuándo, desde qué versión y quién dijo correrlo. Sin correos |

## Cuándo se niega

Se comprueba todo dentro de **una transacción, con un candado**, y si algo falla no queda nada a medias:

1. Ya existe, o **existió alguna vez**, una cuenta de persona con permiso de administrar accesos. Mirar solo las vigentes
   dejaría reabrirlo dando de baja a todos.
2. Ya hay registro de un arranque anterior.
3. Los dos correos son iguales, contando mayúsculas y alias con `+`, o alguno ya tiene cuenta.
4. El correo saliente no está configurado: las invitaciones no llegarían.
5. Falta la política de token de invitación o la de primer autenticador.

## Lo que ya existe y se reutiliza

`UsuariosInternosRepositorio.crear` (cuenta, ficha y cargo juntos), `EmisorDeInvitaciones`, `BitacoraDeCuenta`, y la cuenta de
sistema `SYS-SIEMBRA`, que figura como otorgante, está suspendida y no puede entrar (R-SEG-07 exige un otorgante distinto).
Nuevo: la clase del arranque, sus negativas y el registro de que ya corrió.

## Casos que hay que decidir de antemano

| Caso | Propuesta |
| --- | --- |
| Una invitación vence sin usarse | La otra persona la reenvía desde el backoffice |
| Vencen las dos | Volver a correrlo **solo reenvía** a los mismos dos correos, mientras ninguno haya definido su clave |
| Un correo se escribió mal | Si la otra persona ya entró, lo corrige ella con el alta normal. Si nadie entró, reenviar no sirve: se rehace la base, que todavía está vacía |
| Una de las dos pierde el autenticador | No lo resuelve este arranque. **Primera tarea** de las dos: nombrar a quien lleva `RESPONSABLE_SEGURIDAD` y a una tercera persona que administre accesos |
| Las dos quedan afuera después | No hay atajo. Es una recuperación con acta y dos personas con acceso al servidor, y necesita su propio procedimiento |

## Lo que este control no evita

Quien administra el servidor y la base ya puede escribir en ella. Este arranque no lo impide: evita que haga falta, y deja un
rastro que se puede comparar con el acta. También por eso conviene que lo corran **dos personas presentes**, y que ninguna de
las dos sea la única dueña del servidor.

## Cómo se probará

| Prueba | Tiene que pasar |
| --- | --- |
| Base nueva, rol real de identidad | Dos cuentas con ficha, un cargo cada una, dos invitaciones y tres eventos |
| Dos ejecuciones a la vez | Dos cuentas, no cuatro |
| Segunda ejecución con una persona ya activa | Se niega y no escribe |
| Administrador dado de baja | Se niega igual |
| Cada una de las cinco negativas | Ninguna fila nueva |
| Registro de la ejecución | No contiene correos, nombres ni enlaces |
| Las dos personas entran | Una propone un cargo y la otra lo aprueba, por pantalla |

## Preguntas abiertas

1. **Usuario:** ¿quiénes son las dos primeras personas? (relacionada con D-1 y D-2)
2. **Usuario:** ¿se firma un acta al correrlo y dónde se guarda?
3. **R4:** ¿el registro «ya corrió» va en la bitácora, que no se puede editar, o en una tabla propia? Propongo la bitácora: evita
   una tabla para una sola fila.
4. **R5:** ¿alcanza con el rol de base `svc_identidad` o conviene uno que solo exista durante el arranque? Propongo el primero.

No consulté el texto vigente de ASFI, COSO ni ISO para este documento; no lo presento como cumplimiento de ninguna norma.
