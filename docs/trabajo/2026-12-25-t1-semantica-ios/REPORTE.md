# Reporte — La navegación en iOS no depende de cuándo el sistema prende la accesibilidad

> **AVANCE: 3 / 4 — 75 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h16`
- Peldaño de evidencia alcanzado: `TESTED`. Falta el simulador real, que corre en CI.

## La causa
Corrida 51796627232, job 160153298241. La pantalla y los cuatro textos se vieron; falló el cierre. En las versiones instaladas
(Flutter 3.44.8, Patrol 3.20.0) el orden es:

1. `testWidgets` anota cuántas manijas de semántica hay abiertas (`flutter_test/lib/src/widget_tester.dart:179`).
2. Dibuja un árbol en blanco y **espera un cuadro real** (`flutter_test/lib/src/binding.dart:1940-1941`).
3. Entra al cuerpo de la prueba. Recién ahí Patrol anula el aviso «el sistema prendió la accesibilidad»
   (`patrol/lib/src/common.dart:115-121`, por su defecto #1474).
4. Al final compara: más manijas que en el paso 1 es una falla (`widget_tester.dart:1068-1083`).

Si iOS prende la accesibilidad entre 1 y 3, Flutter abre una manija propia (`flutter/lib/src/semantics/binding.dart:146-149`) que
nadie de la prueba puede cerrar. Ni la app, ni Patrol, ni los recorridos abren manijas: en el framework sólo lo hacen ese aviso y el
depurador de semántica, que no se usa. Que las mismas pruebas pasaran en otras tres ramas es lo que se espera de una carrera de
milisegundos.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Reproducido con el mismo mensaje de CI | `flutter test test/unidad/semantica_de_los_recorridos_test.dart` sin el arreglo | FAIL, como se esperaba |
| H1.S1.M2 | El aviso se ignora desde antes de la primera prueba; las manijas propias se siguen contando | el mismo, con el arreglo | PASS, 3/3 |
| H1.S1.M3 | Los siete recorridos usan `recorrido()`, y una prueba lo exige | el mismo | PASS |

## A medias
### H1.S1.M4 — Verlo en el simulador real
- Qué anda: la reproducción y el arreglo en `flutter test`.
- Qué no anda: nada conocido; no se ejecutó en iOS.
- Qué falta exactamente: el job de iOS de CI en verde sobre esta rama. Uno solo no demuestra que la carrera desapareció; la
  demostración es la prueba que fuerza el momento.
- Dónde quedó: rama `claude/t1-permisos-reales-20261225-h16`.

## Pendiente
ninguna

## Evidencia
Sin el arreglo:
```text
A SemanticsHandle was active at the end of the test.
All SemanticsHandle instances must be disposed by calling dispose() on the SemanticsHandle.
#0      WidgetTester._verifySemanticsHandlesWereDisposed (package:flutter_test/src/widget_tester.dart:1074:7)
#1      WidgetTester._endOfTestVerifications (package:flutter_test/src/widget_tester.dart:1063:5)
00:00 +0 -1: la prueba termina sin manijas abiertas (variant: el sistema la prende con la prueba empezada) [E]
00:00 +2 -1: Some tests failed.
```
Con el arreglo:
```text
00:00 +0: la prueba termina sin manijas abiertas (variant: el sistema la prende con la prueba empezada)
00:00 +1: una manija que abre la prueba se sigue contando
00:00 +2: ningún recorrido llama a patrolTest directo: usa recorrido()
00:00 +3: All tests passed!
```
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- El simulador de iOS (ver A medias) y Android.
- Las pruebas de teléfono físico que usan `testWidgets` directo: tienen la misma ventana y no corren en CI.
- Los siete recorridos no se compilaron acá: faltan archivos generados en este árbol. El analizador no marca errores en ellos.

## Desvíos del plan
ninguno

## Riesgos residuales
Si Patrol cambia cómo anula el aviso, esta línea puede sobrar; no molesta.

## Decisiones y ambigüedades
Se ignora el aviso y no se cierra la manija al final: la manija es privada de Flutter y cerrarla a mano rompería su contador.
