# Reporte — la suite de la app en verde

> **AVANCE: 3 / 5 — 60,0 %.** Corte intermedio: falta la prueba con carga del escáner y la suite completa.

- Fecha: 2026-12-31 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-app-en-verde-20261231` · Peldaño: `TESTED` (dirigidas, Mac)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Causa: `6b556cc823` (CU-245) agregó la ruta sin inventariarla. Se agregó la entrada | `test_capturas`, solo esa pantalla: 30 capturas sin excepción (no se versionan) | `inventario_test` en verde |
| H1.S1.M2 | Causa: `23f5549ee8` (CU-191) agregó `listarEnviosFallidos`, de Sistemas | `flutter test test/conversaciones/unidad/contrato_completo_test.dart` | en verde |
| H1.S1.M3 | No estaba roto: falló porque la imagen Linux armada a mano no tenía `node` (`ProcessException`) | `flutter test test/contrato/contrato_del_retiro_test.dart` en la Mac, con clientes regenerados | en verde, sin cambios |

Las cuatro juntas: `115 All tests passed`.

## A medias
### H1.S1.M4 — Escáner del carnet
- Qué anda: espera la condición (hoja abierta o resultado) en vez de 300 ms y 50 ms; pasa en la corrida dirigida.
- Qué no anda: nada visto; falta demostrarlo con carga.
- Qué falta exactamente: `flutter test test/widget/escaner_del_carnet_test.dart` 10 veces con la máquina cargada.
- Dónde quedó: subido en esta rama; compila.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M5 | TODO | Correr la suite: `cd apps/movil && flutter test --timeout 60s --dart-define=PAGOS_DE_PRUEBA=true` (los goldens solo valen en Linux). |

## Próximo comando
Antes: `./gradlew generateOpenApiClients --no-parallel && apps/movil/scripts/generar-clientes.sh`. Después, el de H1.S1.M4 y el de H1.S1.M5.

## Evidencia
```text
las 4 dirigidas            +115 All tests passed
capturas de la pantalla    +30 All tests passed
```
## No cubierto
CI, teléfono real.
## Desvíos del plan
ninguno
## Riesgos residuales
ninguno nuevo
## Decisiones y ambigüedades
`listarEnviosFallidos` se clasifica como operación que la app no usa.
