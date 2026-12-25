> **AVANCE: 6 / 6 — 100 %.**

# Reporte — Que salgan los avisos que estaban apagados (E12 · condición 96)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h14`, unida a #1097 (`01a4a6094`), #1089 de E11 (`11ef9ac60`) y a la `-h17` · Peldaño: `TESTED`
- **Salen cuando #1089 esté desplegado.** El de reparto sale cuando entre la rama de E11 que lo publica

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | «El grupo se completó», con el nombre, los cupos y la fecha en que arranca | `CU80GrupoYEntregaTest` | PASS |
| H1.S1.M2 | «¡Te tocó la bolsa!», con el importe solo dentro de la app y en el correo | `CU80GrupoYEntregaTest` | PASS |
| H1.S1.M3 | Retirada la consulta a otros servicios y el aviso de sorteo | `verificar_criterios.py` | PASS |
| H1.S1.M4 | Un control que falla si un aviso activo no tiene quien lo mande | `CatalogoConEmisorTest` | PASS |
| H1.S1.M5 | Con `grupos` y `notificaciones` reales: publicado con `notificaciones` apagado, el aviso llega al encenderlo aunque `grupos` ya no esté; publicado dos veces, sale uno | recorrido, ver Evidencia | PASS |
| H1.S1.M6 | «Te llegó plata que faltaba de tu bolsa» y «Te devolvimos plata que aportaste», en el saldo de la app | `LecturaDeMovimientosTest` | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Lo que encontró el control
De los avisos activos del catálogo, **26 no los manda nadie**. El detalle, con lo que le falta a cada uno, está en
`CatalogoConEmisorTest`. Los que más importan: mora aplicada, sanción, respuesta a un reclamo, cambio de tarifas,
cambio de teléfono e ingreso desde un teléfono nuevo.

## Evidencia
```text
servicio pruebas fallos errores salteadas
notificaciones 542 0 0 0
grupos 833 0 0 0
entregas 494 0 0 0
garantia 518 0 0 0
identidad 1040 0 0 0
aportes 654 0 0 0
```
Barrido de todos los módulos y controles de la bóveda: 0. Esquema dos veces desde `dev` y desde `test`: diferencia 0.
Recorrido con servicios reales ([salida](./evidencia/recorrido-servicios-reales.txt)):
```text
notificaciones apagado, grupos publica 2 hechos      avisos: 0
grupos apagado, se enciende notificaciones           GRUPO_COMPLETO 2 avisos, 2 personas · PASANAKU_TERMINADO 2 avisos, 2 personas
grupos publica lo mismo otra vez                     igual
```
- **Dinero (regla 91.6).** No mueve ni calcula importes.
- **Seguridad (regla 90).** Sin importes en la pantalla bloqueada, sin número de cuenta y sin datos de otras personas. Sin enlaces para entrar.
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- En el recorrido los hechos se escribieron en el outbox de `grupos` con el ejemplo de cada pacto; no se recorrió un pasanaku entero hasta
  cerrarlo. «Te acreditamos tu turno» no entró en el recorrido.
- El reparto se probó con un doble declarado: E11 lo publica en otra rama. Abre los movimientos; cuando esa rama entre tiene que abrir
  `/pasanaku/repartos`, que hoy la app no tiene.
- De los pagos sin aplicar (E6, #1079) se comparó el pacto real con el doble: mismos campos. Falta unirlo.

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
