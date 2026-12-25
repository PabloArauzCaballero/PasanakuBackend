---
tags:
  - arquitectura
  - adr
  - observabilidad
titulo: "ADR-090 — Registro propio de errores de la app, el sitio y el backoffice"
estado: propuesta
fecha: 2026-12-25
---

# ADR-090 — Registro propio de errores de los clientes

> **Pendiente de confirmación del usuario** en los puntos marcados.

## Contexto

Un error en la app, el sitio o el backoffice no llega a ningún lado: se conoce cuando alguien reclama. Hace falta saber
qué falla, a cuántas sesiones y desde qué versión, sin que el registro se vuelva una copia de los datos de la gente.

## Decisión

1. **Lo recibe `auditoria`**, bajo `/plataforma`: ya es dueña de despliegues, respaldos e incidentes. No se crea un servicio
   ni se contrata un proveedor.
2. **No se guarda el mensaje del error.** «No se encontró a Ana» es un mensaje válido. Quedan la clase del error, el
   código `AP-…`, la pantalla con los identificadores quitados y los pasos del código. La
   [guía de registro de OWASP](https://cheatsheetseries.owasp.org/cheatsheets/Logging_Cheat_Sheet.html) pide dejar fuera
   tokens, sesiones, datos bancarios y personales; acá no hay campo donde ponerlos.
3. **Se limpia dos veces**, en el cliente y en el servidor. La [Reporting API de W3C](https://www.w3.org/TR/reporting/)
   quita credenciales y fragmento de la dirección y avisa que la ruta también puede filtrar: por eso además se
   reemplaza todo tramo que no sea una palabra.
4. **La ruta es pública.** El error que más importa es el que no deja ingresar. La protegen el contrato cerrado, 8 KB de
   cuerpo, el límite por IP del gateway, topes por sesión y por minuto, y topes de grupos nuevos y de sesiones por grupo.
5. **La sesión es un número al azar** que el cliente inventa en cada arranque. No es la de identidad.
   Lo que sí puede llevar a una persona es la `correlacion` del pedido que falló, a través del registro del servidor. Se
   guarda porque sin ella no se encuentra la causa; vence con el detalle.
6. **El detalle por sesión dura 90 días**; el total del grupo queda. **A confirmar:** el plazo.

## Motivo

`auditoria` ya tiene el permiso, el controlador y la pantalla vecina (Sistemas › Incidentes). Guardar solo campos cerrados
cuesta algo de diagnóstico y evita el problema más caro: tener que buscar datos personales dentro de textos libres.

## Alternativas descartadas

- **Proveedor externo (Sentry, Crashlytics):** manda datos de uso a un tercero y exige una decisión del usuario.
- **Escribirlos en los registros del servidor:** no agrupa, no tiene estado y no se ve desde el backoffice.
- **Guardar el mensaje enmascarado:** ninguna máscara reconoce todos los nombres propios.

## Quién puede dejarlo ciego

Con el límite de 10 por segundo, una sola IP agotaba el total de la réplica y los grupos nuevos de la hora. Ahora Kong
corta a 40 por minuto y 120 por hora por IP, y la pantalla avisa cuántos envíos se descartaron. Una oficina entera detrás
de una misma IP comparte ese tope: se pierden repeticiones, no el error.

## Consecuencias

- Dos fallas distintas de la misma clase, en la misma pantalla y el mismo archivo, quedan en un grupo.
- El código compilado abrevia los nombres: para leer los pasos hay que tener el build de esa versión.
- Alguien puede mandar errores falsos. No puede leer nada, ni pasar los topes, ni borrar.
- Con varias réplicas, los topes en memoria valen por réplica.

## Cómo se verifica

`CU189Test` (Postgres real, rol `svc_auditoria`), `ErrorDeClienteTest` y `ErroresDeClienteWebTest`.
