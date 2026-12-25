> **AVANCE: 1 / 8 — 12,5 %.**

# Reporte — Quién es o fue parte de un negocio (condición 190)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e7-kyp-proveedores-20261225`
- Peldaño de evidencia alcanzado: `TESTED` en el registro de representantes; el resto es diseño, sin código.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M2 | Cada representante legal reemplazado queda registrado, lo escribe la base en el mismo cambio, no se borra, y esa persona no decide sobre el negocio | `:servicios:publicidad:integrationTest` | PASS, `CU143RepresentanteReemplazadoTest` |

## A medias
ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M1 | TODO | Que se una la rama de E18: la comparación se apoya en la suya (R4) |
| H1.S1.M3 | TODO | M1, y la operación `consultarVinculoConElNegocio` de E3 subida |
| H1.S1.M4 | TODO | Lo mismo que M3 |
| H1.S1.M5 | TODO | Lo anterior, más el puerto de E1 en `nucleo-financiero` |
| H1.S1.M6 | TODO | M3 |
| H1.S1.M7 | TODO | Saber qué cargos van a firmar, con el puerto de E1 |
| H1.S1.M8 | TODO | Nada; va con M3, para describir el flujo entero |

## Evidencia
```text
$ gradlew :servicios:publicidad:{check,integrationTest,contractTest} :plataforma:comun-pruebas:testBarrido
  -> una falla: un archivo de prueba llegó a 300 líneas. Se movió la prueba a su archivo y pasaron testBarrido y las pruebas del cambio.
$ psql -f sql/aplicar.sql   (dos veces)   -> 0 · 0; humo sin FALLA
```
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- El cambio de representante con servicios reales, y TEST.
- Todo lo pendiente: no hay código que probar.

## Desvíos del plan
- R4 encontró que el primer diseño suponía recuperable el número de documento, y no lo es. Se rehízo el punto 2 y se agregaron pruebas.
- La columna se llama `representante_id` y no `usuario_id`: con ese nombre la base la restringía a la propia persona y la regla no la habría visto.

## Riesgos residuales
- **Requisito declarado para PRODUCCIÓN:** un representante reemplazado antes de este cambio y antes de su primer control en listas no se puede recuperar.
- Una designación equivocada deja a esa persona fuera de las decisiones de ese negocio para siempre, sin forma de aclararlo (P3 de R4).
- Hasta hacer M1 y M3, a un dueño reemplazado se lo reconoce solo por el nombre.

## Decisiones y ambigüedades
Están en el plan («Decisiones»). Provisoria, a confirmar por Cumplimiento: quien no tiene documento cargado firma solo con una declaración vigente.
