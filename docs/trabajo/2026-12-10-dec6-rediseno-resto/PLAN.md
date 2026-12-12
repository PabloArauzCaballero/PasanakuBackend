# Plan — dec6 rediseño bancario, filas abiertas H5/H7/H8/H9 (sesión autónoma)

- Fecha: 2026-12-10 · Repos: PasanakuBackend · Rama: claude/dec6-rediseno-resto-20261210 (desde pablo/tren-20261209 + merge de dec5-rediseno) · Predecesor: dec5-rediseno
- Plan de fondo: [2026-10-21-rediseno-bancario/PLAN.md](../2026-10-21-rediseno-bancario/PLAN.md) (estado vivo de cada fila ahí).
- Resultado observable: las filas abiertas de H5, H7, H8 y H9 quedan HECHO con captura mirada, o declaradas abiertas solo por dispositivo/firma de Pablo.
- Kill-test: `python3 .claude/hooks/plan_status.py` no sube o una fila pasa a HECHO sin salida pegada.
- Alcance IN: H5.S3.M1, H7.S1.M1, H8.S1.M4, H8.S2.M2, H8.S2.M3, H8.S3.M1, H8.S3.M2, H9.S1.M1. OUT: dispositivo real (perfil `--profile`, galería en teléfono), backend de otros servicios.
- Ambigüedades / supuestos «a confirmar con Pablo»: H7.S1.M1 (acciones de AP-CU13-01, AP-CU21-04, AP-CU69-04): se toma la opción recomendada sin inventar capacidades (ver fila).

## H1 — Cerrar filas abiertas
**CA:** Dado el plan de fondo, cuando se corre `plan_status.py`, las filas cerradas hoy tienen salida pegada y las demás tienen motivo.
**DoD:** gates a mano, suites de app y diseño en verde, capturas miradas.
**Estado:** A MEDIAS (7/9; H5.S3.M1 exige el iPhone y H9.S1.M1 exige abrir la galería en un teléfono real)

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Entorno Flutter 3.44.8 + pub get + baseline | analyze sin fallos | `flutter analyze` → «No issues found!» | HECHO (`evidencia/h1-m1-analyze.txt`) |
| H1.S1.M2 | H8.S2.M2 peor caso (continuar dec5) | capturas peor-caso + lista | matriz `peorCaso` 342 capturas, 0 excepciones | HECHO |
| H1.S1.M3 | H8.S1.M4 mirar los goldens restantes | lista «visto» | `revision-goldens.md` | HECHO |
| H1.S1.M4 | H8.S3.M1/M2 web y backoffice | consola sin errores | 6 recorridos `exit=0` + 19 e2e passed | HECHO |
| H1.S1.M5 | H8.S2.M3 rúbrica final | puntaje por eje | `revision-final.md` | HECHO |
| H1.S1.M6 | H7.S1.M1 microcopy (decisión autónoma, supuesto a confirmar con Pablo) | 3 errores con pista | `errores_con_pista_test` | HECHO |
| H1.S1.M7 | H5.S3.M1 perfil (doble declarado, real = iPhone) | doble en verde | suite de la app | A MEDIAS (exige dispositivo) · **dec8 lote6 (2026-12-10):** re-evaluada, sin cambio de estado: exige iPhone (perfil); no hay doble válido (regla 65: no se presenta cifra ni captura de sustituto). Queda A MEDIAS con las cuatro respuestas ya escritas arriba. |
| H1.S1.M8 | H9.S1.M1 galería final | galería publicada | artifact privado | A MEDIAS (falta abrirla en un teléfono real) · **dec8 lote6 (2026-12-10):** re-evaluada, sin cambio de estado: exige abrir la galería en un teléfono real; no hay doble válido (regla 65: no se presenta cifra ni captura de sustituto). Queda A MEDIAS con las cuatro respuestas ya escritas arriba. · dec9-lote8 2026-12-10: sin cambio; abrirla en un teléfono real lo hace Pablo; no hay doble válido (regla 65). |
| H1.S1.M9 | Cierre: merge dev, gates, UN PR a dev | gates en verde | `evidencia/gates-antes-del-pr.txt` | HECHO (merge de origin/dev sin conflictos, gates a mano en verde, PR a dev abierto) |
