# Reporte — Quitar a un superusuario pide dos personas (condición 268)

> **AVANCE: 9 / 9 microtareas — 100 %. EN PAUSA: falta la suite completa en verde y las revisiones; ningún hito está cerrado.**

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h32` · Destino: PRODUCCIÓN
- Peldaño de evidencia alcanzado: `TESTED` con pruebas dirigidas.
- En pausa por pedido de la orquestadora (2026-12-26): primero sale lo de TEST. La regla es provisoria hasta que la confirme el usuario.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Tipos `REVOCAR` y `REVISAR` en la base | esquema dos veces sobre f4ba6eaa7 contra base nueva | 0 diferencias |
| H1.S1.M2, M3, M5 | Quitar queda pedido (202) y lo aprueba otra persona; nunca al último que puede entrar; la baja no es un atajo | `CU08QuitarSuperusuarioTest` | PASS |
| H1.S1.M4 | Dos quitas a la vez dejan siempre a uno, con el rol real de la base | `CU08DosQuitasSimultaneasTest` | PASS 5 de 5; sin el candado, falla |
| H1.S1.M6 | Suspender es inmediato y otra persona lo confirma o lo rechaza | `CU08SuspenderSuperusuarioTest` | PASS |
| H2.S1.M1 | ALR-65, su función y su guía | `probar_con_el_rol.py`, `test_avisos.py` | 46 consultas, 0 fallas |
| H3.S1.M1, M2 | El panel, la revisión de accesos y la ficha dicen qué quedó pedido, a quién afecta y si no queda otro superusuario | `ng test` de Sistemas; `visual-quitar-superusuario.e2e.ts` | 361 PASS; 6 PASS, capturas miradas |

## A medias
### Cierre de los tres hitos
- Qué anda: las pruebas dirigidas de la tabla.
- Qué no anda: la primera suite completa de `identidad` y contratos dio fallas, todas de este cambio: el nombre y la lista de ALR-65, la lista de roles nombrados en el código y dos pruebas que encontraban el rol `SUPER_ADMIN` mal creado por las mías. Están corregidas; la repetición no había terminado al escribir esto.
- Qué falta exactamente: `./gradlew spotlessCheck testBarrido contractTest :servicios:identidad:build :servicios:identidad:integrationTest :servicios:auditoria:test`; los 21 pasos de «La boveda y el esquema no divergen»; el visto de R4 y R5; el PR.
- Dónde quedó: en esta rama; compila.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Confirmación de la regla | BLOQUEADO (`DECISION_REQUIRED`) | El usuario |

## Evidencia
- Artifact de capturas: ninguno todavía; se generan con `visual-quitar-superusuario.e2e.ts` (respuestas simuladas, datos sintéticos).

## No cubierto
- Un recorrido con `identidad` real y el backoffice juntos.
- El aviso por correo a la persona afectada con el hecho nuevo `usuario_interno_suspension_revisada`.
- El vencimiento por fecha de un `SUPER_ADMIN`: puede dejar sin ninguno; lo cubre ALR-17.

## Desvíos del plan
- Se borraron dos métodos privados sin uso de `GestionarUsuariosInternos` para no pasar las 300 líneas.

## Riesgos residuales
- **A decidir por R4:** se sumó una línea a `rutas-por-rol.txt` (`SuperusuariosRepositorio`), y esa lista dice que solo puede achicarse. El código nombra a `SUPER_ADMIN` para saber a quién proteger, no para dejar entrar a nadie.
- Con solo dos personas habilitadas, nadie puede revisar una suspensión: hay que designar a una tercera.

## Decisiones y ambigüedades
- Se conserva lo decidido el 2026-11-24: suspender retira los roles y reactivar devuelve la cuenta sin ellos.
- Se puede suspender al último superusuario, con aviso; quitarle el rol, no. A confirmar por el usuario.
