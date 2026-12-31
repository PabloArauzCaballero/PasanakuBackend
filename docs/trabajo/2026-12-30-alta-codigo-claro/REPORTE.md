# Reporte — el paso del código del alta

> **AVANCE: 2 / 3 — 66,7 %.** Faltan los goldens, que no se regeneran en la Mac.

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-alta-codigo-claro-20261230`
- Peldaño: `TESTED` en la Mac. No se probó en un teléfono ni corrió la CI.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | «Revisá tu correo», destino enmascarado, aviso de spam y bloque «¿Ya tenés cuenta con este correo?» con «Ya tengo una cuenta» | `flutter test test/identidad/alta_codigo_correo_test.dart` | en verde |
| H1.S1.M2 | 7 errores (07, 08, 15, 16, sin conexión, 500, 503) al pedir el primer código y al pedir otro | la misma prueba | 14 en verde |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M3 | TODO | Regenerar en la imagen Linux de goldens: `h10_alta_correo_visual_test` (6) y el paso del correo de `h8_alta_oscura_test`. |

## Qué se encontró sobre los errores
Ninguno quedaba mudo: con el código anterior los 14 casos también mostraban su texto y dejaban reintentar (prueba adaptada a los
textos viejos). Lo que sí estaba mal era el de sin conexión, que hablaba de «lo último que vimos»; ahora dice
«No hay conexión. Revisá tu señal y probá de nuevo.» La falta de aviso que se vio en TEST no es un error oculto: el servidor
responde 202 exista o no la cuenta.

## Evidencia
```text
flutter analyze                                  No issues found!
alta_codigo_correo_test (17) + retomar_solo_correo  26 en verde
pruebas de alta e identidad relacionadas         en verde
h10_alta_correo y h8_alta_oscura                 en rojo en la Mac, con y sin este cambio (goldens hechos en Linux)
```

## No cubierto
- Goldens (ver arriba): mientras no se regeneren, el control de goldens de la CI puede quedar en rojo.
- Teléfono real, lector de pantalla real y la suite completa de la app.

## Desvíos del plan
ninguno

## Riesgos residuales
- El bloque de cuenta empuja las casillas del código: a 360 dp de ancho y texto al 130 % empiezan al borde inferior de la primera pantalla.

## Decisiones y ambigüedades
- El bloque va antes de las casillas porque el pedido era que se vea sin buscarlo. Si se prefiere que las casillas queden primero, es mover el bloque.
- El título no dice que el código se envió; el texto pide buscarlo.
