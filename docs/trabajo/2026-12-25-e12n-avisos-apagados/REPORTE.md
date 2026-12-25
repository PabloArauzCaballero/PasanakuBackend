> **AVANCE: 4 / 5 — 80 %.**

# Reporte — Que salgan los avisos que estaban apagados (E12 · condición 96)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h14`, encima de `-h10` y de `-h13` (#1083) · Peldaño: `TESTED` contra dobles
- **Todavía no salen:** faltan los campos nuevos que E11 agrega en `grupos` y `entregas`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | «El grupo se completó», con el nombre, los cupos y la fecha en que arranca | `CU80GrupoYEntregaTest` | PASS |
| H1.S1.M2 | «¡Te tocó la bolsa!», con el importe solo dentro de la app y en el correo | `CU80GrupoYEntregaTest` | PASS |
| H1.S1.M3 | Retirada la consulta a otros servicios y el aviso de sorteo | `verificar_criterios.py` | PASS |
| H1.S1.M4 | Un control que falla si un aviso activo no tiene quien lo mande | `CatalogoConEmisorTest` | PASS |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M5 | TODO | La rama `-h13` de E11 con los campos nuevos |

## Lo que encontró el control
De los avisos activos del catálogo, **26 no los manda nadie**. El detalle, con lo que le falta a cada uno, está en
`CatalogoConEmisorTest`. Los que más importan: mora aplicada, sanción, respuesta a un reclamo, cambio de tarifas,
cambio de teléfono e ingreso desde un teléfono nuevo.

## Evidencia
```text
servicio pruebas fallos errores salteadas
notificaciones 535 0 0 0
identidad 1035 0 0 0
garantia 518 0 0 0
entregas 484 0 0 0
aportes 653 0 0 0
```
- **Dinero (regla 91.6).** No mueve ni calcula importes.
- **Seguridad (regla 90).** Sin importes en la pantalla bloqueada, sin número de cuenta y sin datos de otras personas. Sin enlaces para entrar.
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- Los eventos reales y el dueño apagado. Kafka guarda el evento y el grupo lee desde el principio, pero no se ejercitó.

## Desvíos del plan
- Se borraron tres clases de prueba (`CU80AvisosConsultadosTest`, `EntregasYSaldoParaAvisosPorHttpTest` y la del oyente). Probaban la
  consulta retirada, que nunca se encendió. Los criterios de CU-80 se reemplazaron por los nuevos.
- Las pruebas de la cadena de respaldo usan ahora el camino nuevo, con las mismas comprobaciones.

## Riesgos residuales
- `RecordatoriosDeAportes` (cuota por vencer y vencida) sigue apagado por el mismo motivo: consulta una ruta que `aportes` no
  tiene. El control no lo señala porque el emisor existe.

## Decisiones y ambigüedades
- El evento trae lo mínimo en vez de consultar: preferencia de la orquestadora, acordado con E11.
- El aviso de sorteo se retira por indicación de E11. Su tipo sigue en el catálogo, sin uso.
