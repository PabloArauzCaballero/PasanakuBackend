> **AVANCE: 0 / 11 — 0,0 %.** (ninguna fila de la lista llegó a HECHO; una recibió un arreglo de código)

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: claude/dec9-lote3-20261210
- Peldaño de evidencia alcanzado: H14.S1.M1 `RUNS` parcial (semilla aplicada e idempotente en Postgres 16); el resto sin cambio.

## Completado
ninguna

## A medias
### H14.S1.M1 — ciclo feliz
- Qué anda: el seed concede `GRUPO_CREAR` a PARTICIPANTE (D25, supuesto a confirmar con Pablo). Aplicado dos veces: `rol_permiso`=272 y 272; `GRUPO_CREAR` en ORGANIZADOR y PARTICIPANTE.
- Qué no anda: no se corrió el ciclo P2–F21 contra el stack de 17 servicios; el arnés `despliegue/ensayos/integracion` sigue obsoleto.
- Qué falta exactamente: `python3 scripts/ciclo_central_recorrido.py` en el host con la base resembrada (TEST escrito en la fila).
- Dónde quedó: `sql/60_semillas/10-roles-y-permisos.sql` (+1 línea), rama citada; no hay código Java tocado.

### H12.S1.M2, H12.S1.M4, H14.S1.M4, H14.S1.M5, H1.S3.M5, H6.S1.M10, H1.S1.M6, H1.S1.M9, H2.S4.M1
- Qué anda: nada nuevo. Qué no anda / falta / dónde quedó: ver la fila de cada plan (nota «dec9 lote3»). Causas: hardware de Pablo, Flutter SDK, ticket de GitHub por Pablo, trace de CI inexistente, capturas desde el host (TEST con comando exacto en cada fila).

## Pendiente
ninguna fuera de lo anterior

## Evidencia
```text
psql -f 10-roles-y-permisos.sql (x2) -> corrida 1|272 ; corrida 2|272 ; ORGANIZADOR, PARTICIPANTE
generar_catalogo_operaciones / postman / gateway --verificar: sin diff (git status solo el .sql y docs)
verificar_matriz_negativa.py: TOTAL con=300 huecos=3 (no medido contra la base previa; no tocado)
```

## No cubierto
testBarrido, verificar_criterios, verificar_boveda, spotlessApply no corridos; sin test Java del permiso; KYC aprobado como precondición de crear grupo no verificado en el servicio.

## Desvíos del plan
Se agregó un PLAN.md de una línea por el candado.

## Riesgos residuales
Todo PARTICIPANTE (aun sin KYC aprobado) puede recibir `GRUPO_CREAR` si el rol se asigna antes del KYC; confirmar con Pablo dónde se asigna el rol.

## Decisiones y ambigüedades
D25 aplicada como `GRUPO_CREAR` a PARTICIPANTE y no `GRUPO_ADMINISTRAR` (global, riesgo BOLA). Confirmar con Pablo.
