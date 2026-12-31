> **AVANCE: 11 / 13 — 84,6 %.** Una tarea descartada y una bloqueada entonces: el recorrido de la salida de plata, hecho el 2026-12-30 (28/28); el estado vigente es el del PLAN.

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
| H2.S1.M2 | `ALR-78`, con su procedimiento | contratos de alarmas, `test_avisos.py` |
| H2.S1.M3 | Propuesta de recálculo, entregada a quien coordina | — |
| H3.S1.M3 | La pantalla de Cumplimiento ya no arrastra la descarga de otro cargo | `tareas-por-rol.spec.ts`, `documentos-para-cumplimiento.spec.ts`, `coincidencias.e2e.ts` 7/7 |

| H4.S1.M1 | La base trae cargado el tope de Bs 10.000 (decisión del dueño, 2026-12-27); volver a sembrar no inserta ni pisa | `CU103TopeSembradoTest`; `aplicar.sql` y `sembrar.sql` dos veces sobre una base vacía: una sola fila |
| H4.S1.M2 | 9.999,99 lleva una aprobación; 10.000,00 lleva dos | `CU103TopeSembradoTest` |
| H4.S1.M3 | Las compras de un proveedor en siete días que juntas llegan al tope piden la segunda | `CU103SegundaAprobacionTest` |

## A medias
ninguna

## Pendiente
| Tarea | Estado | Qué lo destraba |
|---|---|---|
| H3.S1.M1 | DESCARTADO | Se resuelve con el tope cargado (decisión de quien coordina) |
| H3.S1.M2 | BLOQUEADO | Confirmar el dictamen que exige el arranque en la pila desechable; armar la pila con una venta |

## Evidencia
- `evidencia/01-pruebas.txt` y `evidencia/02-salida-de-plata.txt`. Capturas: no versionadas.

## No cubierto
- Pantallas y ERP sin pila completa; `ALR-78` no se disparó contra un Prometheus real.
- La pantalla de Cumplimiento sobre negocios no tuvo captura nueva: usa el mismo componente que la de coincidencias.
- No se corrió la regresión de los demás módulos.

## Desvíos del plan
- Tarea agregada H3.S1.M3.

## Riesgos residuales
- Los pagos anteriores quedan sin cuenta anotada.

## Decisiones y ambigüedades
- **Quien coordina:** «cuenta usada» de un pago vuelto a cargar = la del reemplazado.
- **Cumplimiento:** qué nivel de verificación se le exige al representante.
- **Dueño:** quiénes llevan el cargo `DIRECCION`. El monto ya está decidido.
- **Supuesto:** «partir la compra» son las facturas del mismo proveedor en siete días corridos (la ventana que el sistema ya usaba para avisar).

## Despliegue
1. `sql/aplicar.sql` (una columna nueva, aditiva) y `sql/60_semillas/sembrar.sql` (sin esto no hay tope). 2. `kyc`. 3. `erp` y `backoffice` **juntos**: `erp` 2.0.0 exige el número
al confirmar. 4. Reglas de alerta.

## Actualización 2026-12-30 (recorridos2)
H3.S1.M2 (salida de plata): HECHO en la pila desechable (28/28), ver evidencia/03. Las secciones de arriba son del cierre anterior.
