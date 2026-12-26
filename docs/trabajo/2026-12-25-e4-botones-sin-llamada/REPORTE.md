# Reporte — Dos pantallas cuyo botón no llamaba al servidor (condiciones 243 y 244)

> **AVANCE: 5 / 5 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-marketplace-20261225-h18`
- Peldaño de evidencia alcanzado: `REGRESSION_VERIFIED` en la app. CI no corrió: los commits llevan `[skip ci]`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | «Tus dispositivos» ya no ofrece una casilla que no se guardaba: lleva a cambiar la contraseña, que cierra las demás sesiones | `flutter test test/identidad/dispositivos_test.dart` | PASS, `evidencia/recorrido.txt` |
| H1.S1.M2 | «Verificación adicional» registra la declaración en el servidor y dice si quedó, si fue rechazada o si no se sabe | `flutter test test/identidad/declarar_cargo_publico_test.dart` | PASS, `evidencia/recorrido.txt` |
| H1.S1.M3 | Correcto, servicio caído y respuesta perdida con los servicios reales | navegador contra el armado local | PASS, `evidencia/recorrido.txt` |
| H1.S1.M4 | Regresión de la app | suite, goldens, accesibilidad | PASS: 2.918, 510 y 32 |
| H1.S1.M5 | Revisión de R2 (P2) y R5 (P3): el resultado se ve entero a 360 px también después de escribir, en esta pantalla y en «Cambiar contraseña»; no se promete que alguien revisa la respuesta; servidor ocupado dice que no se guardó; mientras se guarda no se corrige; la respuesta del servidor no se interpreta | las dos suites dirigidas | PASS; las pruebas de 360 px fallan sin el arreglo |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Listar y revocar dispositivos | fuera de alcance | Una operación de identidad |
| Camino propio para subir de nivel y leer la declaración vigente | fuera de alcance | Operaciones de cumplimiento |

## Seguridad y datos
- Amenaza: que la respuesta aparezca en registros o avisos, o que alguien declare por otra persona.
- Control: la app guarda solo que se respondió, nunca qué; el registro de diagnóstico omite la ruta y no escribe el cuerpo. El id sale del token y el servidor responde 404 a lo ajeno (ya probado en `cumplimiento`).
- Lo que el servidor deduce (riesgo, diligencia) no llega a la pantalla: hay una prueba.
- Riesgo residual: sin lectura de la declaración vigente, al reabrir la app se puede volver a declarar.

## Evidencia
Ver [`evidencia/recorrido.txt`](./evidencia/recorrido.txt). Capturas miradas en 390 px claro y oscuro, y 1280 px oscuro; ninguna se versiona.

## No cubierto
- Lector de pantalla real y teléfono físico: se probó en navegador.
- 768 px y letra al 200 % de los estados nuevos: solo la vista inicial, en la suite de capturas existente.

## Desvíos del plan
ninguno

## Riesgos residuales
- Un reintento agrega otra declaración igual: la historia queda con dos filas y la misma calificación.

## Decisiones y ambigüedades
- El campo único «cargo e institución» pasó a dos campos porque el contrato los pide por separado. No se agregó el tipo de cargo: el contrato lo deja opcional.
- Una declaración posterior de «No» se registra, y el servidor no baja por eso la calificación: la pantalla no promete nada al respecto.
