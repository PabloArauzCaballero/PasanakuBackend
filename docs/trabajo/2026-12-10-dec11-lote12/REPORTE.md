> **AVANCE: 9 / 12 filas del lote en HECHO — 75,0 %.** (H3.S1.M4, H12.S1.M2, H14.S1.M4, H14.S1.M5, H16.S1.M2, H6.S3.M4, dec4-backoffice H1.S4.M3, dec2 H1.S1.M4, dec6-corr-h12 H2; abiertas: H14.S1.M1 y sus dos espejos.)

# Reporte — dec11 lote12 (sistema entero levantado)

- Fecha: 2026-12-11 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec11-lote12-20261210`
- Peldaño de evidencia: `VERIFIED` por área (stack real, red y consola revisadas, capturas miradas). Por debajo de `REGRESSION_VERIFIED`: no se corrió la regresión Gradle completa de servicios, solo `testBarrido` y los gates.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H3.S1.M4 | Clientes backoffice (red real), API y móvil (doble) cableados | `playwright -c playwright.real.config.ts recorrido-del-ciclo` | 3 passed (`evidencia/H3.S1.M4-*`) |
| H12.S1.M2 | Saldos retenido/disponible conciliados con el mayor, capturas 3×2 | `recorrido-3x2` + `conciliacion.sql` | 0 desbordes, 0 descuadres |
| H14.S1.M4 | Regresión móvil + capturas del mismo commit | `flutter test -j 1 --dart-define=PAGOS_DE_PRUEBA=true` | 2417 verdes, rc=0 |
| H14.S1.M5 | Entrega simulada en clon limpio | `bash scripts/entrega_simulada.sh todo` | 22/22 PASS |
| H16.S1.M2 | Simulacro de pausa con pagos en marcha | `simulacro_pausa.py` | veredicto PASS |
| H6.S3.M4 y H1.S4.M3 | Tablero de sistemas = API = Prometheus real | `playwright … tablero-sistemas` | 1 passed |
| H1.S1.M4 | 17 servicios + Kong sanos | `docker ps` | todos healthy |
| dec6-corr-h12 H2 | Matriz negativa | `verificar_matriz_negativa.py` | huecos=0 |

## A medias
### H14.S1.M1 — ciclo feliz F01–F21
- Qué anda: ciclo central 18/18 PASS con saldos conciliados (cubre F01, F04, F05, F09, F14, F19).
- Qué no anda: F10–F13 no existen (decisión comercial); F20–F21 dependen de H15 (decisión de negocio, fuera de alcance); F02, F15, F16, F17, F18 no están en el guion.
- Qué falta exactamente: decisión de Pablo sobre F10–F13/H15; añadir los pasos faltantes a `scripts/ciclo_central_recorrido.py`.
- Dónde quedó: rama indicada, compila, guion verde.
### dec3 H2.S1.M2 y dec4-endurecimiento H1.S1.M2 (espejos)
- Siguen abiertos porque su origen H14.S1.M1 sigue abierto; ver arriba.

## Pendiente
Ninguno fuera de lo anterior.

## Evidencia
Ver `evidencia/` (recorrido, conciliación, simulacro, tablero, billetera, flutter, resumen del clon limpio). Datos personales enmascarados por el guion; las capturas PNG quedan locales (ignoradas por git) salvo los maestros de goldens.

## No cubierto
- iPhone/dispositivo físico y la Mac de Pablo. Buzón, S3 (s3mock) y pasarelas son dobles declarados.
- Regresión Gradle completa de servicios; navegadores distintos de Chromium.
- Capturas de la billetera/tablero no versionadas (regla de .gitignore).

## Desvíos del plan
Se corrigieron: guion de entrega (clientes OpenAPI, override con conversaciones/kyc, ruta vencida), test del backoffice de una pantalla retirada, maestros de goldens del retiro (force-add).

## Riesgos residuales
Los maestros de goldens dependen del Linux de CI; `.gitignore` ignora PNG de evidencia y obliga a `add -f`.

## Decisiones y ambigüedades
- Supuesto a confirmar con Pablo: el tablero de sistemas mide el día en curso; la pausa también frena la activación (A3).
