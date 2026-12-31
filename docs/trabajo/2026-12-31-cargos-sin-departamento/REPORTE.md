> **AVANCE: 3 / 4 — 75,0 %.** Falta verlo en TEST: entra con el próximo pase.

# Reporte — Cargos sembrados sin departamento

- Fecha: 2026-12-31 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-cargos-sin-departamento-20261231`
- Peldaño: `TESTED`

## Causa
Los cargos más viejos se sembraron antes de que existiera `rol.departamento`. La semilla solo actualizaba `clase_catalogo` al
chocar, así que en TEST quedaron con el departamento vacío, incluido `ADMIN_PLATAFORMA`. Con él vacío, `PerfilDeAcceso` da la
sesión `OPERADOR`, que las políticas de fila no reconocen: la campana responde 200 y vacía, y marcar un aviso responde 404.
En una base nueva no pasa, por eso ninguna prueba lo veía.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Causa ubicada | comparación de la semilla con TEST | 17 cargos del catálogo sin departamento en TEST |
| H1.S1.M2 | Control en rojo | `esquema_sobre_base_existente.sh origin/test` con la semilla anterior | falla, `evidencia/rojo-y-verde.txt` |
| H1.S1.M3 | Semilla corregida | el mismo, con el arreglo | OK por los dos caminos |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M4 | TODO | que llegue a TEST con el próximo pase; la persona tiene que volver a entrar |

## No cubierto
- No se recorrió cada cargo afectado con su sesión real después del cambio.

## Desvíos del plan
ninguno

## Riesgos residuales
- **Cambia el acceso en bases existentes:** los cargos de Sistemas, Cumplimiento, Auditoría, Soporte, Riesgos, Operaciones y
  Finanzas que estaban sin departamento pasan a la sesión que el diseño ya les da en una base nueva. Comercial sigue sin ella.

## Decisiones y ambigüedades
- El departamento de un cargo del sistema lo manda el catálogo: la semilla lo corrige si alguien lo cambió en la base.
