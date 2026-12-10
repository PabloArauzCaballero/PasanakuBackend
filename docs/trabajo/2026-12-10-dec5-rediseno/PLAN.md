# Plan — dec5 rediseño bancario (sesión autónoma)

- Fecha: 2026-12-10 · Repos: PasanakuBackend · Predecesor: dec3-a/b2/c, dec4
- Plan de fondo: [2026-10-21-rediseno-bancario/PLAN.md](../2026-10-21-rediseno-bancario/PLAN.md) (estado vivo de cada fila en ese archivo).
- Resultado observable: las filas abiertas del rediseño que se pueden cerrar en Linux quedan HECHO con captura mirada; las que dependen de una decisión de Pablo, de un dispositivo o de otro servicio quedan declaradas con su motivo y, si hay contrato nombrable, simuladas en tres niveles (regla 65).
- Kill-test: `python .claude/hooks/plan_status.py` no sube, o una fila pasa a HECHO sin salida pegada.
- Alcance IN: H6.S2.M3/M7/M8, H8.S1.M4, H8.S2.M2/M3, H8.S3.M1/M2, H9.S1.M1 y revisión de las demás filas abiertas. OUT: dispositivo real, Mac, backend de otros servicios, decisiones de negocio.
- Ambigüedades: las filas de decisión (H6.S3.M3/M4, H7.S1.M1, H6.S4.M3) siguen en `DECISION_REQUIRED` con a quién confirmar (Pablo).

## H1 — Cerrar filas abiertas del rediseño

### H1.S1 — Filas implementables en Linux
**CA:** Dado el plan de fondo, cuando se corre `plan_status.py`, entonces las filas cerradas hoy tienen salida pegada y las otras tienen motivo.
**DoD:** gates a mano + suite de la app y diseño en verde + capturas miradas.
**Estado:** EN CURSO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Entorno: Flutter 3.44.8 en Linux + baseline `flutter analyze` | analyze sin fallos | `flutter analyze` | HECHO |
| H1.S1.M2 | H6.S2.M7 revelado animado del sorteo | con reducir movimiento no anima; prueba 3 niveles | `flutter test` dirigido | HECHO |
| H1.S1.M3 | H6.S2.M8 capturas del traspaso y comparación | capturas 3 vp × 2 temas miradas (el «antes» no se puede regenerar: contratos vacíos en el árbol viejo) | script de capturas | HECHO (dec6 hizo la comparación lado a lado y las capturas; dec7 re-corrió `tarjeta_de_cesion_lado_a_lado_test` y `pantalla_traspaso_test` dentro de la suite completa en verde, `2026-12-10-dec7-rediseno/evidencia/movil-suite.txt`) |
| H1.S1.M4 | H8.S1.M4 mirar los 43 goldens restantes | lista «visto» | revisión-goldens | HECHO |
| H1.S1.M5 | H8.S2.M2 peor caso | capturas peor-caso + hallazgos | tests | HECHO |
| H1.S1.M6 | H8.S2.M3 rúbrica final | puntaje por flujo | `revision-final.md` | HECHO |
| H1.S1.M7 | H8.S3.M1/M2 web y backoffice | consola sin errores | log | HECHO |
| H1.S1.M8 | H9.S1.M1 galería final | galería (no se publicó: decide Pablo qué compartir) | artifact privado | A MEDIAS (dec6 publicó la galería final como artifact privado; falta solo que Pablo la comparta y la abra en un teléfono) · dec8-lote7 2026-12-10: sin cambios: compartir la galería y abrirla en un teléfono lo hace Pablo · dec9-lote8 2026-12-10: sin cambio; compartir la galería y abrirla en un teléfono lo hace Pablo en persona. |
| H1.S1.M9 | Cierre: merge dev, gates, UN PR a dev | gates en verde | salidas | HECHO (dec7: merge de dev, gates y PR; ver `2026-12-10-dec7-rediseno/REPORTE.md`) |
