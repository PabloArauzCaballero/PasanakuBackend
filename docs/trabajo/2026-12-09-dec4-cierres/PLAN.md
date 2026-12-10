# Plan — dec4 cierres: planes chicos abiertos

- Fecha: 2026-12-09 · Repos afectados: este (solo docs/evidencia; código solo si una microtarea lo exige) · Predecesor: dec3-cierres, dec3-cierres-2
- Resultado observable: cada fila abierta de los 7 planes chicos queda HECHO, o con motivo y simulación de tres niveles (regla 65), o dejada a Pablo con la acción exacta.
- Kill-test: `grep` de filas abiertas en los 7 planes sigue igual que al arrancar → no se cerró nada.

## Alcance
- IN: kong-capturas (H1.S3.M5, H6·S1·M10), dec3-cierres (H1.S1.M6-M8), dec3-cierres-2 (H1.S1.M3-M4), deep-link H3·S1·M2, impl3-producto H3·S1·M5, produccion-beta H2·S1·M3, recorridos (H2·S1·M2 sistemas, H2·S4·M1).
- OUT: `2026-09-28-testflight-ios` (iPhone de Pablo); ticket GitHub y reclonado (D20, Pablo); firma D32 (ya hecha); backup/contraer en TEST (acción destructiva compartida); decisión CU-69 y publicidad/CU-93 (Pablo).
- Ambigüedades: ¿frenar CU-69 con tope 0? DECISION_REQUIRED, a Pablo (D31 no lo nombra).

## H1 — Triage y cierre de lo cerrable
**CA:** Dado cada fila abierta, cuando se re-triagea contra `origin/dev`, entonces queda con estado y causa verificados y lo ejercitable en local queda con salida pegada.
**DoD:** PLAN/REPORTE actualizados, gates a mano, un PR a dev.
**Estado:** A MEDIAS (5/5 microtareas de esta sesión HECHO; las filas de origen siguen abiertas por Pablo, ver Re-triage)

### H1.S1 — Filas
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | produccion-beta H2·S1·M3: rechazo vivo con topes 0 y pagos en marcha (stack local) | alta y grupo nuevos rechazados con servicio vivo; datos existentes intactos; asientos de pagos siguen cuadrando | `python3 evidencia/h1s1m1_pausa_viva.py` → evidencia/H1S1M1-parte{A,B}-*.txt | HECHO — AP-CU01-14 y AP-CU20-09 con maximo 0, pago 201→200 mismo pagoId, mayor 17500.00=17500.00, 0 descuadrados. La fila de origen sigue A MEDIAS solo por CU-69 (decisión de Pablo) |
| H1.S1.M2 | recorridos H2·S1·M2 sistemas: API contra doble de Prometheus, 3 niveles | correcto / límite / inválido + autorización negativa | `python3 evidencia/h1s1m2_sistemas.py` → evidencia/H1S1M2-sistemas-doble-prometheus.txt | HECHO contra DOBLE (la fila de origen sigue A MEDIAS: Prometheus+Collector reales y capturas de pantalla sin hacer) |
| H1.S1.M3 | impl3 H3·S1·M5: `CesionRepositorio` ya retirado + simulacro del contract en 3 niveles | sin referencias Java; contract aborta con filas y dropea sin ellas | `grep -rn CesionRepositorio servicios` vacío + evidencia/H1S1M3-contraer-simulacro.txt | HECHO contra DOBLE (conteo y DROP en TEST = Pablo, acción destructiva compartida) |
| H1.S1.M4 | kong H6·S1·M10: buscar trace nuevo de CI | traza nueva o sin cambio | `gh api` runs | HECHO — sin trace nuevo: los 2 últimos fallos de CI en dev no son `invitacion.e2e` (integrationTest CU10ConsultaConcurrenciaTest; bootJar+docker). Fila de origen sigue A MEDIAS |
| H1.S1.M5 | Filas de Pablo: deep-link M2, kong M5, cierres M6-M8, cierres-2 M3-M4: re-triage escrito | estado actual declarado | lectura | HECHO — ver «Re-triage» abajo |

## Re-triage de lo que exige a Pablo (sin cambio de código)
| Fila | Estado | Qué lo destraba |
|---|---|---|
| deep-link H3·S1·M2 | A MEDIAS | Pablo abre el enlace con la app en segundo plano 5/5 en el iPhone con TestFlight (pasos en el REPORTE de ese trabajo). No simulable: la verificación ES el dispositivo real |
| kong H1·S3·M5 | A MEDIAS | Pablo abre el ticket en support.github.com y reclona las 4 máquinas (D20); no hay API |
| kong H6·S1·M10 | A MEDIAS | Un trace de CI nuevo de `invitacion.e2e.ts:71`; hoy no existe |
| dec3-cierres H1·S1·M6 (organizador) | A MEDIAS | backup restaurado + decisión de publicidad y CU-93 (Pablo) |
| dec3-cierres H1·S1·M7 (beta H2·S1·M3) | A MEDIAS | solo CU-69 (decisión de Pablo); el rechazo vivo ya está (H1.S1.M1) |
| dec3-cierres H1·S1·M8 (kong M10) | A MEDIAS | igual que kong H6·S1·M10 |
| dec3-cierres-2 H1·S1·M3 / M4 | A MEDIAS | dependen de las filas anteriores y de TEST/backup |
| recorridos H2·S4·M1 | A MEDIAS | 60 filas de otros planes; muestreo previo: Flutter SDK/teléfono/AVD, credencial de Pablo en TEST, decisiones B1/B8/B11/B32 y tabla Atlas→Pasanaku. No revisadas una por una en esta sesión |
