# Reporte — Revisión estricta de `claude/mvp-ejec9-grant-delete` (rev9)

> **AVANCE: 9 / 9 — 100 %.** Veredicto de la revisión: **CAMBIOS REQUERIDOS** — 0 Bloqueante · 2 Alta (R9-01 borrado del puntaje de reputación contra CU-71; R9-02 el bucle infinito de CU-83 sigue) · 2 Media · 2 Baja.

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Informe: [INFORME.md](./INFORME.md) · Rama: `claude/mvp-rev9-grant-delete` (solo docs)
- Peldaño de evidencia de la revisión: `TESTED` (todo re-ejecutado por esta sesión: generador, aplicación, tests
  con rol real rojo→verde, regresión, consultas psql con rol real). No se levantó ningún servicio por HTTP.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Clasificación de las 4 tablas con DELETE | lecturas citadas en INFORME §1 | FAIL en `puntaje_reputacion`/`componente_score` (R9-01) |
| H1.S1.M2 | Guardia del generador con mutaciones | `python3 scripts/generar_ddl.py` con BORRABLES mutado | PASS, exit 1 en 4 casos — `evidencia/r9-m2-guardia.txt` |
| H1.S1.M3 | Aplicar ×2 (existente y nueva) + deriva | `psql -f sql/aplicar.sql` ×2 ×2; regenerar; verificadores | PASS — `r9-m3-aplicar-x2.txt`, `r9-m3-verificadores.txt` |
| H1.S1.M4 | Rojo (sql dev) → verde (sql rama) con rol real | `./gradlew …integrationTest --rerun --tests …` | PASS — `r9-m4-rojo-sql-dev.txt`, `r9-m4-verde-sql-rama.txt` |
| H1.S1.M5 | ATQ-7 con rol real en psql | `psql -f atq7.sql` | PASS titular/otro; R9-04 — `r9-m5-atq7-psql.txt` |
| H1.S1.M6 | 8 ON CONFLICT DO UPDATE | grep propio + `has_table_privilege` | PASS — `r9-m6-on-conflict.txt` |
| H1.S1.M7 | Bucle de `cola_envio` con el GRANT | prueba temporal `CU83Rev9VenenoTest` | FAIL (bucle reproducido) — `r9-m7-veneno.txt` |
| H1.S1.M8 | Palabras del reporte vs evidencia | INFORME §8 | 2 afirmaciones falsas |
| H1.S1.M9 | Regresión 4 módulos + informe + push + mensaje | `./gradlew … test integrationTest --rerun` | 1.105 tests, 0 fallos — `r9-m9-regresion.txt` |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Corrección de R9-01..R9-06 | `TODO` (fuera de alcance: esta sesión no corrige producto) | ejec9 / dueño; R9-01 exige decisión de Pablo (historizar puntaje según CU-71) |

## Evidencia
Índice en `evidencia/`: `r9-m2-guardia.txt` · `r9-m3-aplicar-x2.txt` · `r9-m3-verificadores.txt` ·
`r9-m4-rojo-sql-dev.txt` · `r9-m4-verde-sql-rama.txt` · `r9-m5-atq7-psql.txt` · `r9-m6-on-conflict.txt` ·
`r9-m7-veneno.txt` · `r9-m7-CU83Rev9VenenoTest.java.txt` · `r9-m9-regresion.txt`. Salidas literales en INFORME §2–§9.

## No cubierto
- Ningún servicio por HTTP; outbox → Kafka → bitácora no ejercitado.
- CU-135 con cuatro ojos con rol real; deriva base ↔ jOOQ como herramienta; deduplicación del proveedor real.

## Desvíos del plan
- `generateJooq` exige base viva en `127.0.0.1:5433`; se usó `BD_URL_ADMIN` apuntando a la base local descartable.
- Un caso del guardia (clave duplicada en el dict) se repitió con otra tabla: defecto de la prueba, no del guardia.
- La regresión no estaba en el pedido; se corrió para no heredar la cifra de ejec9.

## Riesgos residuales
- Si se fusiona tal cual: soporte/sistema borran en producción la explicación de puntajes anteriores (R9-01);
  CU-83, cuando se cablee, reenvía sin fin ante un ítem que falla (R9-02).

## Decisiones y ambigüedades
- Severidad de R9-01 como Alta (no Bloqueante): el código ya borraba en `dev`; el GRANT lo vuelve efectivo con el
  rol real. Confirmar con la orquestadora/Pablo si se exige sacarlo antes del merge.
- R9-04 se marca preexistente: lo expone ATQ-7, no lo introduce.
