# Reporte — la suite de la app en verde

> **AVANCE: 5 / 5 — 100 %.** La suite completa quedó en verde en Linux el 2027-01-01 (3532 en verde, 4 salteadas).

> H1.S1.M5: ver [la evidencia](../2027-01-01-pantalla-cobranza/evidencia/suite-app.txt). Las secciones de evidencia de abajo son del cierre anterior.

- Fecha: 2026-12-31 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-app-en-verde-20261231` · Peldaño: `TESTED` (dirigidas, Mac)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Causa: `6b556cc823` (CU-245) agregó la ruta sin inventariarla. Se agregó la entrada | `test_capturas`, solo esa pantalla: 30 capturas sin excepción (no se versionan) | `inventario_test` en verde |
| H1.S1.M2 | Causa: `23f5549ee8` (CU-191) agregó `listarEnviosFallidos`, de Sistemas | `flutter test test/conversaciones/unidad/contrato_completo_test.dart` | en verde |
| H1.S1.M3 | No estaba roto: falló porque la imagen Linux armada a mano no tenía `node` (`ProcessException`) | `flutter test test/contrato/contrato_del_retiro_test.dart` en la Mac, con clientes regenerados | en verde, sin cambios |

Las cuatro juntas: `115 All tests passed`.

| H1.S1.M4 | Causa: el escáner esperaba 300 ms fijos (desde `80a447bf76`). Ahora espera la hoja o el resultado | 10 vueltas con 20 procesos ocupando CPU (carga 50) | 0 fallas; la versión anterior tampoco falló en esas vueltas |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
las 4 dirigidas            +115 All tests passed
capturas de la pantalla    +30 All tests passed
suite en la Mac sin goldens +2922 ~4 -17 (las 17: "Pixel test failed")
format / analyze / verificar_frontend   en verde
```
## No cubierto
CI, teléfono real, `test/goldens` en esta rama (no cambia ninguna pantalla). La intermitencia del escáner no se reprodujo en las vueltas con carga: la vista fue una vez en Linux.
## Desvíos del plan
ninguno
## Riesgos residuales
ninguno nuevo
## Decisiones y ambigüedades
`listarEnviosFallidos` se clasifica como operación que la app no usa.
