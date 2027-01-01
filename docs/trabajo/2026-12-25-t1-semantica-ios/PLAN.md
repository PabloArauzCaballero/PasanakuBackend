# Plan — La navegación en iOS no depende de cuándo el sistema prende la accesibilidad

- Fecha: 2026-12-25 · Repos afectados: este · Predecesor: ninguno
- Resultado observable: la prueba de navegación en el simulador de iOS deja de fallar al azar con «A SemanticsHandle was active at the end of the test».
- Kill-test: prender la accesibilidad del sistema con la prueba ya empezada; si la prueba falla, esto no está hecho.

## Alcance
- IN: los siete recorridos de Patrol de `apps/movil/integration_test` y su soporte; una prueba que reproduce el momento.
- OUT: reintentos, tiempos, apagar la comprobación, cambiar de versión Patrol o Flutter, las pruebas de teléfono físico (`testWidgets`).
- Ambigüedades registradas: ninguna.

## H1 — El resultado no depende de la suerte
**CA:** Dado un simulador que prende la accesibilidad con la prueba empezada, cuando la prueba termina bien, entonces no falla por una manija que abrió el sistema.
**DoD:** la prueba nueva en verde con el arreglo y en rojo, con el mismo mensaje que en CI, sin él; job de iOS en verde.
**Estado:** A MEDIAS

### H1.S1 — Causa y arreglo
**CA:** la causa está en el código instalado y el arreglo actúa antes de que empiece la primera prueba.
**DoD:** `flutter test test/unidad/semantica_de_los_recorridos_test.dart`.
**Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Demostrar la causa | la prueba sin el arreglo falla con el mensaje de CI | `flutter test …/semantica_de_los_recorridos_test.dart` sin la llamada → rojo | HECHO |
| H1.S1.M2 | Ignorar el aviso del sistema desde la declaración | con el arreglo pasa y una manija de la prueba se sigue contando | el mismo comando → 3 en verde | HECHO |
| H1.S1.M3 | Los siete recorridos usan `recorrido()` | ninguno llama a `patrolTest` directo | la tercera prueba del mismo archivo → verde | HECHO |
| H1.S1.M4 | Verlo en el simulador real | el job de iOS termina en verde | job «Los cinco corredores» / navegación en simulador iOS de CI | HECHO — 2026-12-31: el job «App — navegación en simulador iOS» terminó en verde en dev (c4375022b2, corrida 52971111186, intento 2; 1/1 prueba) ([salida](../2026-12-31-emulador-nube/evidencia/semantica-ios-job.txt)) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Tapar una fuga real de la app | una manija sin cerrar pasaría en silencio | no se toca la comprobación; hay una prueba que la mide |
| Sin macOS en este entorno | el simulador no se ejecuta acá | lo ejecuta CI, con el turno de F1 |
