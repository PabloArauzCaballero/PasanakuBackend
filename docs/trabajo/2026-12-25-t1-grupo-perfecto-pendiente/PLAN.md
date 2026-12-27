# Plan — «Grupo perfecto» espera a que se cierre el descargo

- Fecha: 2026-12-25 · Repos afectados: este · Predecesor: lectura de los oyentes (condición 167)
- Resultado observable: un grupo que cierra su ciclo con un descargo abierto recibe el logro, o se descarta, apenas se cierra el expediente, sin que nadie reprocese nada.
- Kill-test: cerrar un ciclo con un descargo abierto, cerrarlo después a favor de la persona y que no haya logro.

## Alcance
- IN: el oyente del cierre del ciclo, el pendiente guardado, su revisión cada hora y sus medidores.
- OUT: cómo decide `garantia` un expediente, la devolución del fondo, avisarle al grupo que está pendiente.
- Ambigüedades registradas: ninguna.

## H1 — Nadie pierde el logro por un descargo en curso
**CA:** Dado un ciclo cerrado con un descargo abierto, cuando el expediente se cierra, entonces el logro se otorga una vez o se descarta.
**DoD:** suite de transparencia con rol real y la prueba del esquema sobre una base existente.
**Estado:** HECHO

### H1.S1 — Guardar el pendiente y revisarlo
**CA:** ningún aviso termina en la cola de fallos por un expediente abierto.
**DoD:** `integrationTest --tests '*GrupoPerfecto*'`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Tabla `transparencia.logro_pendiente` | se crea en una base nueva y en una existente | `esquema_sobre_base_existente.sh <dev>` | HECHO |
| H1.S1.M2 | El cierre anota el pendiente en vez de fallar | una fila, el aviso consumido, sin logro | `*GrupoPerfectoAlCerrarseElCiclo*` | HECHO |
| H1.S1.M3 | Revisión cada hora | otorga, descarta o sigue esperando; uno caído no frena a los demás | `*GrupoPerfectoPendiente*` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Otorgar dos veces | devolver el fondo dos veces | el logro es único por grupo y ciclo; probado con dos revisiones a la vez |
| Un expediente que no se cierra nunca | pendiente eterno | medidor con la edad del más viejo |
