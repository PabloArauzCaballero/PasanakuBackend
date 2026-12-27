# Reporte — Sexta corrida del tramo 2 de TEST

> **AVANCE: 8 / 10 — 80 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h27` (#1173)
- Peldaño de evidencia alcanzado: `TESTED` para lo dirigido; la regresión completa la da el CI de este commit.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 a M3 | Un merge por cambio y lo generado al día | `bash scripts/regenerar.sh` | La segunda corrida no cambia nada |
| H1.S2.M1 | Bóveda y controles | trabajo `boveda` de `ci.yml` | 21 pasos en 0 |
| H1.S2.M2 | Base, semillas y permisos | trabajo `base` de `ci.yml` | 5 pasos en 0 |
| H1.S2.M3 | Esquema dos veces sobre `dev` y `test` | `pg_dump` comparado con una base nueva | Diferencia 0 |
| H1.S2.M5 | Web, portal y backoffice | `yarn lint`, `typecheck`, `test:front`, `test:a11y`, builds | 0 en cada uno |
| H1.S2.M7 | Dos rojos que solo aparecían al unir | `:plataforma:comun-pruebas:contractTest` | PASS |

## A medias
### H1.S2.M4 — Java
- Qué anda: formato, controles propios, plataforma y contratos en verde; `PasarelaConfiguracionTest` y `CU153DosReplicasTest`, que habían vencido por tiempo con la máquina cargada, pasan solos.
- Qué no anda: nada en rojo.
- Qué falta exactamente: terminar identidad, grupos y notificaciones completas sobre esta punta.
- Dónde quedó: compila; corre en paralelo al CI.

### H1.S2.M6 — App
- Qué anda: 2.889 pruebas en verde antes de sumar #1163. Con #1163 fallaban 24 imágenes del segundo paso, porque cambió el texto; se regeneraron y se miraron.
- Qué no anda: nada en rojo.
- Qué falta exactamente: la corrida completa sobre esta punta.
- Dónde quedó: compila; corre en paralelo al CI.

## Pendiente
ninguna

## Evidencia
```text
$ python3 pasos.py    # los pasos del trabajo «La boveda y el esquema no divergen», tal como están en ci.yml
rojos 0
$ esquema dos veces
base origin/dev: 0 0 | esta rama dos veces: 0 0 0 0 | nueva: 0 0 | diferencia: 0
base origin/test: 0 0 | esta rama dos veces: 0 0 0 0 | nueva: 0 0 | diferencia: 0
$ ./gradlew :plataforma:comun-pruebas:contractTest
antes:   AvisoDeAlarmas.RESERVADA usa ALR-00, que no tiene regla ni procedimiento
después: BUILD SUCCESSFUL
```
- Artifact de capturas: ninguno propio; las imágenes de referencia cambiadas son las del segundo paso del ingreso.

## No cubierto
- Los servicios juntos, Kafka entre ellos y el simulador de iOS: los ejercita el CI o TEST.

## Desvíos del plan
- #1163 salió y volvió con su corrección aprobada.
- Se agregó `docs/operacion/alarmas/ALR-00-reservada.md`: la señal de la condición 173 no tenía procedimiento y el control de #1142 lo exige.

## Riesgos residuales
- La casilla de correo queda en 490 de 500 por día (180 de notificaciones y 310 de identidad): lo que se mande a mano desde ella puede cortarla.

## Decisiones y ambigüedades
- Topes de correo de E17 (180/80), con los 40 de alarmas de la condición 173 adentro; confirmado con E17.
