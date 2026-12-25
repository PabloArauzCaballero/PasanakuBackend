> **AVANCE: 9 / 10 — 90,0 %.**

# Reporte — Las alarmas críticas llegan por correo a los superusuarios

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e13-aviso-superusuarios-20261225`
- Peldaño: `TESTED` en los dos servicios y el recorrido local observado; falta un correo real.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1, M6 | Pedir el aviso: a quién, clave repetida, tope en correos, tandas de 50 | `./gradlew :servicios:identidad:integrationTest :servicios:identidad:webTest` | 511 y 245, 0 fallas |
| H1.S1.M2, M5 | Un correo por persona, con cupo propio | `./gradlew :servicios:notificaciones:integrationTest` | 269, 0 fallas |
| H1.S1.M7 | Aviso cuando las alarmas dejan de revisarse | `./gradlew :servicios:identidad:test` | 277, 0 fallas |
| H1.S1.M8 | El rol nuevo no abre pantallas | `yarn turbo run test:front --filter=@aportaya/backoffice` | 1842, 0 fallas |
| H1.S1.M9 | Una alarma reservada de Cumplimiento sale en un correo aparte, sin decir cuál es | `./gradlew :servicios:notificaciones:integrationTest` | 272, 0 fallas |
| H1.S1.M3 | HTTP, Kafka, base y correo a un doble de Gmail | recorrido local | [evidencia](./evidencia/recorrido.txt) |
| H1.S1.M10 | El contrato con Gmail en sus tres niveles, **contra un doble** | `CorreoPorGmailTest`, `CU83CorreoPorGmailTest`, `CU83TopeDeCorreoTest` | 11, 4 y 2, 0 fallas |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M4 | BLOQUEADO (acción sobre TEST) | Desplegar esta rama, la de E6 y #1103 (E12), y pedir la alarma de prueba |

## Evidencia
[recorrido.txt](./evidencia/recorrido.txt). Capturas: ninguna, sin cambio visual.

## No cubierto
Un correo real. El evaluador completo de E6. El productor de `alarmas_sin_revisar`, que está en la rama de E6. Las pruebas de Flutter: no está instalado en este contenedor.

## Desvíos del plan
El tope pasó de pedidos a correos y el cupo es propio, por observación de R4. Se sumó el aviso por evento, a pedido de E6.

## Riesgos residuales
- A un superusuario sin correo comprobado no le llega; queda registrado como suprimido (#1103 lo pide al entrar).
- Seguridad: solo la cuenta de alarmas tiene `ALARMA_EMITIR`; el pedido no admite texto libre y el evento lleva identificadores, no correos. Pruebas: `AvisoASuperusuariosWebTest`.

## Decisiones y ambigüedades
- 40 correos por día para alarmas es sintético. El número se acuerda con E17 y lo confirma quien opera la plataforma.
