# Plan — dec7 atlas premium: filas abiertas de alta-atlas-sesion-premium

- Fecha: 2026-12-10 · Repos afectados: este (solo docs/evidencia; el código viene del merge) · Predecesor: `2026-12-10-dec5-atlas`, `2026-12-10-dec6-atlas`
- Resultado observable: las filas abiertas de `2026-10-11-alta-atlas-sesion-premium` quedan cerradas o reclasificadas con causa y evidencia nueva sobre la base mergeada (tren2 + dec6).
- Kill-test: `plan_status.py --path …alta-atlas-sesion-premium/PLAN.md` debe listar solo filas que exijan dispositivo.

## Alcance
- IN: revalidar en Linux/Flutter 3.44.8 lo cerrado por dec3/dec5/dec6 tras el merge; gates de la casa; estado de las 4 filas abiertas.
- OUT: teléfono/AVD/iPhone, TEST y producción, parámetros financieros.
- Ambigüedades registradas: ninguna D1–D32 aplica. Supuesto **a confirmar con Pablo**: el runner canónico de goldens es Linux + Flutter 3.44.8 (cierra la DECISION_REQUIRED de dec3; alternativa descartada: macOS, que ya tiene el workflow `goldens-macos.yml` como contraste).

## H1 — Revalidar y cerrar lo cerrable
**CA:** Dado el plan premium, cuando se corre lo ejecutable sobre la rama mergeada, entonces cada fila abierta tiene causa demostrada y lo cerrado sigue en verde.
**DoD:** salidas en `evidencia/`; gates en verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Merge de `dec6-atlas` sobre `tren2`; 3 conflictos resueltos (se conserva la partición de `organismos_crear_grupo` de tren2; se quitan `paso_resumen_del_grupo`/`pie_de_crear_grupo` huérfanos) | merge sin marcas; `flutter analyze` limpio | `flutter analyze --no-pub` → «No issues found» | HECHO |
| H1.S1.M2 | Entorno: Flutter 3.44.8, clientes Dart (`generateOpenApiClients` + build_runner), tokens | `flutter --version` = 3.44.8 | salida | HECHO |
| H1.S1.M3 | H10.S1.M6/M7 y H8.S4.M4/H10.S3.M1: goldens y detalle de grupo en Linux | app 440/440, diseño 522/522; capturas del detalle miradas | `evidencia/app-goldens-linux-3.44.8.txt`, `diseno-flutter-linux-3.44.8.txt` | HECHO |
| H1.S1.M4 | Regresión móvil tras el merge | `flutter test` de unidad/widget/contrato/identidad/pasanaku/billetera/navegación/alianzas | 1555/1555 · `evidencia/app-regresion-movil.txt` | HECHO |
| H1.S1.M5 | Gates: `verificar_criterios`, `verificar_matriz_negativa`, `catalogo_de_datos --escribir`, generadores, `spotlessApply`, `testBarrido` | exit 0 y sin diff | ver REPORTE | HECHO |
| H1.S1.M6 | H6.S2.M3, H6.S3.M8, H10.S2.M2, H10.S2.M4 | cuatro filas con dispositivo físico | `plan_status.py` | A MEDIAS — dispositivo (regla 65: dobles de dec5/dec6 ya cubren el contrato; no hay otro doble válido) · 2026-12-10 (dec8 lote2): sin cambio — las cuatro filas exigen dispositivo físico (teléfono/AVD/iPhone), supuesto permitido por la tanda; el doble ya cubre el contrato (dec5/dec6) |
