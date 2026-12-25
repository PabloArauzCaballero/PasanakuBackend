> **AVANCE: 3 / 3 — 100 %.**

# Reporte — La edad del atraso del outbox no puede dar NaN (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225` · Revisa: R3
- Peldaño de evidencia alcanzado: `TESTED`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Causa reproducida: el medidor da NaN cuando se recolecta el `Relevo` temporal de la prueba. En un componente de Spring no pasa | ensayo con recolección forzada | NaN en la prueba; un número tras 20 recolecciones como componente |
| H1.S1.M2 | `Relevo` sostiene el valor con referencia fuerte; la prueba fuerza la recolección | `:plataforma:comun-mensajeria:test :plataforma:comun-mensajeria:integrationTest` | 38 y 26 pruebas, 0 fallas |
| H1.S1.M3 | Los demás medidores del producto, revisados en el código | búsqueda de `.gauge(` y `Gauge.builder` en `src/main` | ninguno pierde su valor en producción |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
[sin el cambio, con System.gc()] sinBrokerNoToma FAILED · Expecting actual: NaN to be greater than or equal to: 0.0
[el mismo Relevo registrado como componente de Spring, 20 recolecciones] PASS
[con el cambio, con System.gc()] BUILD SUCCESSFUL
```
- **En producción la métrica no desaparecía:** `Relevo` es un componente único que Spring mantiene vivo mientras el
  servicio corre. El rojo era de la prueba, que lo creaba y lo soltaba.
- Los otros medidores guardan su valor en un campo de un componente: cinco tareas de grupos, y las de tarifas,
  notificaciones, inversiones, la verificación de colas muertas, el estado del broker y la lista de revocaciones. La
  reconciliación de grupos ya usaba referencia fuerte.
- Artifact de capturas: ninguno: sin cambio visual

## No cubierto
- Solo se ensayó con Spring el `Relevo`; los demás se revisaron leyendo el código.
- Las pruebas de grupos y notificaciones que leen un medidor pasaron con una recolección forzada, pero dependen de que la
  variable local siga viva. No se cambiaron.

## Desvíos del plan
ninguno

## Riesgos residuales
- `pendientes` y `fallidos` siguen con referencia débil al `Relevo`: sostenerlo entero retendría la conexión. Consultan la
  base al leerse y dan NaN si esa consulta falla.

## Decisiones y ambigüedades
- `Relevo` quedaba en 301 líneas, sobre el tope de 300: la medición de la edad pasó a `EdadDelAtraso`, sin cambiar qué mide.
- Se siguió el patrón de `ReconciliacionDeCuotasDePeriodos` (`strongReference(true)`).
