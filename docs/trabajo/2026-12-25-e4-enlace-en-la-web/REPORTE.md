> **AVANCE: 1 / 1 — 100,0 %.** Falta el CI, con turno de F1.

# Reporte — En el navegador, la app conserva el enlace con el que se abrió

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-marketplace-20261225-h16`, sobre `dev`
- Peldaño de evidencia: **VERIFIED** en Chromium con `lib/main.dart`; en teléfono, solo las pruebas.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El enlace del grupo ya no termina en la portada | `flutter test test/widget/enlace_en_caliente_test.dart` | PASS; sin el arreglo falla |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Evidencia
```text
Chromium, lib/main.dart
Antes:   /g#/g/***  =>  /g  =>  /g#/portada
Después: /g#/g/***  =>  /g#/ingreso?volver=/g/***
Con servicios reales: ingreso con celular y clave  =>  /g#/g/***, la invitación
Errores de consola en 3 aperturas: 0
flutter test (widget, identidad, navegación, unidad): +1337 All tests passed!
```
- Capturas: ninguna; no cambia lo que se ve.

## No cubierto
- Safari y Firefox. Un teléfono real.

## Desvíos del plan
- El primer intento (`53e041318`) dibujaba la apertura sin Navigator. Arreglaba el enlace, pero dejaba un error de foco en la consola de la web al arrancar, siempre. Se retiró; la prueba nueva falla si la apertura vuelve a quedarse sin Navigator.

## Riesgos residuales
Ninguno conocido.

## Decisiones y ambigüedades
- `app.dart` es de E2, avisada antes de subir.
