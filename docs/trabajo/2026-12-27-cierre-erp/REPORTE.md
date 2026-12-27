> **AVANCE: 7 / 7 — 100 %.** La tarea del freno de un negocio pasó a la sesión de los vínculos.

# Reporte — Cierre del ERP

- Fecha: 2026-12-27 · Rama: `claude/f1-cierre-erp-20261227` · Plan: `PLAN.md`

## Completado
| Tarea | Qué queda | Prueba |
|---|---|---|
| M49 | La alarma de hechos sin asentar falla si le falta el parámetro de minutos | `*AlarmaHechosSinAsentar*`: 1 de 3 en rojo sin el cambio |
| M50 | El ensayo provoca y apaga el incidente de `ALR-59` | `ensayo_alarmas.sh`; con la alarma a ciegas, falla |
| M55 | Cobrar cero tiene su código (`AP-CU104-09`); al pagar se mira el importe | `CU104*`, `CU103*`: 2 en rojo sin el cambio |
| M54 | El archivo de la factura, con sus P3 | `CU212ArchivoDeFacturaTest` |
| S3.M5 | La ficha de la factura muestra su asiento, o que todavía no tiene | pruebas de la pantalla |
| M31 | La corrección de publicidad baja la cuenta con una nota y su asiento inverso. Mientras la nota no entra, la cuenta no se cobra (`AP-CU104-10`, R-CTB-59) | `CU104NotaDeCreditoTest`, `CU104CorreccionDePublicidadTest` (3 de 4 en rojo sin la protección), `CU114FacturaPorKafkaTest` |
| M53 | La cuenta bancaria del proveedor: cifrada, enmascarada, entre dos personas y con espera (R-CTB-60) | `CU102CuentaDeProveedorTest`, `CU103PagoConCuentaNuevaTest`, `CuentaDeProveedorWebTest`, `cuentas-de-proveedor.spec.ts` |

## Dinero (M31 y M53)
- **Asiento de la nota:** Debe ingreso, Haber por cobrar, en la moneda de la cuenta y con la fecha en que se emitió. Los cobros y la cuenta no se tocan.
- **Idempotencia:** la nota lleva el identificador de la corrección. Repetida, en serie o seis veces a la vez, deja una nota y un hecho.
- **Conciliación:** factura, corrección y nueva factura, por un broker real, dejan el total por cobrar una sola vez. El evento lo publica la prueba con la carga del pacto; no se corrió el proceso de publicidad.
- **Cobro que se cruza con la corrección:** la nota espera, la cuenta no recibe más cobros, y al anular ese cobro el mismo mensaje entra.
- **Pagos y cuenta nueva:** volver a cargar un pago mal cargado no espera hasta el importe que ya había salido, si fue antes del cambio. Quien propuso o confirmó la cuenta vigente no autoriza sus pagos. Rige en el servicio y en la base.
- **Redondeo:** no hay; los importes llevan dos decimales y otro se rechaza.

## No cubierto
- Las pantallas se probaron contra un doble del servidor, no en un navegador con el entorno completo.
- La tarea del freno de un negocio (E7), que tomó la otra sesión.

## Decisiones y ambigüedades
- **Contabilidad** decide la espera antes de pagar en una cuenta nueva (`ERP_ESPERA_CUENTA_PROVEEDOR`) y qué se hace con un saldo a favor del cliente.
- **Quién puede leer el número entero** de una cuenta para hacer la transferencia: hoy ninguna ruta lo devuelve.
- Un proveedor sin cuenta cargada se sigue pagando. La primera cuenta también espera.
- **Para la sesión de roles:** evaluar si cargar cuentas de proveedor y pagar deben ser permisos incompatibles. Acá no se tocó `par_incompatible`; el control es por proveedor.

## Riesgos residuales
- `ERP_LLAVE_CIFRADO_CUENTAS` no se rota todavía: lo cifrado solo se lee con la misma llave. Cada fila guarda su versión para poder hacerlo.
- Una corrección que no entra queda en `aportaya.publicidad.factura_publicidad_corregida.DLT` y alguien tiene que reprocesarla. `erp.correccion_de_publicidad` sin su nota dice cuáles son y desde cuándo.

## Despliegue
1. `sql/aplicar.sql`. 2. `nucleo-financiero`. 3. `erp`. 4. `publicidad`. 5. `backoffice`.
- Obligatorias: `ERP_ARCHIVOS_USUARIO` y `ERP_ARCHIVOS_CLAVE`. Opcionales: `ERP_LLAVE_CIFRADO_CUENTAS` y `ERP_ESPERA_CUENTA_PROVEEDOR`; vacías, las cuentas de proveedor responden 503 y el resto anda.
- `erp` escucha `aportaya.publicidad.factura_publicidad_corregida` solo con `ERP_FACTURAS_PUBLICIDAD_HABILITADO=true`, que sigue apagado.
