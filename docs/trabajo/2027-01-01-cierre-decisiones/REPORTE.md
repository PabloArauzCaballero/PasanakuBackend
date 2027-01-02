# Reporte — aplicar tres decisiones del dueño

> **AVANCE: 5 / 5 — 100 %.**

- Fecha: 2027-01-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-cierre-decisiones-20270101`
- Peldaño: `TESTED` (la prueba del registro, en la Mac); el recorrido de admisión se vio contra la pila real en Actions.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | 16 menciones con motivo; el registro solo se achica | `contractTest --tests '*RutasPorRolContratoTest'` | 7/7; cuatro mutaciones fallan (`evidencia/rutas-por-rol-mutaciones.txt`) |
| H1.S1.M2 | Fila descartada por el dueño, fuera de las hechas | `plan_status.py` | HECHO=10, DESCARTADO=1 |
| H1.S1.M3 | F03, F06, F07 y F08 recorridos; F10–F13, F16/F17, F20/F21 y dos hallazgos en filas abiertas | corrida 53193355628 | `MAL: 0` |
| H1.S1.M4 | Fuera el archivo versionado por error (restos de una salida de CI) | `git grep` | nadie lo lee |
| H1.S1.M5 | e13 H3.S1.M3 anotada como hecha | corrida 53172303161 | el aviso de envío agotado se vio en el backoffice |

## A medias
ninguna

## Pendiente
ninguna de este trabajo. Quedan abiertas en el plan de endurecimiento: H14.S1.M6–M10.

## Evidencia
```text
evidencia/rutas-por-rol-mutaciones.txt
../2026-10-08-endurecimiento-integral/evidencia/H14.S1.M1-admision-20270101.txt
```

## No cubierto
- El flujo temporal que corrió el recorrido no queda en esta rama: vive en `claude/f1-cierre-recorrido-20270101`.
- No se verificó qué muestran la app o el backoffice de los motivos de la recomendación.

## Desvíos del plan
Ninguno.

## Riesgos residuales
- La prueba de cargos no impide subir el techo en el mismo cambio que agrega la mención, ni cuenta un uso nuevo de una constante o lista que ya tiene el cargo: lo frena la revisión del diff.
- El hito H2 de e13 sigue A MEDIAS (falta el recorrido real del administrador general).
- Dos enlaces de invitación sintéticos de la pila temporal quedaron sin enmascarar en el commit anterior; ya vencen solos y esa pila no existe.
- Tres menciones de cargo deciden accesos fuera de las rutas anotadas (`ConsultarNivelKyc`, `UsuarioRepositorio`, `PerfilDeAcceso`).
- La persona cuya solicitud se rechaza no recibe aviso (H14.S1.M9).

## Decisiones y ambigüedades
Las tres son del dueño (2027-01-01). F03 se da por reemplazado por la decisión D25 del dueño, citada por el ADR-072, que sigue «propuesta».
