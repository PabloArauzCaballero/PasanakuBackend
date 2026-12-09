# Reporte — La prueba de desmontaje de verificar identidad espera por condición

> **AVANCE: 2 / 2 — 100,0 %.**

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: pablo/movil/desmontaje-espera-por-condicion
- Peldaño de evidencia alcanzado: TESTED (prueba dirigida 10/10 y kill-test)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La prueba espera a que el archivo no exista (tope 1 s) en vez de un solo turno | `flutter test test/identidad/verificar_identidad_desmontaje_test.dart` ×10 | PASS 10/10 — `evidencia/H1.S1.M1.txt` |
| H1.S1.M2 | Sin el borrado la prueba falla (la aserción no se debilitó) | mismo test con `eliminarRutaLocal` sin `delete()` | FAIL esperado «Expected: false / Actual: <true>» — `evidencia/H1.S1.M2-kill.txt` |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
- `evidencia/H1.S1.M1.txt` — diez corridas, todas «All tests passed!».
- `evidencia/H1.S1.M2-kill.txt` — kill-test.

## No cubierto
- Las corridas fueron en macOS; el fallo original fue en el runner Linux del check Frontend (PR #806). Se confirma con el CI de este PR.

## Desvíos del plan
- La prueba se corrió en el worktree ya compilado del build de TestFlight (mismo código de la app) porque el worktree de la rama no tenía los clientes generados; el archivo de prueba es idéntico.

## Riesgos residuales
- Si el disco del runner tarda más de 1 s en borrar, la prueba falla con el mismo mensaje: sería un síntoma real y se investigaría, no se subiría el tope a ciegas.

## Decisiones y ambigüedades
- Causa: `eliminarRutaLocal` (`apps/movil/lib/pantallas/identidad/dominio/capturas_del_expediente.dart:38`) corre sin esperar (unawaited) al desmontar; la prueba esperaba un único `Future.delayed(Duration.zero)`, que no alcanza para dos operaciones de E/S reales en un runner lento. Clase: TEST_BUG. Regla 80.3.4: se espera por condición.
