# Reporte — La guarda D-1 cuenta a Seguridad igual que R-SEG-33

> **AVANCE: 4 / 4 — 100 %.**

- Fecha: 2027-01-01 · Plan: [PLAN.md](./PLAN.md) · Rama: claude/f1-guarda-d1-20270101
- Peldaño: TESTED (casos en SQL contra base propia y CI en verde).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La guarda usa `identidad.fn_seg_personas_de_seguridad(NULL, NULL)`; el aviso dice «sin vencimiento» | `python3 scripts/generar_semillas.py`; `git diff --stat` | Cambian solo el JSON y el SQL generado |
| H1.S1.M2 | Fija + temporal: antes aplicaba, ahora avisa y no cambia nada. Dos fijas: aplica. Ya aplicada: no se devuelve | `bash docs/trabajo/2027-01-01-guarda-d1/evidencia/casos.sh` | `evidencia/casos.txt` |
| H1.S1.M4 | La siembra completa dos veces deja las mismas 454 concesiones | el mismo guion | `siembra dos veces: IGUAL` |
| H1.S1.M3 | Prueba Java del caso fija + temporal | CI, corrida 53177625106 sobre 16154f6142 | `:servicios:identidad:test` dentro de «Corredores (parte 3 de 4)»: BUILD SUCCESSFUL |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
`evidencia/casos.sh` (crea y borra su base; tras la corrida no quedó) y su salida `evidencia/casos.txt`.
Local: `verificar_criterios.py` «Sin divergencias»; `verificar_boveda.py` «TODO OK».

## No cubierto
- Ninguna base ya instalada: no se miró si D-1 se aplicó en alguna con cargos con vencimiento.
- El caso en rojo se demostró con el guion SQL contra la guarda de `origin/dev`, no con la prueba Java.

## Desvíos del plan
ninguno

## Riesgos residuales
- **ALR-79** (`aportes.fn_ops_cargos_bajo_minimo`) cuenta también los cargos con vencimiento: en una base donde D-1 ya se aplicó con una fija y una temporal, no avisa hasta que la temporal vence. No se tocó.
- **Quienes dan accesos:** D-1 no cambia cuántos son (medido: 2 antes y 2 después), pero la guarda no exige que sean 2 o más; R-SEG-33 solo impide bajar de ahí.

## Decisiones y ambigüedades
- **D-2, sin tocar (para el dueño):** cuenta cargos con vencimiento en Finanzas (1 o más) y Contabilidad (2 o más). No hay una regla como R-SEG-33 para esos cargos, así que contar solo los fijos cambiaría cuándo se aplica. Recomendación: exigir cargos sin vencimiento también ahí, porque al vencer uno D-2 sigue aplicada y puede quedar una sola persona para poner el tarifario en vigencia.
- **Quienes dan accesos (para el dueño):** ¿D-1 debe esperar a que haya 2 o más? Recomendación: sí, es el mínimo que ya vigilan R-SEG-33 y ALR-79.
