# Reporte — el reenvío del código de correo y lo que encontró la revisión de #1313

> **AVANCE: 5 / 5 — 100 %.**

- Fecha: 2027-01-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-correo-reenvio-20270102`
- Peldaño: `TESTED` (pruebas de la app en Actions; la regresión es la CI del PR).

## Completado
| ID | Qué se logró | Prueba |
|---|---|---|
| M1 | «Usar otro correo» se apaga con un pedido en camino y una respuesta vieja se ignora | dos pruebas, cada una en rojo sin su arreglo |
| M2 | El reenvío dice «Enviando código…»; «Comprobando código…» solo al confirmar | prueba en rojo sin el arreglo |
| M3 | La clave de idempotencia va atada al correo, y una respuesta vieja no cierra un intento nuevo | prueba en rojo sin el arreglo |
| M4 | La guía de WhatsApp y ADR-100 dejan la condición sin decir con cuánto se agota | `git grep` |
| M5 | Análisis del tope diario (abajo) | lectura |

**M3, lo que responde identidad:** con la misma clave y otro correo, el segundo pedido espera el candado por cuenta
(`CorreoDelPerfil.java:113`) y responde `AP-CU01-07` (`VerificacionCorreoRepositorio.java:88-89`). La app sí podía
reutilizar la clave: la conservaba al quedarse sin respuesta y no la ataba al correo.

**M5, tope diario de pedidos de código** (`CorreoDelPerfil.java:114`): solo cuentan los pedidos con la contraseña
correcta (`:95`). Opción a decidir: reiniciar el cupo propio al cambiar la contraseña, con un techo diario que no se
reinicie. El techo hace falta porque los demás topes no cubren ese reinicio: los códigos del perfil comparten el cupo
del alta (`VerificacionCorreoRepositorio.java:114`). No se cambió el código.

## A medias
ninguna.

## Pendiente
| Qué | Estado |
|---|---|
| Decidir el reinicio del tope diario, con su techo | sin decidir |

## Evidencia
[evidencia/actions.txt](./evidencia/actions.txt)

## No cubierto
- Sin teléfono ni identidad real: las pruebas van contra un doble de la API.
- El texto «Enviando código…» durante un reenvío no tiene captura propia.

## Desvíos del plan
- Las ayudas de la prueba pasaron a `pantalla_del_correo.dart` para no superar las 200 líneas.

## Riesgos residuales
- Con un reenvío en camino, un código completado no se envía y los casilleros quedan llenos (ya pasaba).
- El texto anterior de la guía y de ADR-100 sigue en el historial público de git.

## Decisiones y ambigüedades
- También se corrigió la frase de ADR-100, que decía lo mismo que la guía.
