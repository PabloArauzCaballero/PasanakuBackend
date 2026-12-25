> **AVANCE: 5 / 29 — 17,2 %.**

# Reporte — Roles raíz y segregación de funciones (E13)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e13-roles-segregacion-20261225`
- Peldaño: `TESTED` en el rechazo en la base; el resto, `DISCOVERED`. Código en `claude/e13-roles-segregacion-20261225-h2`, sin PR, en revisión de R6.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H0.S1.M1 | Inventario de roles, permisos y puertas | lectura del catálogo y de los controladores | `evidencia/roles-y-permisos.txt`, `evidencia/conflictos-y-puertas.txt` |
| H0.S1.M2 | 14 roles raíz, 11 reglas y 8 dudas | — | `INVENTARIO-Y-MATRIZ.md` |
| H1.S2.M1 | Consulta que lista a quien ya reúne funciones incompatibles, sin escribir | `psql -f despliegue/diagnosticos/personas_con_permisos_incompatibles.sql` | PASS · `evidencia/h1s2-rechazo-en-la-base.txt` |
| H1.S2.M2 | La base rechaza el conflicto por los dos caminos | `integrationTest --tests '*CU08SegregacionEnLaBaseTest'` | PASS, 8 pruebas |
| H1.S2.M3 | Con cambios simultáneos entra uno solo | la misma prueba, 10 rondas por caso | PASS |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1 a H4, 24 microtareas | TODO | La parte A no espera a nadie, salvo conciliar y acreditar, que va sobre `dev` con #976 y #1006 dentro. La parte B usa D-1 a D-8 como provisorias |

## Evidencia
```text
51 roles · 84 permisos · 278 concesiones · 6 pares incompatibles
ADMIN_PLATAFORMA 41 mutan 30   ← rutas que piden el código del rol
TESORERIA 2 mutan 2 ['nucleo-financiero.conciliarCustodia[post]', 'nucleo-financiero.acreditarRecarga[post]']
```
- Artifact de capturas: ninguno: sin cambio visual

## No cubierto
- El rechazo en la base no se probó con los servicios levantados ni en TEST. Falta correr la consulta de diagnóstico en TEST antes de aplicar.
- Editar los permisos de un rol por el servicio justo cuando la base rechaza: no se comprobó qué mensaje recibe la persona.
- Los conteos de rutas salen de una expresión regular sobre los controladores; son aproximados.
- COSO, ISO 27001 y el reglamento vigente de ASFI, sin consultar en su fuente.
- Los roles cargados en TEST y quién los tiene.

## Desvíos del plan
ninguno

## Riesgos residuales
Hasta que se fusionen las entregas, los hallazgos B-1 a B-7 siguen abiertos en `dev`.

## Decisiones y ambigüedades
D-1 a D-8 en `INVENTARIO-Y-MATRIZ.md`, a confirmar con el usuario; los plazos, también con Cumplimiento.
