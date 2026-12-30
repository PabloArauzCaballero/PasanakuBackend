-- Índices y restricciones de unicidad del módulo 13 — Contabilidad Financiera y ERP
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE UNIQUE INDEX IF NOT EXISTS uq_ejercicio_fiscal_anio
  ON erp.ejercicio_fiscal (anio);

CREATE INDEX IF NOT EXISTS ix_ejercicio_fiscal_estado
  ON erp.ejercicio_fiscal (estado);

CREATE INDEX IF NOT EXISTS ix_periodo_contable_ejercicio_fiscal_id
  ON erp.periodo_contable (ejercicio_fiscal_id);

CREATE INDEX IF NOT EXISTS ix_periodo_contable_estado
  ON erp.periodo_contable (estado);

CREATE UNIQUE INDEX IF NOT EXISTS uq_cierre_periodo_contable_periodo_contable_id
  ON erp.cierre_periodo_contable (periodo_contable_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_centro_costo_codigo
  ON erp.centro_costo (codigo);

CREATE INDEX IF NOT EXISTS ix_presupuesto_centro_costo_id
  ON erp.presupuesto (centro_costo_id);

CREATE INDEX IF NOT EXISTS ix_presupuesto_ejercicio_fiscal_id
  ON erp.presupuesto (ejercicio_fiscal_id);

CREATE INDEX IF NOT EXISTS ix_presupuesto_estado
  ON erp.presupuesto (estado);

CREATE INDEX IF NOT EXISTS ix_partida_presupuestaria_presupuesto_id
  ON erp.partida_presupuestaria (presupuesto_id);

CREATE INDEX IF NOT EXISTS ix_partida_presupuestaria_cuenta_contable_id
  ON erp.partida_presupuestaria (cuenta_contable_id);

CREATE INDEX IF NOT EXISTS ix_partida_presupuestaria_periodo_contable_id
  ON erp.partida_presupuestaria (periodo_contable_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_tercero_comercial_numero_documento
  ON erp.tercero_comercial (numero_documento);

CREATE INDEX IF NOT EXISTS ix_tercero_comercial_cuenta_contable_id
  ON erp.tercero_comercial (cuenta_contable_id);

CREATE INDEX IF NOT EXISTS ix_tercero_comercial_estado
  ON erp.tercero_comercial (estado);

CREATE INDEX IF NOT EXISTS ix_orden_compra_tercero_comercial_id
  ON erp.orden_compra (tercero_comercial_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_orden_compra_numero
  ON erp.orden_compra (numero);

CREATE INDEX IF NOT EXISTS ix_orden_compra_estado
  ON erp.orden_compra (estado);

CREATE INDEX IF NOT EXISTS ix_factura_proveedor_tercero_comercial_id
  ON erp.factura_proveedor (tercero_comercial_id);

CREATE INDEX IF NOT EXISTS ix_factura_proveedor_orden_compra_id
  ON erp.factura_proveedor (orden_compra_id);

CREATE INDEX IF NOT EXISTS ix_factura_proveedor_estado
  ON erp.factura_proveedor (estado);

CREATE INDEX IF NOT EXISTS ix_pago_a_proveedor_factura_proveedor_id
  ON erp.pago_a_proveedor (factura_proveedor_id);

CREATE INDEX IF NOT EXISTS ix_pago_a_proveedor_cuenta_de_proveedor_id
  ON erp.pago_a_proveedor (cuenta_de_proveedor_id);

CREATE INDEX IF NOT EXISTS ix_cuenta_por_cobrar_origen_tipo
  ON erp.cuenta_por_cobrar (origen_tipo);

CREATE INDEX IF NOT EXISTS ix_cuenta_por_cobrar_origen_id
  ON erp.cuenta_por_cobrar (origen_id);

CREATE INDEX IF NOT EXISTS ix_cuenta_por_cobrar_tercero_comercial_id
  ON erp.cuenta_por_cobrar (tercero_comercial_id);

CREATE INDEX IF NOT EXISTS ix_cuenta_por_cobrar_estado
  ON erp.cuenta_por_cobrar (estado);

CREATE INDEX IF NOT EXISTS ix_cobro_cuenta_por_cobrar_cuenta_por_cobrar_id
  ON erp.cobro_cuenta_por_cobrar (cuenta_por_cobrar_id);

CREATE INDEX IF NOT EXISTS ix_nota_de_credito_cuenta_por_cobrar_id
  ON erp.nota_de_credito (cuenta_por_cobrar_id);

CREATE INDEX IF NOT EXISTS ix_correccion_de_publicidad_factura_publicidad_id
  ON erp.correccion_de_publicidad (factura_publicidad_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_categoria_activo_fijo_codigo
  ON erp.categoria_activo_fijo (codigo);

CREATE INDEX IF NOT EXISTS ix_activo_fijo_categoria_activo_fijo_id
  ON erp.activo_fijo (categoria_activo_fijo_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_activo_fijo_codigo_inventario
  ON erp.activo_fijo (codigo_inventario);

CREATE INDEX IF NOT EXISTS ix_activo_fijo_estado
  ON erp.activo_fijo (estado);

CREATE INDEX IF NOT EXISTS ix_depreciacion_activo_activo_fijo_id
  ON erp.depreciacion_activo (activo_fijo_id);

CREATE INDEX IF NOT EXISTS ix_depreciacion_activo_periodo_contable_id
  ON erp.depreciacion_activo (periodo_contable_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_asiento_plantilla_codigo
  ON erp.asiento_plantilla (codigo);

CREATE INDEX IF NOT EXISTS ix_linea_plantilla_asiento_plantilla_id
  ON erp.linea_plantilla_asiento (plantilla_id);

CREATE INDEX IF NOT EXISTS ix_linea_plantilla_asiento_cuenta_contable_id
  ON erp.linea_plantilla_asiento (cuenta_contable_id);

CREATE INDEX IF NOT EXISTS ix_estado_financiero_generado_periodo_contable_id
  ON erp.estado_financiero_generado (periodo_contable_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_aprobacion_factura_proveedor_factura_proveedor_id
  ON erp.aprobacion_factura_proveedor (factura_proveedor_id);

CREATE INDEX IF NOT EXISTS ix_aprobacion_factura_proveedor_aprobada_por
  ON erp.aprobacion_factura_proveedor (aprobada_por);

CREATE UNIQUE INDEX IF NOT EXISTS uq_segunda_aprobacion_factura_factura_proveedor_id
  ON erp.segunda_aprobacion_factura (factura_proveedor_id);

CREATE INDEX IF NOT EXISTS ix_segunda_aprobacion_factura_aprobada_por
  ON erp.segunda_aprobacion_factura (aprobada_por);

CREATE UNIQUE INDEX IF NOT EXISTS uq_resolucion_de_tope_tope_de_compra_id
  ON erp.resolucion_de_tope (tope_de_compra_id);

CREATE INDEX IF NOT EXISTS ix_resolucion_de_tope_resuelto_por
  ON erp.resolucion_de_tope (resuelto_por);

CREATE INDEX IF NOT EXISTS ix_cuenta_de_proveedor_tercero_comercial_id
  ON erp.cuenta_de_proveedor (tercero_comercial_id);

CREATE INDEX IF NOT EXISTS ix_cuenta_de_proveedor_propuesta_por
  ON erp.cuenta_de_proveedor (propuesta_por);

CREATE UNIQUE INDEX IF NOT EXISTS uq_resolucion_de_cuenta_de_proveedor_cuenta_de_proveedor_id
  ON erp.resolucion_de_cuenta_de_proveedor (cuenta_de_proveedor_id);

CREATE INDEX IF NOT EXISTS ix_resolucion_de_cuenta_de_proveedor_resuelta_por
  ON erp.resolucion_de_cuenta_de_proveedor (resuelta_por);

CREATE UNIQUE INDEX IF NOT EXISTS uq_archivo_de_factura_hash_sha256_factura_proveedor_id
  ON erp.archivo_de_factura (hash_sha256, factura_proveedor_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_archivo_de_factura_clave_objeto
  ON erp.archivo_de_factura (clave_objeto);

CREATE INDEX IF NOT EXISTS ix_archivo_de_factura_subido_por
  ON erp.archivo_de_factura (subido_por);

CREATE UNIQUE INDEX IF NOT EXISTS uq_reconfirmacion_de_autor_documento_id_documento_tipo
  ON erp.reconfirmacion_de_autor (documento_id, documento_tipo);

CREATE INDEX IF NOT EXISTS ix_reconfirmacion_de_autor_reconfirmada_por
  ON erp.reconfirmacion_de_autor (reconfirmada_por);

CREATE INDEX IF NOT EXISTS ix_anulacion_de_documento_documento_id
  ON erp.anulacion_de_documento (documento_id);

CREATE INDEX IF NOT EXISTS ix_anulacion_de_documento_solicitada_por
  ON erp.anulacion_de_documento (solicitada_por);

CREATE UNIQUE INDEX IF NOT EXISTS uq_resolucion_de_anulacion_anulacion_de_documento_id
  ON erp.resolucion_de_anulacion (anulacion_de_documento_id);

CREATE INDEX IF NOT EXISTS ix_resolucion_de_anulacion_resuelta_por
  ON erp.resolucion_de_anulacion (resuelta_por);

CREATE INDEX IF NOT EXISTS ix_ejecucion_presupuestaria_factura_proveedor_id
  ON erp.ejecucion_presupuestaria (factura_proveedor_id);

CREATE INDEX IF NOT EXISTS ix_ejecucion_presupuestaria_partida_presupuestaria_id
  ON erp.ejecucion_presupuestaria (partida_presupuestaria_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_ejecucion_presupuestaria_factura_proveedor_id_parti_e83189
  ON erp.ejecucion_presupuestaria (factura_proveedor_id, partida_presupuestaria_id, movimiento);

CREATE UNIQUE INDEX IF NOT EXISTS uq_enlace_asiento_documento_origen_id_hecho_origen_tipo
  ON erp.enlace_asiento_documento (origen_id, hecho, origen_tipo);

CREATE UNIQUE INDEX IF NOT EXISTS uq_enlace_asiento_documento_asiento_contable_id
  ON erp.enlace_asiento_documento (asiento_contable_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_extracto_de_empresa_huella
  ON erp.extracto_de_empresa (huella);

CREATE INDEX IF NOT EXISTS ix_extracto_de_empresa_cargado_por
  ON erp.extracto_de_empresa (cargado_por);

CREATE INDEX IF NOT EXISTS ix_linea_de_extracto_de_empresa_extracto_de_empresa_id
  ON erp.linea_de_extracto_de_empresa (extracto_de_empresa_id);

CREATE INDEX IF NOT EXISTS ix_rendicion_de_gastos_rendida_por
  ON erp.rendicion_de_gastos (rendida_por);

CREATE INDEX IF NOT EXISTS ix_gasto_de_rendicion_rendicion_de_gastos_id
  ON erp.gasto_de_rendicion (rendicion_de_gastos_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_resolucion_de_rendicion_rendicion_de_gastos_id
  ON erp.resolucion_de_rendicion (rendicion_de_gastos_id);

CREATE INDEX IF NOT EXISTS ix_resolucion_de_rendicion_resuelta_por
  ON erp.resolucion_de_rendicion (resuelta_por);

CREATE INDEX IF NOT EXISTS ix_contrato_con_proveedor_tercero_comercial_id
  ON erp.contrato_con_proveedor (tercero_comercial_id);

CREATE INDEX IF NOT EXISTS ix_contrato_con_proveedor_registrado_por
  ON erp.contrato_con_proveedor (registrado_por);
