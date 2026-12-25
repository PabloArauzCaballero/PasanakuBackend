# Catálogo propuesto (E16)

**Dirección y Auditoría ven todas las áreas**; la columna «Área» dice qué cargo lo ve además de ellas.
Estado: **igual** (ya existe) · **v2** (existe y cambia de fórmula: sube la versión) · **nuevo** · **espera** (depende de otra sesión).

Reglas para todos: el dinero sale del mayor, por moneda y sin convertir. Los importes que no son del mayor
(deuda, facturas, presupuesto) lo dicen en su nombre. Sin dato se muestra el motivo. Un desglose con menos de 5
**personas distintas** se oculta, y también el siguiente más chico si el oculto se pudiera deducir restando (ADR-098).

## Finanzas y tesorería — dueño: Tesorería

| Código | Fórmula en palabras | Fuente | Estado |
|---|---|---|---|
| SALDO_CARGADO | Lo que la gente cargó, sin lo devuelto | mayor | v2: todas las monedas |
| SALDO_RETIRADO | Lo que la gente retiró, sin la comisión ni lo devuelto | mayor | v2, espera el asiento de E1 |
| DINERO_DE_CLIENTES | Lo que se debe a personas, grupos y fondo de garantía al cierre (cuentas 2.1.01 a 2.1.03) | mayor | nuevo |
| DINERO_EN_CUSTODIA | Saldo de la cuenta de custodia al cierre (1.1.01) | mayor | nuevo |
| DINERO_POR_LIQUIDAR | Lo cobrado que va en camino a la custodia (1.1.02) | mayor | nuevo |
| DIAS_EN_CAMINO | Días desde que entró lo más viejo que sigue en 1.1.02; sale primero lo que entró primero | mayor | nuevo |
| NEGATIVO_PERSONAS, _GRUPOS, _FONDO, _SIN_IDENTIFICAR, _NEGOCIOS | Por cuánto quedó en negativo cada cuenta ajena; solo se dibuja si pasa | mayor | nuevo |
| DEUDA_AL_FONDO | Lo que los morosos le deben al fondo de garantía (1.2.02) | mayor | nuevo |
| DINERO_DE_NEGOCIOS | Lo que se les debe a los negocios (2.3.02) | mayor | nuevo |
| COBERTURA_DE_CUSTODIA | Custodia más lo que va en camino, dividido todo lo ajeno: clientes, saldos sin identificar y negocios | mayor | nuevo |
| APORTES_COBRADOS | Aportes que entraron a los grupos | mayor | nuevo |
| ENTREGADO_A_PARTICIPANTES | Fondo entregado | mayor | nuevo |
| TRANSFERIDO_ENTRE_PERSONAS | Transferencias entre personas | mayor | nuevo, espera el asiento de E15 |
| RETIROS_PENDIENTES | Retiros pedidos y todavía no pagados al cierre (cantidad) | nucleo-financiero | nuevo |
| DIFERENCIAS_CON_PROVEEDOR | Diferencias detectadas con el proveedor de pagos (cantidad) | nucleo-financiero | nuevo |
| PENDIENTES_COBRADOS_PROPIO | Aportes pagados tarde por quien debía | aportes | igual |
| PENDIENTES_COBRADOS_RECUPERADO | Recuperado de lo que cubrió el fondo | garantia | igual |
| INTERESES_MORA_COBRADOS | Recargos por mora cobrados; van al fondo, no son ingreso | mayor | v2: todas las monedas; se muestra como «Recargos por mora» |
| SALDO_INVERTIDO | Capital invertido vigente al cierre (dato simulado) | inversiones | igual |
| TURNOS_NORMALES | Turnos cobrados que no cierran ciclo | grupos | igual, se aclara «según fecha prevista» |
| TURNOS_CIERRE_CICLO | Turnos cobrados que cierran ciclo | grupos | igual, se aclara «según fecha prevista» |

## Contabilidad — dueño: Contabilidad

| Código | Fórmula en palabras | Fuente | Estado |
|---|---|---|---|
| COMISIONES_COBRADAS | Haber menos debe de las cuentas 4.1.01 y 4.1.02 | mayor | v2: el texto pasa a decir lo que se calcula; incompleto hasta el arreglo de E15 |
| INGRESOS_PUBLICIDAD | Haber menos debe de las cuentas 4.2 | mayor | nuevo, espera a E8 |
| INGRESOS_TOTALES | Haber menos debe de las cuentas 4 | mayor | nuevo |
| GASTOS_TOTALES | Debe menos haber de las cuentas 5 | mayor | nuevo; no definitivo hasta que el ERP asiente |
| RESULTADO | Ingresos menos gastos; no se publica si falta uno | mayor | nuevo; no definitivo hasta que el ERP asiente |
| SALDO_SIN_IDENTIFICAR | Saldo de la cuenta 2.1.04 al cierre | mayor | nuevo |
| OPERACIONES_SIN_ASIENTO | La misma cuenta de «movimientos por revisar» de E11; las que no tienen regla contable, aparte | nucleo-financiero | nuevo, con E11 y E15 |
| CIERRES_CUADRADOS | Días cerrados que cuadraron, sobre días del período | nucleo-financiero | nuevo |
| POR_COBRAR_VENCIDO | Facturas a clientes vencidas sin cobrar (auxiliar) | erp | nuevo, con E14 |
| POR_PAGAR_VENCIDO | Facturas de proveedores vencidas sin pagar (auxiliar) | erp | nuevo, con E14 |

## Riesgos y mora — dueño: Riesgos

| Código | Fórmula en palabras | Fuente | Estado |
|---|---|---|---|
| TASA_MORA | Aportes no pagados al vencer la gracia, sobre los que vencieron | aportes | v2: todas las monedas |
| DINERO_EN_MORA | Deuda vencida sin cubrir (auxiliar) | aportes | v2: guarda la hora real de la foto |
| IMPAGOS_CUBIERTOS | Lo que cubrió el fondo de garantía | garantia | igual |
| RECUPERACION_CUBIERTO | Recuperado sobre cubierto, acumulado | garantia | igual |
| COBERTURA_FONDO | Saldo del fondo sobre lo pendiente de recuperar | garantia | igual |
| ENTREGAS_PENDIENTES | Entregas que debían salir y no salieron (también Operaciones) | entregas | igual |
| TIEMPO_TURNO_DESEMBOLSO | Días entre la fecha del turno y la entrega (también Operaciones) | entregas | igual |

## Cumplimiento — dueño: Oficial de cumplimiento

| Código | Fórmula en palabras | Fuente | Estado |
|---|---|---|---|
| ALERTAS_ABIERTAS | Alertas de monitoreo sin cerrar al cierre, por severidad | cumplimiento | nuevo |
| CASOS_FUERA_DE_PLAZO | Casos abiertos con el plazo vencido | cumplimiento | nuevo |
| COINCIDENCIAS_SIN_REVISAR | Coincidencias en listas pendientes | cumplimiento | nuevo |
| REPORTES_EN_PLAZO | Reportes al regulador enviados a tiempo, sobre los que vencían, sin contar los de operación sospechosa | cumplimiento | nuevo |
| REQUERIMIENTOS_VENCIDOS | Pedidos de autoridad sin responder fuera de plazo | cumplimiento | nuevo |
| CAPACITACIONES_APROBADAS | Capacitaciones aprobadas en el período | cumplimiento | nuevo |

Los reportes de operación sospechosa **no entran al catálogo**, ni como cantidad: son reservados.

## Operaciones — dueño: Operaciones

| Código | Fórmula en palabras | Fuente | Estado |
|---|---|---|---|
| IDENTIDADES_POR_REVISAR | Verificaciones sin resolver al cierre | kyc | nuevo |
| TIEMPO_REVISION_IDENTIDAD | Horas entre que se inicia y se resuelve | kyc | nuevo |
| RECHAZO_DE_IDENTIDAD | Rechazadas sobre resueltas | kyc | nuevo |
| AVISOS_NO_ENTREGADOS | Avisos fallidos sobre enviados, por canal | notificaciones | nuevo |

## Soporte — dueño: Punto de reclamo

| Código | Fórmula en palabras | Fuente | Estado |
|---|---|---|---|
| RECLAMOS_INGRESADOS | Reclamos recibidos, por categoría y canal | cumplimiento | nuevo |
| RECLAMOS_ABIERTOS | Reclamos sin responder al cierre | cumplimiento | nuevo |
| RECLAMOS_EN_PLAZO | Respondidos a tiempo, sobre los que vencían | cumplimiento | nuevo |
| TIEMPO_RESPUESTA_RECLAMO | Días entre el ingreso y la respuesta | cumplimiento | nuevo |
| TICKETS_ABIERTOS | Tickets sin resolver al cierre | conversaciones | espera a E5 |
| PRIMERA_RESPUESTA_TICKET | Tiempo hasta la primera respuesta de un operador | conversaciones | espera a E5 |

## Marketing y publicidad — dueño: Marketing

| Código | Fórmula en palabras | Fuente | Estado |
|---|---|---|---|
| ANUNCIOS_MOSTRADOS | Veces que se mostró un anuncio | publicidad | nuevo, con E8 |
| CLICS_EN_ANUNCIOS | Toques en anuncios | publicidad | nuevo, con E8 |
| TASA_DE_CLICS | Clics sobre anuncios mostrados | publicidad | nuevo, con E8 |
| CONVERSIONES | Registros, descargas y postulaciones desde un anuncio | publicidad | nuevo, con E8 |
| PRESUPUESTO_CONSUMIDO | Presupuesto de campañas usado (auxiliar) | publicidad | nuevo, con E8 |
| AVISOS_COMERCIALES_ABIERTOS | Avisos comerciales leídos sobre entregados | notificaciones | nuevo, con E8 |
| CLICS_EN_ENLACES | Aperturas de enlaces cortos | publicidad | espera a E9 |

## Comercial — dueño: Comercial

| Código | Fórmula en palabras | Fuente | Estado |
|---|---|---|---|
| USUARIOS_NUEVOS | Personas registradas | identidad | igual |
| USUARIOS_ACTIVOS | Personas con cupo vigente; se muestra como «Personas con cupo activo» | grupos | igual, cambia el nombre visible |
| EMBUDO_KYC_APROBADO | Identidades aprobadas | kyc | igual |
| EMBUDO_EN_GRUPO | Entraron a su primer grupo | grupos | igual |
| EMBUDO_PRIMER_APORTE | Pagaron su primer aporte | aportes | igual |
| GRUPOS_NUEVOS | Grupos creados | grupos | igual |
| GRUPOS_COMPLETOS | Grupos que llenaron sus cupos | grupos | igual |
| DIAS_LLENADO_GRUPO | Días hasta llenar un grupo | grupos | v2: mínimo de 5 en vez de 3 |
| RETENCION_60D | Volvieron a entrar a un grupo dentro de los 60 días | grupos | v2: se publica recién cuando pasaron los 60 días |
| VOLUMEN_COMPROMETIDO | Cuotas que faltan de los grupos en curso (auxiliar) | grupos | v2: todas las monedas |
| COMERCIOS_ACTIVOS | Comercios con al menos una venta | publicidad | nuevo, con E3 |
| COMPRAS_EN_LA_TIENDA | Compras confirmadas (cantidad) | publicidad | nuevo, con E3 |
| VENDIDO_EN_LA_TIENDA | Pagado a comercios | mayor | nuevo, con E1 |

## Sistemas — dueño: Plataforma

| Código | Fórmula en palabras | Fuente | Estado |
|---|---|---|---|
| SOLICITUDES_TOTALES | Pedidos atendidos | Prometheus | igual |
| SOLICITUDES_EXITOSAS | Pedidos que salieron bien | Prometheus | igual |
| SOLICITUDES_FALLIDAS_4XX | Pedidos rechazados | Prometheus | igual |
| SOLICITUDES_FALLIDAS_5XX | Pedidos con falla nuestra | Prometheus | igual |
| TASA_ERROR | Fallas nuestras sobre el total | Prometheus | igual |
| LATENCIA_P50 | La mitad de los pedidos tarda menos que esto | Prometheus | igual |
| LATENCIA_P95 | 95 de cada 100 tardan menos que esto | Prometheus | igual |
| LATENCIA_P99 | 99 de cada 100 tardan menos que esto | Prometheus | igual |
| USUARIOS_ACTIVOS_HOY | Personas que usaron la app; se muestra como «Personas que entraron» | identidad | igual, cambia el nombre visible. Foto: solo se calcula la noche siguiente |

El detalle técnico en vivo sigue en Grafana (E6); acá queda solo el resumen diario.

## Dirección

No tiene indicadores propios. Su tablero toma dos o tres de cada área: dinero de clientes, cobertura de custodia,
resultado, tasa de mora, cobertura del fondo, personas nuevas, personas con cupo activo, reclamos en plazo, reportes en
plazo y tasa de error.
