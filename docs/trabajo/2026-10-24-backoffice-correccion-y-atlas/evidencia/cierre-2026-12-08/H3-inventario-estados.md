# H3.S1.M1 — Inventario de estados de pantalla (generado 2026-12-08)

Generado por script sobre `apps/backoffice/src/app` de `origin/dev`: por cada archivo de `dominio/` que trae datos de red (`HttpClient`/`resource(`), qué pantallas lo importan y si la pantalla declara un organismo de estados (`ap-estado-de-pantalla`, `ap-estado-de-bandeja`, `ap-listado`, `ap-estado-vacio`, `ap-estado-de-error`). «No» = la pantalla no nombra ninguno de ellos (puede resolverlos por un componente intermedio: revisar).

| Dominio | Pantallas que lo consumen | Con organismo de estados | Sin organismo declarado |
|---|---|---|---|
| `layout/dominio/cerrar-sesion.ts` | 2 | — | `menu-de-usuario.ts`, `shell-financiero.ts` |
| `rutas/acceso/dominio/cuenta.ts` | 7 | `pantalla-de-invitacion.ts`, `pantalla-de-recuperaciones.ts` | `pantalla-de-cambiar-clave.ts`, `formulario-de-invitacion.ts`, `enrolamiento-totp.ts`, `pantalla-de-recuperar.ts`, `decision-de-recuperacion.ts` |
| `rutas/admisiones/dominio/cu68-admision.ts` | 7 | `entrada-de-admision.ts`, `solicitudes-del-grupo.ts`, `pantalla-de-admision.ts` | `tabla-de-admisiones.ts`, `historial-de-admision.ts`, `formulario-de-decision-directa.ts`, `formulario-de-resolucion.ts` |
| `rutas/configuracion/dominio/cu132-parametros.ts` | 3 | — | `modelo-pantalla-parametros.ts`, `pantalla-de-parametros-financieros.ts`, `nombres-de-operadores.ts` |
| `rutas/configuracion/dominio/cu34-tarifarios.ts` | 1 | — | `pantalla-de-tarifario.ts` |
| `rutas/configuracion/dominio/cu58-reportes.ts` | 3 | — | `formulario-de-ejecucion.ts`, `pantalla-de-reportes.ts`, `tablas-de-reportes.ts` |
| `rutas/configuracion/dominio/cu80-cu83-mensajeria.ts` | 2 | — | `tabla-de-envios.ts`, `tabla-de-plantillas.ts` |
| `rutas/configuracion/dominio/listado.ts` | 29 | `tabla-endpoints-del-dia.ts`, `solicitudes-del-grupo.ts`, `pantalla-de-expedientes.ts`, `pantalla-de-campanas.ts`, `cola-de-moderacion.ts`, `pantalla-de-denuncias-del-chat.ts`, `pantalla-de-anunciantes.ts`, `bandeja-de-socios.ts`, `pantalla-base-datos.ts`, `pantalla-incidentes.ts`, `pantalla-permisos-internos.ts`, `pantalla-despliegues.ts`, `pantalla-roles-internos.ts`, `pantalla-servicios.ts`, `pantalla-respaldos.ts`, `carga.ts`, `pantalla-proveedores.ts`, `pantalla-outbox.ts`, `pantalla-webhooks.ts`, `pantalla-catalogo-operativo-detalle.ts`, `pantalla-catalogos-operativos.ts`, `pantalla-de-estado.ts` | `listado-por-cursor.ts`, `cifras.ts`, `pantalla-usuarios-internos.ts`, `tablas-de-reportes.ts`, `tabla-de-envios.ts`, `tabla-de-plantillas.ts`, `pantalla-de-tarifario.ts` |
| `rutas/contabilidad/dominio/contrato-erp.ts` | 6 | `pantalla-de-periodo.ts` | `pantalla-de-activos.ts`, `tabla-de-facturas.ts`, `tabla-de-ordenes.ts`, `pantalla-de-cobros.ts`, `pantalla-de-presupuesto.ts` |
| `rutas/contabilidad/dominio/cu100-periodos.ts` | 5 | `pantalla-de-periodo.ts` | `pantalla-de-estados-financieros.ts`, `pantalla-de-presupuesto.ts`, `selector-de-ejercicios.ts`, `periodo-de-hoy.ts` |
| `rutas/contabilidad/dominio/cu101-presupuestos.ts` | 1 | — | `pantalla-de-presupuesto.ts` |
| `rutas/contabilidad/dominio/cu102-compras.ts` | 1 | — | `tabla-de-ordenes.ts` |
| `rutas/contabilidad/dominio/cu103-facturas.ts` | 2 | — | `tabla-de-facturas.ts`, `ficha-de-factura.ts` |
| `rutas/contabilidad/dominio/cu104-cobros.ts` | 2 | — | `ficha-de-cobro.ts`, `pantalla-de-cobros.ts` |
| `rutas/contabilidad/dominio/cu105-activos.ts` | 1 | — | `pantalla-de-activos.ts` |
| `rutas/contabilidad/dominio/cu106-estados-financieros.ts` | 1 | — | `pantalla-de-estados-financieros.ts` |
| `rutas/cumplimiento/cuentas-destino/dominio/verificacion-de-cuenta.ts` | 1 | — | `pantalla-de-cuenta-destino.ts` |
| `rutas/cumplimiento/descargos/dominio/descargos.ts` | 5 | `bandeja-de-descargos.ts`, `pantalla-de-descargo.ts` | `ficha-del-expediente.ts`, `formulario-de-resolucion.ts`, `navegacion.ts` |
| `rutas/cumplimiento/dominio/colas-de-lectura.ts` | 3 | — | `pantalla-de-eventos.ts`, `pantalla-de-actas.ts`, `pantalla-de-incidentes.ts` |
| `rutas/cumplimiento/dominio/cu02-expedientes.ts` | 7 | `ficha-de-expediente.ts`, `pantalla-de-expedientes.ts` | `tira-de-fotos.ts`, `vista-decision-del-expediente.ts`, `vista-resumen-del-expediente.ts`, `decision-de-expediente.ts`, `vencimiento-del-documento.ts` |
| `rutas/cumplimiento/dominio/cu134-acciones.ts` | 3 | — | `revelar-dato.ts`, `proponer-medida.ts`, `acciones-de-medida.ts` |
| `rutas/cumplimiento/dominio/cu17-bloqueos.ts` | 2 | `bandeja-de-bloqueos.ts` | `levantar-bloqueo.ts` |
| `rutas/cumplimiento/dominio/cu43-reportes.ts` | 8 | `bandeja-de-reportes.ts`, `bandeja-de-requerimientos.ts` | `registrar-prueba.ts`, `pantalla-de-continuidad.ts`, `responder-requerimiento.ts`, `registrar-requerimiento.ts`, `aprobar-y-enviar.ts`, `preparar-reporte.ts` |
| `rutas/cumplimiento/dominio/cu44-bandejas.ts` | 5 | `bandeja-de-casos.ts`, `bandeja-de-alertas.ts` | `pantalla-de-caso.ts`, `decidir-caso.ts`, `abrir-caso.ts` |
| `rutas/cumplimiento/dominio/cu45-requerimientos.ts` | 3 | `bandeja-de-requerimientos.ts` | `responder-requerimiento.ts`, `registrar-requerimiento.ts` |
| `rutas/cumplimiento/dominio/cu56-continuidad.ts` | 2 | — | `registrar-prueba.ts`, `pantalla-de-continuidad.ts` |
| `rutas/cumplimiento/dominio/cu90-habilitacion.ts` | 1 | `pantalla-de-habilitacion.ts` | — |
| `rutas/cumplimiento/dominio/paginas.ts` | 0 | — | — |
| `rutas/ingreso/dominio/cu04-autenticar.ts` | 1 | — | `pantalla-de-ingreso.ts` |
| `rutas/operacion/cierres/dominio/cu51-cierres-diarios.ts` | 2 | `pantalla-de-cierres.ts` | `formulario-de-cierre.ts` |
| `rutas/operacion/custodia/dominio/cu50-conciliaciones.ts` | 2 | `pantalla-de-conciliaciones.ts` | `formulario-de-conciliacion.ts` |
| `rutas/operacion/desembolsos/dominio/cu28-desembolsos.ts` | 1 | `bandeja-de-desembolsos.ts` | — |
| `rutas/operacion/dominio/bandeja-por-cursor.ts` | 12 | `bandeja-de-descargos.ts`, `bandeja-de-casos.ts`, `cola-de-lectura.ts`, `listado-de-bandeja.ts`, `bandeja-de-alertas.ts`, `bandeja-de-bloqueos.ts`, `bandeja-de-reportes.ts`, `bandeja-de-requerimientos.ts` | `pantalla-de-eventos.ts`, `pantalla-de-continuidad.ts`, `pantalla-de-actas.ts`, `pantalla-de-incidentes.ts` |
| `rutas/operacion/dominio/cu52-reclamos.ts` | 2 | `bandeja-de-reclamos.ts` | `respuesta-a-reclamo.ts` |
| `rutas/operacion/entregas/dominio/cu22-cu28-mesa-de-entrega.ts` | 4 | — | `mesa-de-entrega.ts`, `paso-fondeo.ts`, `paso-autorizacion.ts`, `paso-orden.ts` |
| `rutas/operacion/pagos-simulados/dominio/pagos-simulados.ts` | 2 | `detalle-de-grupo.ts`, `pantalla-de-pagos-simulados.ts` | — |
| `rutas/operacion/retiros/dominio/cu11-aprobacion-de-retiro.ts` | 1 | — | `pantalla-de-aprobacion-de-retiro.ts` |
| `rutas/operacion/retiros/dominio/cu11-retiros-en-revision.ts` | 3 | `bandeja-de-retiros.ts` | `pantalla-de-aprobacion-de-retiro.ts`, `resumen-de-retiro.ts` |
| `rutas/operacion/reversos/dominio/cu14-reversos.ts` | 1 | `listado-de-reversos.ts` | — |
| `rutas/postulaciones/dominio/cu90-postulaciones.ts` | 3 | `pantalla-de-postulacion.ts`, `bandeja-de-postulaciones.ts` | `formulario-de-habilitacion.ts` |
| `rutas/publicidad/dominio/contrato-publicidad.ts` | 0 | — | — |
| `rutas/publicidad/dominio/cu110-anunciantes.ts` | 4 | `pantalla-de-anunciantes.ts` | `consulta-de-consumo.ts`, `formulario-de-campana.ts`, `formulario-de-anunciante.ts` |
| `rutas/publicidad/dominio/cu111-campanas.ts` | 3 | `pantalla-de-campanas.ts` | `formulario-de-campana.ts`, `panel-de-aprobacion.ts` |
| `rutas/publicidad/dominio/cu112-moderacion.ts` | 2 | `cola-de-moderacion.ts` | `dialogo-de-moderacion.ts` |
| `rutas/publicidad/dominio/cu113-cu114-consumo.ts` | 2 | `pantalla-de-liquidacion.ts`, `pantalla-de-desempeno.ts` | — |
| `rutas/publicidad/dominio/cu158-denuncias-chat.ts` | 4 | `pantalla-de-denuncias-del-chat.ts` | `dialogo-de-resolucion.ts`, `textos-del-chat.ts`, `ficha-de-denuncia.ts` |
| `rutas/publicidad/dominio/lotes-por-cursor.ts` | 11 | `pantalla-de-campanas.ts`, `cola-de-moderacion.ts`, `pantalla-de-liquidacion.ts`, `pantalla-de-denuncias-del-chat.ts`, `pantalla-de-anunciantes.ts`, `bandeja-de-socios.ts` | `barra-de-lotes.ts`, `formulario-de-campana.ts`, `panel-de-aprobacion.ts`, `dialogo-de-moderacion.ts`, `formulario-de-anunciante.ts` |
| `rutas/publicidad/socios/dominio/credenciales.ts` | 1 | — | `seccion-de-credenciales.ts` |
| `rutas/publicidad/socios/dominio/cuenta-del-negocio.ts` | 2 | `ficha-de-socio.ts` | `seccion-de-cuenta.ts` |
| `rutas/publicidad/socios/dominio/expedientes.ts` | 4 | `ficha-de-socio.ts`, `bandeja-de-socios.ts` | `seccion-de-documentos.ts`, `seccion-de-decision.ts` |
| `rutas/publicidad/socios/dominio/importaciones.ts` | 1 | `pantalla-de-importacion.ts` | — |
| `rutas/sistemas/dominio/catalogos-operativos.ts` | 3 | `pantalla-catalogo-operativo-detalle.ts`, `pantalla-catalogos-operativos.ts` | `modal-cambiar-estado-elemento.ts` |
| `rutas/sistemas/dominio/gobierno-de-accesos.ts` | 8 | `pantalla-roles-internos.ts`, `pantalla-usuario-interno-detalle.ts`, `pantalla-accesos.ts` | `modal-asignar-rol.ts`, `estado-del-usuario.ts`, `gestor-de-usuario-interno.ts`, `modal-alta-usuario-interno.ts`, `pantalla-usuarios-internos.ts` |
| `rutas/sistemas/dominio/gobierno-de-roles.ts` | 4 | `pantalla-cuentas-de-servicio.ts`, `panel-de-solicitudes-de-rol.ts`, `pantalla-roles-internos.ts` | `formulario-de-rol.ts` |
| `rutas/sistemas/dominio/incidentes.ts` | 1 | — | `navegacion.ts` |
| `rutas/sistemas/dominio/paso-de-seguridad-v2.ts` | 4 | `pantalla-roles-internos.ts` | `acciones-de-medida.ts`, `dialogo-de-acto.ts`, `gestor-de-usuario-interno.ts` |
| `rutas/sistemas/dominio/paso-de-seguridad.ts` | 2 | — | `campo-de-firma.ts`, `dialogo-de-acto.ts` |
| `rutas/sistemas/dominio/proveedores.ts` | 0 | — | — |
| `rutas/sistemas/dominio/puertos.ts` | 6 | `pantalla-incidentes.ts`, `pantalla-despliegues.ts`, `pantalla-servicios.ts`, `pantalla-respaldos.ts`, `pantalla-proveedores.ts`, `pantalla-webhooks.ts` | — |
| `rutas/sistemas/dominio/salud-de-servicios.ts` | 0 | — | — |
| `rutas/sistemas/dominio/usuarios-internos.ts` | 6 | `pantalla-permisos-internos.ts`, `pantalla-usuario-interno-detalle.ts` | `modal-completar-fecha.ts`, `gestor-de-usuario-interno.ts`, `modal-alta-usuario-interno.ts`, `pantalla-usuarios-internos.ts` |
| `rutas/sistemas/dominio/webhooks.ts` | 0 | — | — |
| `rutas/tablero/catalogo/dominio/guardado-de-ficha.ts` | 1 | `pantalla-de-ficha-de-gobierno.ts` | — |
| `rutas/tablero/catalogo/dominio/guardado-de-revision.ts` | 1 | `cajon-de-revision.ts` | — |
| `rutas/tablero/dominio/bandejas.ts` | 2 | — | `tarjeta-de-bandeja.ts`, `tablero.ts` |

**Totales:** 65 archivos de dominio con red · 219 importaciones desde pantallas · 126 pantallas sin organismo de estados declarado.
