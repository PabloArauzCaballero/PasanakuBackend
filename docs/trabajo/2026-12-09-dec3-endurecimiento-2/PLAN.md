# Plan — Endurecimiento: cierre de filas abiertas (sesión dec3-endurecimiento-2)

- Fecha: 2026-12-09 · Repos afectados: PasanakuBackend · Predecesor: `2026-10-08-endurecimiento-integral` y planes de octubre de backoffice/tableros
- Resultado observable: cada fila abierta queda HECHO con salida literal, o BLOQUEADO/DESCARTADO con motivo y simulación de tres niveles (regla 65) en el plan de origen.
- Kill-test: `python3 .claude/hooks/plan_status.py --path <plan origen>` no baja el conteo de HECHO.

## Alcance
- IN: filas listadas en el encargo (endurecimiento H3.S1.M4, H12.S1.M2, H12.S1.M4, H14.S1.M1/M4/M5, H16.S1.M2, H17.S7.M3, H17.S9.M4/M5/M7; backoffice-correccion-y-atlas; tableros-por-rol; backoffice-carril-a H7.S5.M2; acceso-por-correo H5.S1.M1; backoffice-como-atlas H7.S1.M3).
- OUT: H15.S1.M1–M5, H16.S1.M3, H16.S1.M4 (de Pablo); firma D32, iPhone, jurídico, proveedores, capital.
- Ambigüedades: ninguna nueva.

## H1 — Filas Flutter (sin servidores)
**CA:** Dado Flutter 3.44.8 en Linux, cuando se resuelve el lock y corren las pruebas, entonces el lock no cambia, los goldens pasan y los botones de la billetera caben a 360 px / 130 %.
**DoD:** salidas en `evidencia/`. **Estado:** TODO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | H17.S9.M4: `flutter pub get` sin diff del lock | git diff vacío | `flutter pub get` + `git diff --stat packages/diseno_flutter/pubspec.lock` | HECHO |
| H1.S1.M2 | H17.S9.M5: goldens Linux pasan | 0 fallos | `yarn workspace … test:goldens` | HECHO |
| H1.S1.M3 | H17.S9.M7: prueba de billetera | 6/6 | `flutter test h17_billetera_acciones_test` | HECHO |

## H2 — Filas contra el stack local
**Estado:** A MEDIAS (ver REPORTE). Se levantó Postgres 5433 + Kafka + 8 servicios y la reproducción de `tableros.real.ts` pasó 2/2; `mesa-de-entrega` y `roles-y-cuentas` fallaron por falta de cuentas de servicio del ensayo (ENVIRONMENT).

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | H7.S5.M2: inventario exhaustivo de lecturas sin rastro | tabla de 30 filas con helper a reutilizar | `evidencia/H7.S5.M2-inventario-sin-rastro.md` | HECHO |
| H2.S1.M2 | Resto de las filas del encargo (H3.S1.M4, H12, H14, H16.S1.M2, H17.S7.M3, planes de octubre) | cada una HECHO o con simulación 65 | corrida contra el stack local | A MEDIAS — dec11 lote12: de las filas de origen cerraron H3.S1.M4, H12.S1.M2, H14.S1.M4, H14.S1.M5 y H16.S1.M2 (HECHO con evidencia en `docs/trabajo/2026-12-10-dec11-lote12/evidencia/`); sigue abierta H14.S1.M1 (F10–F13 y F20–F21 dependen de decisiones de negocio) y las filas H12.S1.M4, H6.S1.M3, H6.S2.M3 y H17.S7.M3 pertenecen a otras sesiones. Se cierra cuando cierren sus orígenes. |
