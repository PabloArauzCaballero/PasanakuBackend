> **AVANCE: 7 / 8 — 87,5 %.**

# Reporte — Derechos sobre datos personales (CU-07), octava tanda

- Fecha: 2026-12-29 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-personas-octava-20261228`, con la séptima (`ed537ea0e`)
- Peldaño: TESTED en local. No se probó contra un servidor levantado. Falta la revisión de otra persona.
- El avance es el de este plan. La ejecución del borrado (248) **no** está en él y no tiene código.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Fuentes traídas y generados al día | `verificar_boveda.py` | TODO OK |
| H1.S1.M2 | El esquema aplica dos veces sobre la misma base | `sql/aplicar.sql` ×2 | salida 0, sin errores |
| H1.S1.M3 | Pruebas de auditoría | `:servicios:auditoria:test`, `integrationTest` (CU07, AtenderDerechos), `webTest` | 147, 30 y 187; 0 fallas |
| H1.S1.M4 | El control falla si se quita el arreglo | sin las dos comprobaciones de «otra persona» en el servicio | 1 de 30 en rojo; restaurado |
| H1.S1.M5 | Backoffice | build y `ng test` de `rutas/cumplimiento` y `nucleo` | compila; 932 de 932 |
| H1.S1.M6 | App | `flutter analyze`; `flutter test` de mis datos, perfil, unidad, navegación e identidad | sin avisos; 942 pasan, 12 fallan (ver abajo); ninguna es de mis datos |
| H1.S1.M8 | Diseño del borrado en su versión 3 | `verificar_boveda.py` | 0 |

Además: `dart format` en 0. Cierre sobre la unión final (contrato de auditoría 1.4.0, generados al día): `testClasses`,
`spotlessCheck`, `test` y `webTest` de auditoría, `testBarrido`, los `verificar_*.py` y el control de frontend en 0.

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M7 | TODO | Una revisora que no haya escrito los cambios |

## Evidencia
- Capturas de la app: 30 generadas en tres anchos y dos temas (doble del servidor, datos sintéticos); miradas 18. No se versionan.
- Las 12 fallas de la app: 10 son diferencias de imagen en la Mac contra referencias de Linux (`nota_de_custodia_visible`,
  `motivo_de_salida_en_ingreso`, `h4_ci_icono_visual`, `componentes_de_fase`) y 2 de `recuperacion_asistida`, que sola pasa 10 de 10.
  La rama no cambia esos archivos ni esas pantallas. No se corrieron sobre la séptima sola.

## No cubierto
- Todo junto en un servidor, Kafka y un teléfono real.
- La integración de auditoría, la app y el backoffice se corrieron antes de unir `ed537ea0e`, que no toca auditoría ni las pantallas.
- El recorrido visual de Playwright del backoffice no se volvió a correr después de unir la séptima.
- La comprobación por imagen en Linux (la hace CI).

## Desvíos del plan
- Se sumó H1.S1.M8.

## Riesgos residuales
- Un borrado aprobado queda «en proceso» hasta que exista la 248. El diseño (condición 5) pide no habilitar la 247 antes.

## Decisiones y ambigüedades
| Tema | Supuesto tomado | A quién confirmar |
|---|---|---|
| La «segunda parte» (ejecutar el borrado, 248) | No se escribió: este plan y el anterior la dejan fuera, para después de TEST | Dueño |
| Plazo de 15 días hábiles y qué se conserva | Lo que ya dice el catálogo | Legal |
| Registro de las descargas del padrón | No se construyó nada | Dueño |
