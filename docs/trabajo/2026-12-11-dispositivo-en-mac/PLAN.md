# Plan — Filas de dispositivo en el simulador y el emulador de la Mac (D38)

- Fecha: 2026-12-11 · Repos afectados: PasanakuBackend · Predecesor: dec11 lote15 (pruebas `integration_test/telefono`), lotes 16 y 17 (sin KVM en la nube)
- Resultado observable: las pruebas `integration_test/telefono/t*` corren en el simulador iOS o el AVD de la Mac sin una persona delante, y cada fila de dispositivo queda con su veredicto según D38.
- Kill-test: `t04_candado_test.dart` en el simulador queda esperando la confirmación humana hasta vencer.

## Alcance
- IN: confirmación de los pasos manuales por el puente local; correr t04, t05, t09 y las que el simulador o el AVD permitan; actualizar las filas con su veredicto.
- OUT: rostro real, cámara física, iPhone con TestFlight y rendimiento en gama media (D38 los declara fuera del emulador).
- Ambigüedades registradas: ninguna nueva.

## H1 — Filas de dispositivo con veredicto en la Mac
**CA:** Dado el simulador o el AVD, cuando corre cada prueba del lote 15, entonces su fila queda HECHO (PASS, declarando el dispositivo y lo no cubierto) o A MEDIAS con el motivo.
**DoD:** salida de cada corrida en `evidencia/`.
**Estado:** EN CURSO

### H1.S1 — Confirmación sin manos
**CA:** la prueba acepta la confirmación por el puente además del botón.
**DoD:** corrida de t04 en el simulador sin tocar la pantalla.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `pedirManos` consulta `/manos` del puente; el puente sirve y consume la respuesta que deja la persona u operador en `<capturas>/.manos` | una respuesta `listo` en el archivo cierra el diálogo como «Listo»; `no` como «No pude»; sin archivo sigue esperando | `python3 scripts/puente_telefono.py` + `curl /manos` → `listo` una vez y vacío después; `dart analyze integration_test/telefono` sin errores | EN CURSO |
| H1.S2.M1 | t04 candado en el simulador iOS | `FILA|…|PASS` | `evidencia/t04-candado-simulador.txt` | TODO |
| H1.S2.M2 | t05 rendimiento en el simulador o AVD | `FILA|…|PASS` con cuadros medidos | `evidencia/t05-rendimiento.txt` | TODO |
