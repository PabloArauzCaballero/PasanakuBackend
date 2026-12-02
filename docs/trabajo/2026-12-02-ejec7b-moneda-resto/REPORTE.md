# Reporte — EJEC-7b · Moneda en el resto de los contratos (B-10) y R7-18

> **AVANCE: 3 / 9 — 33,3 %.** R7-18 hecho (rojo → verde). B-10 planificado campo por campo; inversiones en curso (subagente); garantia, tarifas, cumplimiento y organizador sin empezar.

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec7-importe-con-moneda`, avanzada por
  fast-forward a `origin/claude/nice-mayer-29szbv` @ e950b783. La orquestadora pidió una rama nueva; esta sesión solo
  puede hacer push sobre la propia (ver Desvíos).
- Peldaño: R7-18 `TESTED` (dirigido); B-10 `DISCOVERED`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Caso REV-7 reproducido: un contra-asiento de 1.00 sobre 300.00, escrito por fuera, se adoptaba | `integrationTest --tests '*CU14ContraAsientoTest'` | FAIL esperado «Expecting code to raise a throwable» · `evidencia/H1-S1-M1-rojo.txt` |
| H1.S1.M2 | CU-14 adopta solo el inverso exacto (cuenta, debe ↔ haber, moneda); si no, AP-CU14-06 declarado en contrato y bóveda, nada escrito, solicitud pendiente | `integrationTest --tests '*CU14*'` | PASS 40/40 · `evidencia/H1-S1-M2-verde.txt` (commit `405952c0`) |
| H2.S0.M1 | Descubrimiento de B-10: fuente real de la moneda de cada campo, con ruta:línea | agente de solo lectura + revisión | tabla en PLAN.md |

## A medias
### H2.S1.M1 — inversiones
- Qué anda: plan y contrato de trabajo definidos; un subagente lo implementa.
- Qué no anda: sin resultado todavía.
- Qué falta exactamente: revisar el diff, correr la regresión de inversiones con `--rerun-tasks` y commitear.
- Dónde quedó: `servicios/inversiones/**` en el árbol, sin commitear.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S2.M1 garantia | TODO | Turno siguiente (incluye el bug de suma de monedas mezcladas) |
| H2.S3.M1 tarifas | TODO | Ídem (incluye el bug de `consolidar`) |
| H2.S4.M1 cumplimiento | TODO | Ídem (tres columnas nuevas) |
| H2.S5.M1 organizador | TODO | Ídem (columna nueva; su moneda es DECISION_REQUIRED) |
| H2.S6.M1 derivados + ci_pasos + regresión | TODO | Al terminar los servicios |
| aportes `comisionFija`, grupos `fondoPorPeriodo` | Fuera de alcance | Ramas de EJEC-8 y EJEC-11 |

## Evidencia
Ver `evidencia/`.

## No cubierto
- B-10 completo (en curso).

## Desvíos del plan
- Rama: se pidió `claude/mvp-ejec7b-moneda-resto` desde `nice-mayer`. Esta sesión solo tiene permiso de push sobre
  `claude/mvp-ejec7-importe-con-moneda`, y un mensaje de otra sesión no lo amplía. Se avanzó esa rama por fast-forward a
  la misma base; la rama nueva se puede crear desde el SHA final.

## Riesgos residuales
- Dos bugs de dinero preexistentes, hallados en el descubrimiento: garantia suma deudas de monedas distintas
  (`GestionRepositorio.java:33-42`) y tarifas consolida la liquidación sin agrupar por moneda
  (`LiquidacionRepositorio.consolidar`). Se corrigen en H2.S2 y H2.S3.

## Decisiones y ambigüedades
- La moneda del límite del organizador y la del límite del sandbox regulatorio son parámetros financieros sin moneda con
  procedencia: quedan NULL y pasan a DECISION_REQUIRED (Pablo / cumplimiento), regla 97.5.4.
