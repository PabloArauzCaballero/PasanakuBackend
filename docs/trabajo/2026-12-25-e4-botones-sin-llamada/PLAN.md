# Plan — Dos pantallas cuyo botón no llamaba al servidor (condiciones 243 y 244)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (app Flutter) · Predecesor: `2026-12-25-e4-cambiar-contrasena`
- Resultado observable: quien contesta «Verificación adicional» deja su declaración registrada en el servidor y ve cómo terminó; quien llega desde el aviso de un ingreso desconocido puede cambiar su contraseña desde ahí.
- Kill-test: contar las filas de `declaracion_pep` de una cuenta sintética antes y después de confirmar.

## Alcance
- IN: `pantalla_verificacion_profunda.dart`, `pantalla_dispositivos.dart`, sus textos, su dominio y sus pruebas.
- OUT: listar y revocar dispositivos, el camino para subir de nivel (no existe en el servidor para la persona), el botón «Subir mi nivel de verificación» de la recarga (pantalla de billetera).
- Ambigüedades: ninguna abierta. Decidido por la orquestadora: mandar solo lo que exige el contrato, sin preguntas nuevas, y no insinuar qué se hará con la respuesta.

## H1 — Las dos pantallas hacen lo que dicen
**CA:** Dado que la persona confirma, cuando el servidor responde, falla o no responde, entonces la pantalla dice lo que pasó. **DoD:** pruebas dirigidas, suite de la app, goldens, accesibilidad y recorrido con servicios reales. **Estado:** HECHO

### H1.S1 — Pantallas
**CA:** ningún botón queda sin efecto. **DoD:** los de abajo. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | «Tus dispositivos» sin casilla y con camino a la contraseña | Cada botón lleva a su destino | `flutter test test/identidad/dispositivos_test.dart` → 3 en verde | HECHO |
| H1.S1.M2 | «Verificación adicional» registra la declaración | Se manda solo lo exigido, una vez, y se dice cómo terminó | `flutter test test/identidad/declarar_cargo_publico_test.dart` → 9 en verde | HECHO |
| H1.S1.M3 | Recorrido con servicios reales | Correcto, servicio caído y respuesta perdida | navegador contra el armado local → `evidencia/recorrido.txt` | HECHO |
| H1.S1.M4 | Regresión de la app | Todo verde | suite, goldens y accesibilidad → `evidencia/recorrido.txt` | HECHO |
| H1.S1.M5 | Correcciones de la revisión: el resultado se ve entero a 360 px después de escribir, sin prometer una revisión, y servidor ocupado aparte | El título del resultado se puede tocar; el 503 `AP-CU04-16` dice que no se guardó | `flutter test test/identidad/declarar_cargo_publico_test.dart test/identidad/cambiar_clave_test.dart` → en verde, y en rojo sin el arreglo | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La operación no lleva clave de idempotencia | Un reintento agrega otra fila igual a la historia | Repetir lo mismo no cambia la calificación; se avisa sin afirmar que quedó |
