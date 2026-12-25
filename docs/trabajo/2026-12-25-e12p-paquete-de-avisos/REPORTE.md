> **AVANCE: 4 / 4 — 100 %.**

# Reporte — Paquete de avisos

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h15`
- Peldaño de evidencia alcanzado: TESTED

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Los cuatro commits revisados están enteros, sin conflictos | `git merge-base --is-ancestor <commit> HEAD` | PASS, los cuatro |
| H1.S1.M2 | Generados al día | `bash scripts/regenerar.sh` | PASS, «Todo al día» |
| H1.S1.M3 | Esquema dos veces desde `dev` `9046448f5` y desde `test` | aplicación y comparación | PASS, diferencia 0 |
| H1.S1.M4 | Diez servicios, suites completas | ver evidencia | PASS, 0 fallos |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
servicio            pruebas fallos errores salteadas
notificaciones          494      0       0         0
nucleo-financiero      1307      0       0         0
aportes                 654      0       0         0
entregas                494      0       0         0
identidad              1031      0       0         0
garantia                451      0       0         0
auditoria               316      0       0         0
transparencia           349      0       0         0
publicidad              547      0       0         0
grupos                  831      0       0         0
```
- Bóveda, criterios, seguridad, matriz negativa, contratos, rol real, carriles y compose: los ocho controles dan 0.
- En SQL solo cambian las semillas 10 y 15. No cambia ninguna tabla.
- Artifact de capturas: ninguno; esta unión no agrega cambios visuales (los de #978 están en su reporte).

## No cubierto
- La app y el backoffice no se volvieron a probar acá: los corre el CI.
- Gmail real, teléfonos reales (no hay credenciales de Firebase ni de Apple) y el servidor de TEST.

## Desvíos del plan
- La primera punta (`4859bad6b`) salió roja en el CI: `SalidasSensiblesBarridoTest` tomó «Correo: {}» de un registro de `CupoDeCorreo`
  por un correo personal. Solo llevaba conteos. Se cambió el texto, no la regla. El barrido de `comun-pruebas` no estaba en la
  corrida local; ahora `./gradlew testBarrido` de todos los módulos da 0 fallos.

## Riesgos residuales
- Un grupo de Kafka sin posición guardada lee hasta 7 días de historia en el primer despliegue.
- Nadie corre todavía el evaluador de alarmas en el servidor (ALR-05).

## Decisiones y ambigüedades
- El orden de despliegue es: este paquete primero, `CONTACTO_LLAVES` después. Al revés, el correo sale sin tope.
