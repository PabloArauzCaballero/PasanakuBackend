# ERP comercial — qué estaba propuesto, qué existe y qué falta

Leído en `dev` (`d3d7f9ca5`) y en las ramas de E1, E7, E8 y E11 el 2026-12-25. **Nada de esto se ejecutó**: son lecturas de
código, base y documentos (peldaño `DISCOVERED`).

## 1. Lo que los documentos ya proponían

| Propuesta | Dónde | Estado hoy |
| --- | --- | --- |
| «**ERP financiero completo**»: plan de cuentas con jerarquía, centros de costo, presupuestos, activos, cuentas por pagar y cobrar, cierre y estados financieros | `docs/implementation/plan-de-implementacion.md` §0.3 (respuesta del usuario, 2026-08-14) | Servidor escrito; las pantallas cubren una parte (§2) |
| «Un **contable esencial**, no un ERP completo» | `docs/Flujo funcional · usuario administrador.md` §6 | **Contradice** a la fila de arriba. Manda la respuesta del usuario, y el pedido de hoy la confirma. Este texto se corrige |
| Todo sobre `apps/backoffice`, sin otra aplicación | mismo plan, §0.2 | Vigente |
| Un solo libro: «cada tabla nueva que mueve dinero termina, **sin excepción**, generando un `asiento_contable`» | `docs/entidades/13_contabilidad_erp.md` | **No se cumple**: ningún documento del ERP genera asiento (§3) |
| `erp` usa el asiento del núcleo, no escribe el suyo | `docs/planes/18` ficha 5A | Se respeta |
| Quien registra o aprueba una factura no la paga | `13_contabilidad_erp.md`, R-CTB-05 | En la base, sí. En pantalla, nadie puede pagar (§3) |
| Editar y anular orden, tercero, presupuesto y activo, con asiento en la baja | `docs/Flujo de pantallas · backoffice administrador.md`, tabla de recursos | No existe ninguna de esas operaciones |
| Asiento recurrente (alquiler, sueldos) por plantilla | `13_contabilidad_erp.md` | Solo se valida una plantilla; no se crea ni se corre |
| Centro de costo para medir una campaña | `13_contabilidad_erp.md` | El tipo `CAMPANA` existe; nada lo usa |
| Tablero de **Alianzas**: negocio, rubro, estado, campañas, conversión, ventas y comisión | `docs/Views/Maqueta-Crecimiento/backoffice/alianzas.html` | Maqueta, sin construir |
| «Comercial y riesgo separados: quien tiene meta de venta no aprueba límites» | `Maqueta-Crecimiento/README.md`, decisión 12 | Sin construir. Se toma como regla |
| El negocio, su contrato y su estado viven en `publicidad`; sin servicio nuevo | ADR-057 y ADR-065 (aceptadas) | El negocio, sí. El contrato no tiene tabla |
| Contrato tipo con comercios: comisión, forma de cobro, vigencia | `docs/poder-de-compra/contrato-tipo-comercio.md` | Borrador, con decisiones de negocio abiertas |
| Rol `COMERCIAL`: «ejecutivo comercial para alta de empresas y alianzas» | semilla de roles | Existe con dos permisos: ver su tablero y administrar el tarifario |

Seguimiento de contactos, tareas y metas comerciales: **no estaban propuestos** en ningún documento. Los trae este pedido.

## 2. Qué se puede hacer hoy desde la pantalla

| Área | El servidor permite | La pantalla permite |
| --- | --- | --- |
| Períodos | Abrir ejercicio, cerrar mes | Ver y cerrar. No abre un ejercicio |
| Presupuesto | Crear, aprobar, listar | Solo ver |
| Proveedores | Dar de alta | Nada; tampoco hay listado en el servidor |
| Órdenes de compra | Crear, aprobar, listar | Ver y aprobar. No crea |
| Facturas de proveedor | Registrar, pagar, listar | Ver y pagar (con el problema de §3). No registra |
| Cuentas por cobrar | Abrir, cobrar, listar | Ver y cobrar. No abre |
| Activos | Depreciar, listar | Ver y depreciar. No hay alta ni baja, ni en el servidor |
| Balance y resultados | Generar y descargar | Sí, pero fuera del menú |
| Estado de cuenta de un cliente, vencidos por antigüedad, nota de crédito, pérdida por incobrable | No existe | No existe |
| Bancos de la empresa, posición de caja, conciliación propia | No existe. Hay conciliación de la custodia de los usuarios, que es otra plata | No existe |
| Mayor por cuenta, sumas y saldos | No existe en `dev`; E11 trae libro de asientos y control | En rama de E11 |
| Seguimiento comercial, contrato, tareas, metas | No existe | No existe |

En publicidad: «Anunciantes», «Socios», «Campañas» y «Liquidación». En rama: E7 agrega alta completa, paquetes y accesos; E8,
la factura con una línea por campaña y su cuenta por cobrar, **apagada** hasta tener el plazo de pago.

## 3. Problemas encontrados leyendo

| # | Problema | Dónde | Entrega |
| --- | --- | --- | --- |
| 1 | **Ningún documento del ERP llega a la contabilidad.** Emite 14 eventos y nadie los consume. El balance y el cierre del mes salen sin compras, pagos, cobros ni depreciación | `ConsumidorDeAsientosKafka` no escucha ningún tema `erp` | 1 y siguientes |
| 2 | **Nadie puede pagar una factura desde la pantalla.** La ruta de compras exige `CONTABILIDAD_ERP_COMPRAS`, que en la semilla solo tiene CONTABILIDAD; pagar exige `CONTABILIDAD_ERP_PAGAR`, de TESORERIA y FINANCE_MANAGER. Y tener los dos lados está prohibido | `contabilidad.routes.ts`, `10-roles-y-permisos.sql` | 1 |
| 3 | El pago a un proveedor no controlaba su moneda contra la de la factura | `CU103FacturaDeProveedor.pagar` | **Corregido** en #1013 (R-CTB-12) |
| 4 | El tope de una orden se controlaba por factura y no por el total | `CU103FacturaDeProveedor.registrar` | **Corregido** en #1013 (R-CTB-13) |
| 5 | Una factura registrada sin aprobar **no se puede aprobar nunca**; quien la carga es quien la aprueba | informe `carril-3D-erp.md`, hueco 3 | 1 |
| 6 | Dos personas distintas para una orden de compra y para un presupuesto | `CU102AltaDeTercero.aprobarOrden`, `CU101Presupuestar.aprobar` | Orden: **corregido** en #1013 (R-CTB-14). Presupuesto: 5 |
| 7 | El gasto se suma al presupuesto de **todas** las áreas que tengan esa cuenta en ese mes | `PresupuestoRepositorio.ejecutar` | 5 |
| 8 | Una deuda vencida no se puede dar por perdida; solo puede nacer así | informe `carril-3D-erp.md`, hueco 4 | 2 |
| 9 | Pagar o cobrar es una anotación: no guarda número de operación ni se compara con el banco | `pago_a_proveedor`, `cobro_cuenta_por_cobrar` | 1, 2 y 4 |
| 10 | La cuenta por cobrar de publicidad nace sin cliente: el anunciante y el tercero no están enlazados | E8, `CuentaPorFacturaDePublicidad` | 2 |
| 11 | El mes se puede cerrar con documentos sin asiento o días sin conciliar | `contabilidad-y-cierre.yaml`, huecos | 6 |

Descartado: el cobro repetido **no** se duplica dentro de la vigencia de la clave. `erp` tiene encendido el filtro que guarda la
respuesta por `Idempotency-Key` (`application.yml`). Le falta la segunda barrera en la base, que sí tiene el pago a proveedor.

## 4. Lo que falta en el plan de cuentas

No hay cuenta para: el banco propio de la empresa, el crédito fiscal IVA de las compras, el saldo a favor de clientes, los
incobrables, ni los gastos de marketing. IVA e IT están cargados con la nota «verificar vigencia con el área tributaria».
Los orígenes de asiento tampoco alcanzan: hay `FACTURA_PROVEEDOR`, `COBRO_CXC` y `DEPRECIACION_ACTIVO`; faltan el pago a
proveedor, la factura a un cliente, la nota de crédito, el incobrable y el alta y la baja de un activo.
