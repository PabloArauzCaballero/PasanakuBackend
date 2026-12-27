# Reporte — cierre de los tableros (intermedio)

> **AVANCE: 2 / 16 — 12,5 %.** Una descartada aparte. Trabajo en curso: este reporte no es el de cierre.

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-cierre-tableros-20261227`
- Peldaño de evidencia (el más bajo de las áreas): `WRITTEN` (metas, avisos, recorrido web)

El número es bajo porque casi todo lo escrito en `auditoria` e indicadores cambió después de su última
corrida, y falta repetirla con la semilla unida (regla 30).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M2 | El expediente nuevo enlaza al anulado que reemplaza (`10ae240b5`) | `ng test` de cumplimiento | 381 pruebas en verde, `evidencia/expediente-reemplazo.txt` |
| H1.S1.M11 | Riesgos y mora: los indicadores coinciden con la consulta directa | `integrationTest` de `aportes`, `garantia`, `entregas` | 13, 7 y 5 en verde, `evidencia/riesgos-y-mora.txt` |

## A medias
### H1.S1.M1, M3, M4 — áreas por cargo, descarga CSV/PDF y archivo de CU-58
- Qué anda: escritas y subidas (`c85c087a9`, `f3b7e4374`, `147c7df38`); `auditoria` daba 141 unitarias y 216 de integración en verde.
- Qué no anda: nada conocido.
- Qué falta exactamente: repetir las pruebas de `auditoria` cuando termine el trabajo de metas, que toca los mismos archivos.
- Dónde quedó: subido en la rama.

### H1.S1.M5 y M6 — metas y avisos de umbral
- Qué anda: tres tablas en el modelo y su SQL generado; el resto se está escribiendo.
- Qué no anda: en la última corrida fallaban `MetasApiTest` y `ArquitecturaTest.laWebNoTieneReglas`, y el backoffice no compilaba (`avisos-de-umbral.ts`).
- Qué falta exactamente: terminar, poner en verde, revisar y subir.
- Dónde quedó: sin commit; el árbol de trabajo todavía no compila.

### H1.S1.M8 — retención y comisiones
- Qué anda: `RETENCION_60D` v2 sale recién a los 61 días (`0f413cf3d`); `grupos` 560 de integración en verde; la fórmula de comisiones v2 ya estaba en la semilla.
- Qué no anda: sin el ajuste de espera en `auditoria`, la retención no se publica.
- Qué falta exactamente: el ajuste está escrito con su prueba (`EsperaPorMaduracionTest`), sin commit; falta correrlo y subirlo.
- Dónde quedó: código subido salvo el ajuste.

### H1.S1.M10, M12, M13, M14, M15 — indicadores por área
- Qué anda: calculados en los servicios dueños y subidos (`c72da9952`, `0f413cf3d`), con pruebas en verde al escribirlos; 28 definiciones unidas a la semilla, sin metas.
- Qué no anda: dos casos de `CU192OperacionesRealesTest` (`nucleo-financiero`) fallan, también en una copia limpia de `5465b0596`. No están `TICKETS_ABIERTOS`, `PRIMERA_RESPUESTA_TICKET`, `REQUERIMIENTOS_VENCIDOS`, `AVISOS_COMERCIALES_ABIERTOS` ni `CLICS_EN_ENLACES`.
- Qué falta exactamente: repetir las pruebas con la semilla unida. `CLICS_EN_ENLACES` espera a E9; `REQUERIMIENTOS_VENCIDOS` necesita que el dueño decida si el cálculo automático puede contar requerimientos.
- Dónde quedó: subido; compila.

### H1.S1.M16 — Sistemas y Dirección
- Qué anda: el backoffice ofrece cada área a quien tiene `TABLERO_VER`.
- Qué no anda: el recorrido `e2e/tableros-por-area.e2e.ts` todavía no corrió.
- Qué falta exactamente: correrlo y mirar las capturas.
- Dónde quedó: escrito.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M7 | TODO | Nada externo: valor en curso, solo cantidades. |
| H1.S1.M9 | DESCARTADO | Se escribe con el primer desglose. |

## Evidencia
`evidencia/expediente-reemplazo.txt`, `evidencia/riesgos-y-mora.txt`. Capturas: ninguna todavía.

## No cubierto
Nada probado con Kafka real ni con los servicios levantados. Sin capturas. Sin correr `regenerar.sh` completo ni los verificadores sobre el estado final.

## Desvíos del plan
`FamiliasVisiblesTest` se reemplazó por `AreasVisiblesTest` porque el requisito cambió (áreas por cargo). La pantalla de reportes ahora ofrece archivo, y su prueba cambió con ese requisito.

## Riesgos residuales
- Cargos que solo tienen `AUDITORIA_LEER` dejan de ver indicadores.
- Orden de despliegue: primero el cambio de base, después `auditoria`, la semilla y los temas nuevos.

## Decisiones y ambigüedades
- El archivo de CU-58 no se guarda: se vuelve a generar y solo se entrega si coincide la huella. El de datos sensibles no se entrega hasta que el dueño decida el cifrado. XLSX no se entrega.
- «Reportes en plazo» cuenta enviados o aceptados a tiempo; los nunca generados no entran. A confirmar con Cumplimiento.
- Vencido por cobrar y por pagar incluye lo que vence el día del cierre. A confirmar con Contabilidad.
