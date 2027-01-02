> **AVANCE: 9/10 — 90,0 %.**

# Reporte — cierre de la admisión humana

- Fecha: 2027-01-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-admision-cierre-20270102`
- Peldaño: `TESTED`; la pantalla de la recarga en revisión, `VERIFIED` en emulador contra la pila.

## Completado
| ID | Qué se logró | Comprobación | Resultado |
|---|---|---|---|
| M1 | Prueba web con `true` y `false`, y lectura de los campos presentes y ausentes | Actions 53305820674 | verde; sin `setLoResuelveElEquipo` da rojo |
| M2 | Si decide quien organiza, una propuesta no le quita los botones | widget | verde |
| M3 | `grupos` 4.4.0 manda `propuestaEsTuya`; la ajena dice «Ya hay una recomendación enviada» | `CU68PropuestaEnLaColaTest`, widget | verde |
| M4 | La clave va con lo recomendado y la lista se relee si falla | `recomendar_reintento_test` | verde |
| M5–M8 | Historial, goldens, reporte de la matriz y propuesta de CU04 | ver cada archivo | hechos |
| M9 | «Recibimos tu pago, lo estamos revisando» con Bs 50 y sin QR | Actions 53304381364, `e07` | `FILA|emulador/recarga-en-revision|PASS` |

## A medias
### H1.S1.M10 — PR a `dev`
- Qué anda: PR en borrador. Qué no anda: nada conocido. Qué falta: que termine la CI del PR. Dónde quedó: el PR.

## Pendiente
Ninguna.

## Evidencia
```text
53304381364 (emulador): camara y grupo en verde; pago y tienda en rojo
  e01_pagar_qr_leido_test: flutter drive salió con 124   (FILA ... PASS, «All tests passed!»)
  e04_tienda_test: flutter drive salió con 124           (FILA ... PASS, «All tests passed!»)
  e07_recarga_en_revision_test: flutter drive salió con 0
```
El 124 es el tope de 8 minutos: la prueba terminó y `flutter drive` no salió (lo documenta `correr.sh`). No reintenté.

## No cubierto
- En la recarga, el cobro sin acreditar se escribe a mano en la base desechable (DOBLE declarado).
- La tarjeta de recomendación no se vio por pantalla contra la pila: goldens y pruebas de widget.

## Desvíos del plan
Dos subidas sin `[skip ci]` en la cabeza: el flujo temporal de esta rama corre al subir y `[skip ci]` lo salteaba.

## Riesgos residuales
Una app 4.3.0 sigue diciendo «Recomendaste…» ante una recomendación ajena hasta actualizarse.

## Decisiones y ambigüedades
La lista se relee ante cualquier fallo, también en la decisión directa. El motivo de la recomendación no cambió.
