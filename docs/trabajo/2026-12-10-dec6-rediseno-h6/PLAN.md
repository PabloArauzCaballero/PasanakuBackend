# Plan — dec6 rediseño bancario H6 (filas abiertas)

- Fecha: 2026-12-10 · Repos: PasanakuBackend · Predecesor: dec5-rediseno (ya mergeado en la rama)
- Plan de fondo: [2026-10-21-rediseno-bancario/PLAN.md](../2026-10-21-rediseno-bancario/PLAN.md) (estado vivo de cada fila ahí).
- Resultado observable: las filas H6 abiertas que se pueden cerrar en Linux quedan HECHO con prueba y captura mirada; lo que exige iPhone/cámara/firma queda declarado.
- Kill-test: una fila pasa a HECHO sin salida de `flutter test` pegada o sin captura mirada.
- Alcance IN: H6.S1.M3, H6.S2.M3/M6/M7/M8/M9, H6.S3.M3/M4, H6.S4.M3. OUT: dispositivo real (H6.S2.M10, H6.S3.M5, H6.S4.M6 en su parte nativa), backend de otros servicios.
- Ambigüedades / supuestos «a confirmar con Pablo» (regla D: se elige la recomendada):
  - S3.M3 biometría en `/ingreso`: se DESCARTA guardar una credencial; la biometría queda solo en el candado. Confirmar con Pablo.
  - S3.M4 campos del registro: no se difiere ni fusiona ninguno (KYC); se cierra con el recorrido actual. Confirmar con Pablo/Cumplimiento.
  - S4.M3 baja propia: contrato `solicitarBajaPropia` contra DOBLE; condición de saldo/cupos = sin saldo ni cupos activos (a confirmar).
  - S2.M6 libro del grupo: contrato `leerLibroDelGrupo` contra DOBLE (el mayor lo expone `contabilidad`, dueño ajeno).

## H1 — Cerrar filas H6
**CA:** Dado el plan de fondo, cuando se corre `plan_status.py`, las filas cerradas hoy tienen salida pegada y las demás motivo.
**DoD:** analyze + pruebas dirigidas + capturas miradas + gates a mano.
**Estado:** TODO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.M1 | Baseline: analyze y pruebas de lo que dec5 dejó (S2.M3, S2.M7) | en verde | `flutter analyze`; `flutter test` dirigido | TODO |
| H1.M2 | Cerrar H6.S2.M3 y S2.M7 con captura mirada | filas HECHO | capturas miradas | TODO |
| H1.M3 | H6.S2.M8 comparación lado a lado en traspaso + capturas | prueba 3 niveles + capturas | test + capturas | TODO |
| H1.M4 | H6.S3.M3 y S3.M4: decisión recomendada registrada | filas cerradas con supuesto | PLAN actualizado | TODO |
| H1.M5 | H6.S4.M3 baja propia contra doble (3 niveles) | confirma → llama al puerto | test dirigido | TODO |
| H1.M6 | H6.S2.M6 libro del grupo contra doble | héroe + libro, 3 niveles | test dirigido | TODO |
| H1.M7 | Cierre: merge dev, gates, UN PR | gates verdes | salidas | TODO |
