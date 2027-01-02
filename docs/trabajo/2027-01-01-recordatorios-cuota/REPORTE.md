# Reporte — recordatorios de cuota

> **AVANCE: 5 / 5 — 100 %.**

- Fecha: 2027-01-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-recordatorios-cuota-20270101`
- Peldaño: `VERIFIED_FUNCTIONAL_ONLY` del recordatorio contra la pila real en Actions (no hay superficie visual); el resto de la tabla, solo leído.

## Qué faltaba (no era solo una ruta)

1. `grupos` no publicaba `GET /grupos/{grupoId}/destinatarios-de-avisos`.
2. `aportes` no publicaba `GET /aportes/obligaciones/abiertas-por-vencimiento`.
3. El interruptor de recordatorios estaba fijo en apagado, sin variable.
4. **No hay ninguna escalera cargada** (`notificaciones.programacion_recordatorio`) ni pantalla o ruta que la cargue.
   Con todo encendido, el trabajo termina en `SIN_ESCALERA` y no sale nada.

## Avisos que dependen de `NOTIFICACIONES_CONSULTAS_HABILITADO`

| Aviso | Quién lo manda | Qué pregunta y a quién | ¿Existe la ruta? | Hoy, en `false` | Qué falta |
|---|---|---|---|---|---|
| Cuota por vencer / vencida | trabajo de recordatorios | cuotas a `aportes`, integrantes a `grupos` | sí, desde este cambio | el trabajo no existe | interruptor propio y escalera |
| Reclamo respondido, prorrogado o resuelto | consumidor de reclamos | de quién es, a `cumplimiento` | sí | no hay consumidor: los eventos esperan en el tema | encender |
| Fondo sin saldo, en alerta, cierre frenado | consumidor del fondo | integrantes, a `grupos` | sí, desde este cambio | 6 reintentos y **cola muerta** | encender (solo sale dentro de la app) |
| Umbral de uso cruzado | consumidor de umbral | permiso vigente, a `identidad` | sí | **cola muerta** | encender |
| Cambio de tarifario en preaviso | consumidor de tarifario | titulares, a `nucleo-financiero` | sí | apagado por su propio interruptor | `NOTIFICACIONES_AVISO_DE_TARIFARIO_HABILITADO` y este |
| Campañas al teléfono | trabajo de campañas | permiso comercial, a `identidad` | sí | apagado por su interruptor; si no, esperan | `NOTIFICACIONES_CAMPANAS_HABILITADO` y este |

## Qué cargar en TEST (nombres, nunca valores)

Cuenta de servicio: una cuenta que solo tenga el rol `SERVICIO_NOTIFICACIONES`, con TOTP confirmado y registrada en
Backoffice › Sistemas › Cuentas de servicio. La crea el guion `despliegue/ensayos/aprovisionar_cuentas_servicio_test.sh`
con el argumento `notificaciones`; `--comprobar notificaciones` pide un token de verdad.

| Variable | Para qué |
|---|---|
| `NOTIFICACIONES_SERVICIO_TELEFONO`, `NOTIFICACIONES_SERVICIO_CLAVE`, `NOTIFICACIONES_SERVICIO_TOTP_SEMILLA` | la cuenta |
| `NOTIFICACIONES_CONSULTAS_HABILITADO=true` | preguntar a los dueños (sin las tres de arriba el servicio **no arranca**) |
| `NOTIFICACIONES_RECORDATORIOS_HABILITADO=true` | el trabajo de cuotas (nueva) |

Orden seguro: desplegar `grupos` y `aportes` con las rutas → crear y comprobar la cuenta → cargar las tres variables y
encender las consultas → cargar la escalera → encender los recordatorios.

## La cola muerta y el atraso

- La cola muerta **no se reprocesa sola**: encender no dispara nada de lo que ya está ahí. No reprocesar a mano los avisos
  del fondo viejos; si se hace, quedan solo dentro de la app.
- Los reclamos sí se leen desde el principio del tema al encender (consumidor nuevo). Lo que tenga más de 24 horas
  (`antiguedad-maxima`) queda solo en la app, sin correo ni aviso al teléfono. Aparecen igual en la lista de avisos.
- El trabajo de cuotas solo avisa el escalón **de hoy**: no manda los días pasados.

## Recomendación

Encender las consultas: hoy se están perdiendo avisos del fondo y de umbral en la cola muerta. Encender los recordatorios
solo después de que el dueño decida los días de la escalera.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1–M2 | Las dos rutas, solo para la cuenta de servicio (401/403), con pacto y prueba contra la base | `webTest` e `integrationTest` de las clases del plan | BUILD SUCCESSFUL |
| H1.S1.M3 | Interruptor con variable, apagado por omisión; vueltas en el día | `generar_compose.py --coolify` | compose regenerado |
| H1.S1.M4 | Un aviso por cuota, sin repetir, respeta la preferencia, reintenta con un dueño caído | `guiones/punta_a_punta.sh` (Actions, corrida 53224958283) | PUNTA A PUNTA OK |
| H1.S1.M5 | Tabla de avisos y qué cargar en TEST | este reporte | — |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Días y hora de la escalera | BLOQUEADO (`DECISION_REQUIRED`) | el dueño; después, cargarla (hoy no hay pantalla ni semilla) |
| Encender en TEST | TODO | quien opere TEST |

## Evidencia
`evidencia/punta-a-punta.txt`: salida del ensayo. El flujo temporal de Actions que lo corrió se quitó; el guion queda
en `guiones/` y se corre después de `despliegue/ensayos/ciclo_central_stack.sh`.

## No cubierto
- Envío real al teléfono o por correo (el ensayo llega hasta la cola de envío; no hay proveedor real).
- TEST: no se tocó ningún servidor.
- Los avisos de la tabla distintos del recordatorio: se revisó el código, no se ejercitaron.

## Desvíos del plan
- El `PLAN.md` se escribió después de las dos rutas, no antes.

## Riesgos residuales
- El aviso es **por cuota**, no por persona: quien tiene dos cupos recibe dos.
- Si un dueño está caído todas las vueltas de un día, ese escalón se pierde: no se manda otro día.
- La página de cuotas por vencer no separa por grupo; es solo para la cuenta de servicio.

## Decisiones y ambigüedades
- Vueltas del trabajo cada hora de 8 a 19 (antes una a las 08:15), para reintentar dentro del día. Son horas técnicas:
  confirmar con el dueño.
