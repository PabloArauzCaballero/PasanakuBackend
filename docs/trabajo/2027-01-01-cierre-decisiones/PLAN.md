# Plan — aplicar tres decisiones del dueño (2027-01-01)

> **AVANCE: 5 / 5 — 100 %.**

- Fecha: 2027-01-01 · Repo: PasanakuBackend · Rama: `claude/f1-cierre-decisiones-20270101`, sobre `dev` y sobre la rama del PR #1292 (toca el PLAN y el REPORTE de e13)
- Resultado observable: las tres filas que esperaban al dueño quedan como decidió, con el criterio anterior a la vista, y una mención nueva de un cargo hace fallar el build.
- Kill-test: agregar una línea a `rutas-por-rol.txt` y que `contractTest` siga en verde.

## Alcance
- IN: las tres filas decididas, sus registros y pruebas; el guion de admisión; el archivo `"$GITHUB_OUTPUT"` versionado por error.
- OUT: lo que pide la admisión y no existe (aviso del resultado, motivos); permisos, cargos, siembra, `despliegue/`, TEST.
- Ambigüedades: ninguna nueva.

## H1 — Las tres decisiones quedan aplicadas
**CA:** Dado una fila decidida, cuando se la lee, entonces dice quién decidió, qué cambió y qué decía antes.
**DoD:** `plan_status.py` de los tres planes y la prueba del registro.
**Estado:** HECHO

### H1.S1 — Filas y registro
**CA:** el mismo del hito. **DoD:** el mismo del hito.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | e13 H1.S3.M3: menciones con motivo y lista que solo se achica | Mención nueva o sin motivo hace fallar el build | `contractTest --tests '*RutasPorRolContratoTest'` y tres mutaciones | HECHO |
| H1.S1.M2 | tanda seis H1.S2.M4 descartada | Dice quién, por qué, el enlace y lo no leído; no figura como hecha | `plan_status.py` → DESCARTADO=1 | HECHO |
| H1.S1.M3 | endurecimiento H14.S1.M1: probar lo que existe | Lo encendido con recorrido real; lo demás en filas abiertas | corrida 53193355628; `plan_status.py` | HECHO |
| H1.S1.M4 | Sale `"$GITHUB_OUTPUT"` | Nada lo lee | `git grep -n 'GITHUB_OUTPUT"' -- . ':!docs'` solo muestra la variable de entorno | HECHO |
| H1.S1.M5 | e13 H3.S1.M3 anotada como hecha | Cita la corrida donde se vio en el backoffice | corrida 53172303161; `plan_status.py` de e13 → 65/65 | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El PR #1292 todavía no está fusionado | Este PR arrastra sus cambios | Fusionar #1292 primero |
