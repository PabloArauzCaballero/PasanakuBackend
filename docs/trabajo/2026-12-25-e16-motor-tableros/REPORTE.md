# Reporte — Motor de tableros del negocio (E16)

> **AVANCE: 9 / 37 — 24,3 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md)
- Ramas: `claude/e16-motor-tableros-20261225` (documentos) y `-h2` (código, commit `a3e3e6940`, sin PR)
- Peldaño de evidencia: `TESTED` en H1.S1; el resto, sin código

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H0.S1.M1 | Inventario con 17 fallas o contradicciones | lectura de `dev` | [INVENTARIO.md](./INVENTARIO.md) |
| H0.S1.M2 | Catálogo de 78 indicadores | cruce con la semilla 23 | PASS, `evidencia/h0-cruce-catalogo.txt` |
| H1.S1.M1 | El reporte de indicadores aplica el mínimo de casos | `integrationTest --tests '*CU58Semillas*'` | falla sin el arreglo, pasa con él |
| H1.S1.M2 | La serie oculta cada punto con pocos casos y no dice cuántos eran | `integrationTest --tests '*CU98*'` | ídem |
| H1.S1.M3 | No se comparan versiones distintas | ídem | ídem |
| H1.S1.M5 | Un mes ya no se compara con un día | ídem | ídem |
| H1.S1.M6 | La pantalla de reportes no promete un archivo | `visual-reportes.e2e.ts` | 12 de 12, capturas miradas |
| H3.S1.M10 | Pieza común de documentos, en CSV (rama `-h3`) | `:plataforma:comun-archivos:check` | 39 pruebas, PASS |
| H1.S2.M1 | ADR-098 con los diez puntos de R6 | lectura | escrito, en revisión |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M4, áreas por cargo | TODO | Los permisos de E13 en `dev`. Es obligatorio antes de producción |
| H1.S2.M2 a M9 | TODO | Visto de R6 al ADR-098: define el esquema |
| H3.S1.M11, PDF | TODO | Permiso para sumar PDFBox al catálogo de versiones |
| H1.S3, H2 y el resto de H3 | TODO | Lo anterior |

## Evidencia
`evidencia/h1-s1-rojo.txt` (siete pruebas fallando antes del arreglo) y `evidencia/h1-s1-verde.txt`.
Artifact de capturas: ninguno. Se generan con el comando de arriba en `.playwright/backoffice/visual/l13/`, y todavía no hay PR ni corrida de CI donde publicarlas.

## No cubierto
- La suite completa de `auditoria` corrió antes de sumar las dos pruebas de rol real; después se corrieron las dirigidas.
- El CI no corrió. Del backoffice se corrieron las pruebas de configuración, explicaciones y tableros, no todas.
- La prueba visual usa respuestas simuladas.

## Desvíos del plan
- El cambio C1 quedó sin el filtro por área: va con H1.S1.M4.
- Se sumaron cinco microtareas por hallazgos y por pedidos de la orquestadora y de R6.

## Riesgos residuales
- **Un día oculto todavía se puede deducir** restando los otros días al total del mes. Se cierra en H1.S2.M8.
- Varios mínimos cuentan operaciones y no personas. Mismo cierre.
- `AUDITORIA_LEER` sigue abriendo todas las áreas hasta H1.S1.M4.
- La consulta del último valor por grupo u organizador ignora de quién es. Hoy nadie guarda esos valores; se corrige en H1.S2.M2.

## Decisiones y ambigüedades
- D1 a D6 rigen con la recomendación del PLAN, como provisorias, según la orquestadora. Falta la respuesta del usuario.
- Quién aprueba las metas queda abierto: E13 crea el permiso sin asignarlo.
- Corrección: informé que el reporte «baja» valores ocultos. Es una fuga latente, porque CU-58 no genera el archivo.
