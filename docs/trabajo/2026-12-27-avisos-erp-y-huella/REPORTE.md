> **AVANCE: 8 / 10 — 80 %.** Dos tareas bloqueadas. «Tareas por rol» y la matriz de autorización siguen en rojo en esta
> rama por la segunda aprobación de compras, que se arregla en la sexta tanda.

# Reporte — avisos de ERP, huella de documento y salida de plata

- Fecha: 2026-12-27 · [PLAN.md](./PLAN.md) · Rama: `claude/f1-cierre-erp-20261227`
- Peldaño: `TESTED`. Las pantallas, además, miradas en navegador contra un doble del servidor. Nadie lo revisó.

## Completado
| Tarea | Qué queda | Prueba |
|---|---|---|
| H1.S1.M1 | Confirmar la cuenta de un proveedor pide el número entero; se compara en el servicio y no se devuelve (`AP-CU102-15`) | `CU102CuentaDeProveedorTest`, `CuentaDeProveedorWebTest` |
| H1.S1.M2 | El motivo o el nombre del banco con el número se rechazan (`AP-CU102-16`) | `CU102CuentaDeProveedorTest` |
| H1.S1.M3 | Cada pago guarda a qué cuenta del proveedor salió | `CU103PagoConCuentaNuevaTest` |
| H1.S2.M1 | La pantalla pide el número, con el error junto al campo y lo escrito intacto | `cuentas-de-proveedor.spec.ts`; 6 capturas miradas |
| H2.S1.M1 | kyc cuenta los documentos que no puede comparar y las comparaciones por resultado | `ControlDeHuellasTest` |
| H2.S1.M2 | `ALR-73`, con su procedimiento | contratos de alarmas, `test_avisos.py` |
| H2.S1.M3 | Propuesta de recálculo, entregada a quien coordina | — |
| H3.S1.M3 | La pantalla de Cumplimiento ya no arrastra la descarga de otro cargo | `tareas-por-rol.spec.ts`, `documentos-para-cumplimiento.spec.ts`, `coincidencias.e2e.ts` 7/7 |

## A medias
ninguna

## Pendiente
| Tarea | Estado | Qué lo destraba |
|---|---|---|
| H3.S1.M1 | BLOQUEADO | Quien coordina decide dónde va esa nota |
| H3.S1.M2 | BLOQUEADO | Permiso para encender retiros en una pila local desechable, y un negocio con una venta |

## Evidencia
- `evidencia/01-pruebas.txt` y `evidencia/02-salida-de-plata.txt`. Capturas: no versionadas.

## No cubierto
- Pantallas y ERP sin pila completa; `ALR-73` no se disparó contra un Prometheus real.
- La pantalla de Cumplimiento sobre negocios no tuvo captura nueva: usa el mismo componente que la de coincidencias.
- No se corrió la regresión de los demás módulos.

## Desvíos del plan
- Tarea agregada H3.S1.M3.

## Riesgos residuales
- Los pagos anteriores quedan sin cuenta anotada.

## Decisiones y ambigüedades
- **Quien coordina:** «cuenta usada» de un pago vuelto a cargar = la del reemplazado.
- **Cumplimiento:** qué nivel de verificación se le exige al representante.
- **Dueño:** monto del tope de compras y quiénes llevan el cargo `DIRECCION`.

## Despliegue
1. `sql/aplicar.sql` (una columna nueva, aditiva). 2. `kyc`. 3. `erp` y `backoffice` **juntos**: `erp` 2.0.0 exige el número
al confirmar. 4. Reglas de alerta.
