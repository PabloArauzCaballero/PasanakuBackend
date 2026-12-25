# Reporte — E3 · Saber si alguien es o fue parte de un negocio (condición 188)

> **AVANCE: 4 / 4 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e3-vinculo-con-negocio-local`, sobre `a2cdfbb8e`
- Peldaño de evidencia alcanzado: `TESTED`. Falta verlo con núcleo real, que escribe E1.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La baja guarda su fecha una vez; volver al negocio no la borra | `integrationTest --tests '*CU145Vinculo*'` | PASS |
| H1.S1.M2 | Activo, sin rol, representante legal actual, baja reciente o sin fecha → vinculado; 12 meses justos o ajeno → no; negocio inexistente → 404 | la misma | PASS; al sacar la regla de «sin fecha», falla |
| H1.S1.M3 | Solo núcleo pregunta; `meses` de 1 a 60 | `webTest --tests '*VinculoConElNegocio*'` | PASS, 3 casos |
| H1.S1.M4 | Una columna nueva, sin deriva | `deriva.sh origin/dev` | PASS |

## A medias
ninguna

## Pendiente
ninguna dentro de este plan

## Evidencia
```text
publicidad: integrationTest 408 · webTest 209 · test 131 · contractTest 23 · testBarrido 2, fallos 0 · barrido general: en verde
aplicar.sql dos veces: salida 0 y 0 · SIN DERIVA desde origin/dev (77490 objetos)
verificar_boveda, criterios, seguridad, matriz_negativa, narrativas: salida 0
```
- Artifact de capturas: ninguno: sin cambio visual

### Seguridad (regla 90.6)
- Amenaza: alguien del negocio firma la liberación de su propio retiro.
- Control: `VinculosConElNegocio`; la consulta solo la acepta de `SERVICIO_NUCLEO_FINANCIERO`.
- Prueba: `VinculoConElNegocioWebTest` (401 y 403) y `CU145VinculoConElNegocioTest` con el rol real de la base.
- Riesgo residual: el de abajo.

## No cubierto
- La llamada desde núcleo y el rechazo de la firma (E1).

## Desvíos del plan
ninguno

## Riesgos residuales y deuda
- No detecta a los beneficiarios finales, que están por documento, ni a un representante legal ya reemplazado: no se guarda cuándo dejó de serlo.
- Las bajas anteriores a esta columna no tienen fecha: esas personas cuentan como vinculadas siempre.

## Decisiones y ambigüedades
| Pregunta | Supuesto tomado | A quién |
|---|---|---|
| ¿La condición 188 alcanza a beneficiarios finales y a representantes legales anteriores? | Va en la condición 190 (E7), dentro de `VinculosConElNegocio` | resuelto por la orquestadora |
| Número de contrato | hoy dice 4.2.0; F1 fijó 5.1.0, porque antes entra 5.0.0 de E16. Se cambia al unir con esa versión | resuelto |
