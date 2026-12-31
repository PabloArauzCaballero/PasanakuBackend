# Reporte — el paso del código del alta

> **AVANCE: 4 / 5 — 80,0 %.** La suite completa de la app no quedó en verde: 3 fallas que también se ven con el código de `origin/dev` y 1 sensible a la carga.

- Fecha: 2026-12-31 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-alta-codigo-claro-20261230` (con `origin/dev` unido)
- Peldaño: `TESTED` en Linux amd64 con Flutter 3.44.8. No se probó en un teléfono ni corrió la CI.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | «Revisá tu correo», destino enmascarado, aviso de spam, pregunta y «Ya tengo una cuenta» | `flutter test test/identidad/alta_codigo_correo_test.dart` | en verde |
| H1.S1.M2 | 7 errores (07, 08, 15, 16, sin conexión, 500, 503) al pedir el primer código y al pedir otro | la misma prueba | 14 en verde |
| H1.S1.M3 | 6 goldens del paso del correo regenerados y mirados | `flutter test` de `h10_alta_correo_visual_test` y `h8_alta_oscura_test` | en verde; ningún otro golden falla en la suite |
| H1.S1.M4 | Bloque compacto; las casillas se ven con el teclado | la prueba dirigida, casos 360×640 y 360×740 con teclado de 300 dp | en verde |

## A medias
### H1.S1.M5 — Suite completa de la app en Linux
- Qué anda: 3493 en verde y 4 salteadas en la corrida completa. Una quinta falla era de este cambio (`estructura_del_alta_test` buscaba el título viejo); se corrigió y pasa en una corrida dirigida.
- Qué no anda: `inventario_test` (falta la captura de `/billetera/cobros-por-reclamar`), `contrato_del_retiro_test` y `contrato_completo_test` fallan igual con `lib` y `test` de `origin/dev`. `escaner_del_carnet_test` falló una vez en la suite completa (espera fija de 300 ms) y pasó en las dos corridas dirigidas.
- Qué falta exactamente: que el dueño de cada prueba las corrija en `dev`; no se tocaron.
- Dónde quedó: la suite no se volvió a correr entera después de corregir el título en la prueba.

## Pendiente
ninguna

## Evidencia
```text
suite completa (--dart-define=PAGOS_DE_PRUEBA=true)   +3493 ~4 -5
mis pruebas y goldens del paso, tras la corrección    +28 All tests passed
las 4 ajenas, rama / origin/dev                       +112 -3 / +112 -3
flutter analyze                                       No issues found!
verificar_frontend.py movil                           TODO OK
```

## No cubierto
- Teléfono real, teclado real, lector de pantalla real y la CI.
- Los goldens salen de una imagen reconstruida en la Mac (la anterior ya no estaba); todos los demás goldens coincidieron con ella.

## Desvíos del plan
- La explicación «si ya tenés cuenta no llega un código» pasó bajo las casillas para que la pregunta y la acción sean compactas.

## Riesgos residuales
- A 360 dp y texto al 130 % la pregunta y el botón ocupan dos líneas; no entran en una.
- En los goldens el destino se ve como «•••» porque la prueba no carga un correo.

## Decisiones y ambigüedades
- El bloque queda antes de las casillas: la prueba con teclado pasa así.
- El título no dice que el código se envió; el texto pide buscarlo.
