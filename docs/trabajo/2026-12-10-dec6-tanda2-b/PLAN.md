# Plan — dec6 tanda2-B: filas abiertas de tanda2-l4l6, cierre-tanda2 e impl4-tanda2

- Fecha: 2026-12-10 · Repos afectados: PasanakuBackend · Rama: `claude/dec6-tanda2-b-20261210` (desde `origin/pablo/tren-20261209` + merge de `claude/dec5-*`) · Predecesor: [impl4-tanda2](../2026-12-08-impl4-tanda2/PLAN.md), [dec5-backoffice-cierres](../2026-12-10-dec5-backoffice-cierres/PLAN.md)
- Resultado observable: cada fila abierta de L4L6 queda HECHO con su DoD corrido, o A MEDIAS/BLOQUEADO con las cuatro respuestas; las que esperaban decisión se cierran con la opción recomendada y quedan como supuesto «a confirmar con Pablo».
- Kill-test: una fila marcada HECHO cuyo comando no pasa sobre la rama.

## Alcance
- IN: `servicios/{cumplimiento,identidad,nucleo-financiero}` y `apps/backoffice`, `packages/simulado` solo donde una fila lo exige; esquema solo vía `scripts/generar_ddl.py` (regla 97); planes de los tres directorios.
- OUT: `plataforma/**`, TEST/producción, DROP con datos, parámetros financieros sin fuente (97.5.4), lo que exige el iPhone o la firma de Pablo.
- Ambigüedades (supuestos «a confirmar con Pablo»; se elige la opción recomendada):
  - A1 PEP cuatro ojos: la primera firma es el actor del token; la segunda es una operación aparte de OTRA persona (estado `PENDIENTE_SEGUNDA_REVISION`). Se retiran `aprobadaPor`/`segundaRevisionPor` del cuerpo: cumplimiento 2.0.0 (ningún cliente real los envía; solo el simulado y el catálogo).
  - A2 No objeción (CU-47): no se acepta del cuerpo; se deriva de hechos del servidor guardados (quórum del acta); sin registro de no objeción el control falla cerrado.
  - A3 Retiro sin doble aprobación humana (ADR-055, P-09, D5; F2.L4.M01): el retiro avanza por controles; step-up ligado ya existe. **Confirmado por Pablo 2026-12-10.**
- Orden: menor a mayor riesgo; un Gradle a la vez; commit+push tras cada microtarea.

## H1 — L4: identidad y cumplimiento
**CA:** Dado el contrato de cumplimiento, cuando se eleva una diligencia, entonces el aprobador sale del token y un PEP exige una segunda persona distinta.
**DoD:** pruebas de `cumplimiento` + psql CHECK. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Entorno: Docker + Gradle corren una prueba de cumplimiento | `CU02Test` verde | `./gradlew :servicios:cumplimiento:test --tests '*CU02Test'` | HECHO (evidencia/H1S1M1-entorno.txt) |
| H1.S1.M2 | (L4L6 H1.S3.M2 / impl4 H2.S1.M4) Diligencia PEP con cuatro ojos reales | mismo actor → rechazado; cuerpo con `aprobadaPor` → 400; CHECK en base | pruebas web + psql | HECHO (evidencia/H1S1M2-pep-cuatro-ojos.txt) |
| H1.S1.M3 | (L4L6 H1.S3.M8 / impl4 H2.S1.M5) Controles regulatorios sin booleanos del cuerpo | `grep comiteConQuorum\|hayNoObjecion` sin parámetros de entrada | pruebas de `cumplimiento` | HECHO (evidencia/H1S1M3-controles-regulatorios.txt) |
| H1.S1.M4 | (L4L6 H2.S1.M2) Organizador profesional fuera de identidad y backoffice de cumplimiento | grep del DoD solo referencias históricas | grep + tests identidad | HECHO (evidencia/H1S1M4-organizador.txt) |

## H2 — Retiro de la doble aprobación de retiros (F2.L4.M01, F2.L6.M13, F2.L6.M14)
**CA:** Dado el sistema, cuando se busca una ruta o pantalla de aprobación de retiro, no existe; el retiro avanza por controles.
**DoD:** `grep -rn "RETIRO_APROBAR\|doble-aprobacion\|aprobarRetiro\|requiere_doble_aprobacion" servicios sql apps docs/catalogo-de-flujos` → 0; deriva verde. **Estado:** TODO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | (L4L6 H2.S1.M1) nucleo-financiero e identidad sin aprobación de retiro | sin endpoint, permiso ni CHECK | tests nucleo-financiero + psql | HECHO (evidencia/H2-retiro-sin-doble-aprobacion.md) |
| H2.S1.M2 | (L4L6 H2.S1.M3) Shell del backoffice sin aprobaciones eliminables | sin pantalla ni ruta | vitest/tsc backoffice | HECHO (evidencia/H2-retiro-sin-doble-aprobacion.md) |
| H2.S1.M3 | (L4L6 H2.S1.M13) Mock, clientes y catálogo regenerados | generadores sin diff | generadores | HECHO (evidencia/H2-retiro-sin-doble-aprobacion.md) |

## H3 — Resto del anexo L4 y L6 (triage con código)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | (L4L6 H1.S3.M9) Resto del anexo L4: cada ficha localizada, cerrada con prueba o A MEDIAS con las cuatro respuestas | tabla por ficha en evidencia | evidencia/H3-L4-resto.md | A MEDIAS (evidencia/H3-L4-resto.md) · **2026-12-10 (dec8-lote8):** sin cambio: las fichas restantes (M04, M08–M09, M11, M13–M17, M19–M23) son cambios de RLS, tokens y contratos entre servicios con dinero (91/98), cada una con su propia evidencia; no se tocaron en este lote. La tabla `evidencia/H3-L4-resto.md` sigue vigente. · **2026-12-10 (dec9-lote6):** re-triage con pruebas corridas: M14, M20 y M22 HECHAS (CU04ConcurrenciaTest 1/1, CU08ContinuidadConcurrenteTest 1/1, CUEvidenciaInmutableTest 6/6, CU11EncajePorMonedaYTransicionTest 3/3), M13 con el login HECHO (CU04SinEnumeracionTest 3/3) y alta/verificacion pendientes de decision de producto; las otras 12 fichas siguen A MEDIAS con sus cuatro respuestas (cruzan RLS/tokens/servicios con dinero). Evidencia: `docs/trabajo/2026-12-10-dec9-lote6/evidencia/H3-L4-verificacion.txt` y `evidencia/H3-L4-resto.md` · **dec10 lote5 (2026-12-10):** sin cambio: espejo de l4l6 H1.S3.M9, que queda A MEDIAS (RLS, tokens y pactos entre servicios en las fichas pendientes). |
| H3.S1.M2 | (L4L6 H1.S4.M4) Anexo L6 M05–M11 igual | tabla por ficha | evidencia/H3-L6-resto.md | A MEDIAS (evidencia/H3-L6-resto.md) · **2026-12-10 (dec8-lote8):** sin cambio: igual que H3.S1.M1; `evidencia/H3-L6-resto.md` sigue vigente. · **2026-12-10 (dec9-lote6):** re-triage sin cambio de codigo: M09/M10 dependen de la decision de exportaciones (ver H4.S1.M5 del plan backoffice); M05/M06/M08/M11 necesitan e2e/visual y Flutter (no hay en esta maquina). Detalle en `evidencia/H3-L6-resto.md` |
| H3.S1.M3 | (L4L6 H2.S1.M4 / dec3) DoD de Flutter y simulado | `flutter test` y vitest de simulado | comandos | HECHO (evidencia/H3S1M3-flutter.txt; la fila de origen ya estaba HECHO por dec3/dec5) |

## H4 — Cierre
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Planes de origen actualizados, merge `origin/dev`, gates, REPORTE.md, UN PR a dev | PR abierto | gates | HECHO (merge origin/dev limpio; gates en evidencia/H4-gates.txt; PR a dev) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Alcance grande | no todo cierra | priorizar acotadas; resto A MEDIAS honesto |
| Sin Flutter | H3.S1.M3 | intentar instalar; si no, BLOQUEADO con comando |
