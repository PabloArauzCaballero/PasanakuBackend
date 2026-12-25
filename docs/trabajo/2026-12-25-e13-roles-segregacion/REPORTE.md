> **AVANCE: 2 / 26 — 7,7 %.**

# Reporte — Roles raíz y segregación de funciones (E13)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e13-roles-segregacion-20261225`
- Peldaño: `DISCOVERED`. No hay código escrito: la orquestadora pidió primero la propuesta.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H0.S1.M1 | Inventario de roles, permisos y puertas | lectura del catálogo y de los controladores | `evidencia/roles-y-permisos.txt`, `evidencia/conflictos-y-puertas.txt` |
| H0.S1.M2 | 14 roles raíz, 11 reglas y 8 dudas | — | `INVENTARIO-Y-MATRIZ.md` |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1 a H4, 24 microtareas | TODO | Las respuestas del usuario a D-1 a D-8. Lo que no depende de ellas puede empezar con el visto bueno de la orquestadora |

## Evidencia
```text
51 roles · 84 permisos · 278 concesiones · 6 pares incompatibles
ADMIN_PLATAFORMA 41 mutan 30   ← rutas que piden el código del rol
TESORERIA 2 mutan 2 ['nucleo-financiero.conciliarCustodia[post]', 'nucleo-financiero.acreditarRecarga[post]']
```
- Artifact de capturas: ninguno: sin cambio visual

## No cubierto
- Nada se ejecutó: ni servicios, ni base, ni pantallas.
- Los conteos de rutas salen de una expresión regular sobre los controladores; son aproximados.
- COSO, ISO 27001 y el reglamento vigente de ASFI, sin consultar en su fuente.
- Los roles cargados en TEST y quién los tiene.

## Desvíos del plan
ninguno

## Riesgos residuales
Hasta que se implemente H1, los hallazgos B-1 a B-7 siguen abiertos en `dev`.

## Decisiones y ambigüedades
D-1 a D-8 en `INVENTARIO-Y-MATRIZ.md`, a confirmar con el usuario; los plazos, también con Cumplimiento.
