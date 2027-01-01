# Plan — La guarda D-1 cuenta a Seguridad igual que R-SEG-33

> **AVANCE: 3 / 4.**

- Fecha: 2027-01-01 · Rama: claude/f1-guarda-d1-20270101 · Predecesor: revisión de #1213 en 2027-01-01-tareas-sueltas
- Resultado observable: con una persona fija y otra temporal en Seguridad, la siembra avisa y no cambia nada.
- Kill-test: ese caso aplicando D-1.

## Alcance
- IN: la condición de Seguridad de la guarda D-1 (fuente JSON y SQL generado) y sus pruebas.
- OUT: D-2, ALR-79, restricciones.sql, quién puede qué.
- Ambigüedades: la decisión del dueño es «2 o más en Seguridad»; «contadas como R-SEG-33» (sin vencimiento) lo pide la sesión orquestadora.

## H1 — La guarda no aplica D-1 con menos de dos personas fijas en Seguridad
**CA:** Dado una persona fija y otra temporal · cuando se siembra · entonces avisa y no cambia nada.
**DoD:** cuatro casos contra una base propia + CI en verde. **Estado:** EN CURSO

### H1.S1 — Arreglo y prueba
**CA:** igual que el hito. **DoD:** igual que el hito.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Corregir la condición en el JSON y regenerar | El SQL usa `fn_seg_personas_de_seguridad(NULL, NULL)` | `python3 scripts/generar_semillas.py` y `git diff --stat` | HECHO |
| H1.S1.M2 | Cuatro casos en una base propia, antes y después | Fija+temporal falla antes y pasa después | guion `evidencia/casos.sh` | HECHO |
| H1.S1.M3 | Prueba Java del caso fija+temporal | Verde en CI | trabajo Backend de la PR | TODO |
| H1.S1.M4 | Siembra completa dos veces | La segunda no cambia concesiones | guion `evidencia/casos.sh` | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Testcontainers pide Docker, no disponible acá | La prueba Java no corre local | Casos en SQL en la base propia; Java en Actions |
