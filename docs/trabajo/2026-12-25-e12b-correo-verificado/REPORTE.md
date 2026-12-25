> **AVANCE: 13 / 13 — 100,0 %.**

# Reporte — Que los avisos por correo lleguen (E12 · 2)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h3`, sobre `dev` con #993.
- Peldaño: `VERIFIED` contra un Gmail falso local.

Quien confirmó su correo ahora recibe los avisos de seguridad de su cuenta, también si lo confirmó antes de este cambio. Hace
falta cargar `CONTACTO_LLAVES`; sin ella todo sigue como hoy e identidad lo avisa al arrancar.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1–M3 | Identidad publica una vez el correo confirmado, cifrado; si cambia sin confirmar, publica que ya no hay | `CorreoDeContactoRepositorioTest` | PASS, 3 pruebas con `svc_identidad` |
| H1.S2.M1–M3 | Notificaciones deja un solo canal activo, retira la casilla vieja y respeta a quien pidió no recibir | `CanalCorreoRepositorioTest`, `ConsumidorDeCorreosDeContactoTest` | PASS, 8 pruebas; la base, con `svc_notificaciones` |
| H1.S3.M1 | `CONTACTO_LLAVES` y `CONTACTO_LLAVE_VIGENTE` en el compose y en la guía | `generar_compose.py --coolify` | PASS |
| H1.S3.M2 | Regresión de los dos servicios | `evidencia/pruebas.txt` | PASS, 0 fallos |
| H1.S3.M3 | Recorrido real: 4 avisos pedidos, 4 enviados | `evidencia/recorrido-real.txt` | PASS |
| H1.S3.M5 | Llave con versión y correo atado a la persona | `CifradoDeContactoTest` | PASS, 3 pruebas |
| H1.S3.M6 | Un aviso suprimido antes no sale después, ni si Kafka lo entrega otra vez | `CanalCorreoRepositorioTest` | PASS |
| H1.S3.M7 | Cola de fallos para los 44 oyentes; el CI falla si uno queda sin la suya | `test_listar_topicos.py`, y con un oyente roto a propósito: exit=1 | PASS |
| H1.S3.M4 | Qué pasa si la única persona que aprueba pierde el teléfono | `docs/operacion/ingreso-al-backoffice.md` | Escrito |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Correo real en TEST | TODO | Cargar `CONTACTO_LLAVES` y las credenciales de Gmail en Coolify |

## Evidencia
Saltos: identidad (outbox) → Kafka → notificaciones → Gmail. Duplicado y réplicas en paralelo: en las pruebas. Seguridad: el
correo no aparece en claro en el outbox; un texto cifrado para otra persona se rechaza (`VincularCorreo.descifrar`).
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- Gmail real y TEST. El recorrido con una casilla cambiada: está en pruebas, porque hoy ninguna pantalla cambia el correo.
- Apagar Kafka en medio del recorrido. El reintento es el del outbox, que ya existía.

## Desvíos del plan
- Las pruebas de base se llaman `*RepositorioTest`: con otro nombre el corredor de integración no las toma.

## Riesgos residuales
- Un aviso emitido segundos antes de registrarse el correo se suprime, por ejemplo el de la invitación recién aceptada.
- Al cargar la llave van a salir de golpe los avisos por correo de **todo** el sistema, no solo los de acceso. Mirar la cuota de Gmail.
- En TEST las colas de fallos que faltaban no aparecen solas: hay que correr `despliegue/host/crear-topicos.sh`.

## Decisiones y ambigüedades
- El correo viaja cifrado en el evento, con una llave compartida. Lo aceptó la orquestadora con tres condiciones, cumplidas (ADR-092, punto 8).
- «El aviso de cambio llega a la casilla vieja» queda escrito como obligación de quien haga esa pantalla: hoy no existe.
