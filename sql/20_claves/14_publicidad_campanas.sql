-- Claves foráneas del módulo 14 — Publicidad y Campañas
-- Generado por scripts/generar_ddl.py — no editar a mano.
-- Se aplican después de crear todas las tablas: el modelo tiene
-- referencias circulares entre módulos.
--
-- Cada una se borra si existe antes de crearse: PostgreSQL no tiene
-- ADD CONSTRAINT IF NOT EXISTS, y sql/aplicar.sql se aplica también
-- sobre una base que ya lo tiene. Borrar y volver a crear —en vez de
-- saltear si ya está— es lo que hace que un ON DELETE cambiado en el
-- modelo quede corregido al reaplicar.

ALTER TABLE publicidad.actuacion_expediente_kyb DROP CONSTRAINT IF EXISTS fk_actuacion_expediente_kyb_realizada_por;
ALTER TABLE publicidad.actuacion_expediente_kyb
  ADD CONSTRAINT fk_actuacion_expediente_kyb_realizada_por
  FOREIGN KEY (realizada_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.actuacion_expediente_kyb DROP CONSTRAINT IF EXISTS fk_actuacion_expediente_kyb_socio_comercial_id;
ALTER TABLE publicidad.actuacion_expediente_kyb
  ADD CONSTRAINT fk_actuacion_expediente_kyb_socio_comercial_id
  FOREIGN KEY (socio_comercial_id) REFERENCES publicidad.socio_comercial (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.anunciante DROP CONSTRAINT IF EXISTS fk_anunciante_socio_comercial_id;
ALTER TABLE publicidad.anunciante
  ADD CONSTRAINT fk_anunciante_socio_comercial_id
  FOREIGN KEY (socio_comercial_id) REFERENCES publicidad.socio_comercial (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.anuncio DROP CONSTRAINT IF EXISTS fk_anuncio_conjunto_anuncios_id;
ALTER TABLE publicidad.anuncio
  ADD CONSTRAINT fk_anuncio_conjunto_anuncios_id
  FOREIGN KEY (conjunto_anuncios_id) REFERENCES publicidad.conjunto_anuncios (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.anuncio DROP CONSTRAINT IF EXISTS fk_anuncio_pieza_creativa_id;
ALTER TABLE publicidad.anuncio
  ADD CONSTRAINT fk_anuncio_pieza_creativa_id
  FOREIGN KEY (pieza_creativa_id) REFERENCES publicidad.pieza_creativa (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.beneficiario_final_socio DROP CONSTRAINT IF EXISTS fk_beneficiario_final_socio_declarado_por;
ALTER TABLE publicidad.beneficiario_final_socio
  ADD CONSTRAINT fk_beneficiario_final_socio_declarado_por
  FOREIGN KEY (declarado_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.beneficiario_final_socio DROP CONSTRAINT IF EXISTS fk_beneficiario_final_socio_socio_comercial_id;
ALTER TABLE publicidad.beneficiario_final_socio
  ADD CONSTRAINT fk_beneficiario_final_socio_socio_comercial_id
  FOREIGN KEY (socio_comercial_id) REFERENCES publicidad.socio_comercial (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.campana_publicitaria DROP CONSTRAINT IF EXISTS fk_campana_publicitaria_aprobada_por;
ALTER TABLE publicidad.campana_publicitaria
  ADD CONSTRAINT fk_campana_publicitaria_aprobada_por
  FOREIGN KEY (aprobada_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.campana_publicitaria DROP CONSTRAINT IF EXISTS fk_campana_publicitaria_cuenta_publicitaria_id;
ALTER TABLE publicidad.campana_publicitaria
  ADD CONSTRAINT fk_campana_publicitaria_cuenta_publicitaria_id
  FOREIGN KEY (cuenta_publicitaria_id) REFERENCES publicidad.cuenta_publicitaria (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.clic_anuncio DROP CONSTRAINT IF EXISTS fk_clic_anuncio_impresion_id;
ALTER TABLE publicidad.clic_anuncio
  ADD CONSTRAINT fk_clic_anuncio_impresion_id
  FOREIGN KEY (impresion_id) REFERENCES publicidad.impresion_anuncio (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.clic_anuncio DROP CONSTRAINT IF EXISTS fk_clic_anuncio_usuario_id;
ALTER TABLE publicidad.clic_anuncio
  ADD CONSTRAINT fk_clic_anuncio_usuario_id
  FOREIGN KEY (usuario_id) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.cobro_de_factura_publicidad DROP CONSTRAINT IF EXISTS fk_cobro_de_factura_publicidad_factura_publicidad_id;
ALTER TABLE publicidad.cobro_de_factura_publicidad
  ADD CONSTRAINT fk_cobro_de_factura_publicidad_factura_publicidad_id
  FOREIGN KEY (factura_publicidad_id) REFERENCES publicidad.factura_publicidad (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.codigo_de_entrega DROP CONSTRAINT IF EXISTS fk_codigo_de_entrega_compra_a_aliado_id;
ALTER TABLE publicidad.codigo_de_entrega
  ADD CONSTRAINT fk_codigo_de_entrega_compra_a_aliado_id
  FOREIGN KEY (compra_a_aliado_id) REFERENCES publicidad.compra_a_aliado (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.coincidencia_por_aclarar DROP CONSTRAINT IF EXISTS fk_coincidencia_por_aclarar_aclarada_por;
ALTER TABLE publicidad.coincidencia_por_aclarar
  ADD CONSTRAINT fk_coincidencia_por_aclarar_aclarada_por
  FOREIGN KEY (aclarada_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.coincidencia_por_aclarar DROP CONSTRAINT IF EXISTS fk_coincidencia_por_aclarar_confirmada_por;
ALTER TABLE publicidad.coincidencia_por_aclarar
  ADD CONSTRAINT fk_coincidencia_por_aclarar_confirmada_por
  FOREIGN KEY (confirmada_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.coincidencia_por_aclarar DROP CONSTRAINT IF EXISTS fk_coincidencia_por_aclarar_socio_comercial_id;
ALTER TABLE publicidad.coincidencia_por_aclarar
  ADD CONSTRAINT fk_coincidencia_por_aclarar_socio_comercial_id
  FOREIGN KEY (socio_comercial_id) REFERENCES publicidad.socio_comercial (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.compra_a_aliado DROP CONSTRAINT IF EXISTS fk_compra_a_aliado_comprada_por;
ALTER TABLE publicidad.compra_a_aliado
  ADD CONSTRAINT fk_compra_a_aliado_comprada_por
  FOREIGN KEY (comprada_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.compra_a_aliado DROP CONSTRAINT IF EXISTS fk_compra_a_aliado_entregada_por;
ALTER TABLE publicidad.compra_a_aliado
  ADD CONSTRAINT fk_compra_a_aliado_entregada_por
  FOREIGN KEY (entregada_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.compra_a_aliado DROP CONSTRAINT IF EXISTS fk_compra_a_aliado_pieza_creativa_id;
ALTER TABLE publicidad.compra_a_aliado
  ADD CONSTRAINT fk_compra_a_aliado_pieza_creativa_id
  FOREIGN KEY (pieza_creativa_id) REFERENCES publicidad.pieza_creativa (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.compra_a_aliado DROP CONSTRAINT IF EXISTS fk_compra_a_aliado_publicacion_comercial_id;
ALTER TABLE publicidad.compra_a_aliado
  ADD CONSTRAINT fk_compra_a_aliado_publicacion_comercial_id
  FOREIGN KEY (publicacion_comercial_id) REFERENCES publicidad.publicacion_comercial (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.compra_a_aliado DROP CONSTRAINT IF EXISTS fk_compra_a_aliado_socio_comercial_id;
ALTER TABLE publicidad.compra_a_aliado
  ADD CONSTRAINT fk_compra_a_aliado_socio_comercial_id
  FOREIGN KEY (socio_comercial_id) REFERENCES publicidad.socio_comercial (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.compra_a_aliado DROP CONSTRAINT IF EXISTS fk_compra_a_aliado_sucursal_socio_id;
ALTER TABLE publicidad.compra_a_aliado
  ADD CONSTRAINT fk_compra_a_aliado_sucursal_socio_id
  FOREIGN KEY (sucursal_socio_id) REFERENCES publicidad.sucursal_socio (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.compra_a_aliado_operacion DROP CONSTRAINT IF EXISTS fk_compra_a_aliado_operacion_compra_a_aliado_id;
ALTER TABLE publicidad.compra_a_aliado_operacion
  ADD CONSTRAINT fk_compra_a_aliado_operacion_compra_a_aliado_id
  FOREIGN KEY (compra_a_aliado_id) REFERENCES publicidad.compra_a_aliado (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.conjunto_anuncios DROP CONSTRAINT IF EXISTS fk_conjunto_anuncios_campana_publicitaria_id;
ALTER TABLE publicidad.conjunto_anuncios
  ADD CONSTRAINT fk_conjunto_anuncios_campana_publicitaria_id
  FOREIGN KEY (campana_publicitaria_id) REFERENCES publicidad.campana_publicitaria (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.conjunto_anuncios DROP CONSTRAINT IF EXISTS fk_conjunto_anuncios_espacio_publicitario_id;
ALTER TABLE publicidad.conjunto_anuncios
  ADD CONSTRAINT fk_conjunto_anuncios_espacio_publicitario_id
  FOREIGN KEY (espacio_publicitario_id) REFERENCES publicidad.espacio_publicitario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.conjunto_anuncios DROP CONSTRAINT IF EXISTS fk_conjunto_anuncios_segmento_audiencia_id;
ALTER TABLE publicidad.conjunto_anuncios
  ADD CONSTRAINT fk_conjunto_anuncios_segmento_audiencia_id
  FOREIGN KEY (segmento_audiencia_id) REFERENCES publicidad.segmento_audiencia (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.conversion_anuncio DROP CONSTRAINT IF EXISTS fk_conversion_anuncio_clic_id;
ALTER TABLE publicidad.conversion_anuncio
  ADD CONSTRAINT fk_conversion_anuncio_clic_id
  FOREIGN KEY (clic_id) REFERENCES publicidad.clic_anuncio (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.conversion_anuncio DROP CONSTRAINT IF EXISTS fk_conversion_anuncio_impresion_id;
ALTER TABLE publicidad.conversion_anuncio
  ADD CONSTRAINT fk_conversion_anuncio_impresion_id
  FOREIGN KEY (impresion_id) REFERENCES publicidad.impresion_anuncio (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.cribado_de_socio DROP CONSTRAINT IF EXISTS fk_cribado_de_socio_liberado_por;
ALTER TABLE publicidad.cribado_de_socio
  ADD CONSTRAINT fk_cribado_de_socio_liberado_por
  FOREIGN KEY (liberado_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.cribado_de_socio DROP CONSTRAINT IF EXISTS fk_cribado_de_socio_representante_id;
ALTER TABLE publicidad.cribado_de_socio
  ADD CONSTRAINT fk_cribado_de_socio_representante_id
  FOREIGN KEY (representante_id) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.cribado_de_socio DROP CONSTRAINT IF EXISTS fk_cribado_de_socio_resuelto_por;
ALTER TABLE publicidad.cribado_de_socio
  ADD CONSTRAINT fk_cribado_de_socio_resuelto_por
  FOREIGN KEY (resuelto_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.cribado_de_socio DROP CONSTRAINT IF EXISTS fk_cribado_de_socio_socio_comercial_id;
ALTER TABLE publicidad.cribado_de_socio
  ADD CONSTRAINT fk_cribado_de_socio_socio_comercial_id
  FOREIGN KEY (socio_comercial_id) REFERENCES publicidad.socio_comercial (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.cuenta_publicitaria DROP CONSTRAINT IF EXISTS fk_cuenta_publicitaria_anunciante_id;
ALTER TABLE publicidad.cuenta_publicitaria
  ADD CONSTRAINT fk_cuenta_publicitaria_anunciante_id
  FOREIGN KEY (anunciante_id) REFERENCES publicidad.anunciante (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.declaracion_sin_vinculo DROP CONSTRAINT IF EXISTS fk_declaracion_sin_vinculo_declarante_id;
ALTER TABLE publicidad.declaracion_sin_vinculo
  ADD CONSTRAINT fk_declaracion_sin_vinculo_declarante_id
  FOREIGN KEY (declarante_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.declaracion_sin_vinculo DROP CONSTRAINT IF EXISTS fk_declaracion_sin_vinculo_socio_comercial_id;
ALTER TABLE publicidad.declaracion_sin_vinculo
  ADD CONSTRAINT fk_declaracion_sin_vinculo_socio_comercial_id
  FOREIGN KEY (socio_comercial_id) REFERENCES publicidad.socio_comercial (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.denuncia_resena DROP CONSTRAINT IF EXISTS fk_denuncia_resena_denunciada_por;
ALTER TABLE publicidad.denuncia_resena
  ADD CONSTRAINT fk_denuncia_resena_denunciada_por
  FOREIGN KEY (denunciada_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.denuncia_resena DROP CONSTRAINT IF EXISTS fk_denuncia_resena_resena_compra_id;
ALTER TABLE publicidad.denuncia_resena
  ADD CONSTRAINT fk_denuncia_resena_resena_compra_id
  FOREIGN KEY (resena_compra_id) REFERENCES publicidad.resena_compra (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.documento_socio_comercial DROP CONSTRAINT IF EXISTS fk_documento_socio_comercial_socio_comercial_id;
ALTER TABLE publicidad.documento_socio_comercial
  ADD CONSTRAINT fk_documento_socio_comercial_socio_comercial_id
  FOREIGN KEY (socio_comercial_id) REFERENCES publicidad.socio_comercial (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.documento_socio_comercial DROP CONSTRAINT IF EXISTS fk_documento_socio_comercial_subido_por;
ALTER TABLE publicidad.documento_socio_comercial
  ADD CONSTRAINT fk_documento_socio_comercial_subido_por
  FOREIGN KEY (subido_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.expediente_kyb_socio DROP CONSTRAINT IF EXISTS fk_expediente_kyb_socio_abierto_por;
ALTER TABLE publicidad.expediente_kyb_socio
  ADD CONSTRAINT fk_expediente_kyb_socio_abierto_por
  FOREIGN KEY (abierto_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.expediente_kyb_socio DROP CONSTRAINT IF EXISTS fk_expediente_kyb_socio_resuelto_por;
ALTER TABLE publicidad.expediente_kyb_socio
  ADD CONSTRAINT fk_expediente_kyb_socio_resuelto_por
  FOREIGN KEY (resuelto_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.expediente_kyb_socio DROP CONSTRAINT IF EXISTS fk_expediente_kyb_socio_socio_comercial_id;
ALTER TABLE publicidad.expediente_kyb_socio
  ADD CONSTRAINT fk_expediente_kyb_socio_socio_comercial_id
  FOREIGN KEY (socio_comercial_id) REFERENCES publicidad.socio_comercial (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.factura_publicidad DROP CONSTRAINT IF EXISTS fk_factura_publicidad_cuenta_por_cobrar_id;
ALTER TABLE publicidad.factura_publicidad
  ADD CONSTRAINT fk_factura_publicidad_cuenta_por_cobrar_id
  FOREIGN KEY (cuenta_por_cobrar_id) REFERENCES erp.cuenta_por_cobrar (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.factura_publicidad DROP CONSTRAINT IF EXISTS fk_factura_publicidad_cuenta_publicitaria_id;
ALTER TABLE publicidad.factura_publicidad
  ADD CONSTRAINT fk_factura_publicidad_cuenta_publicitaria_id
  FOREIGN KEY (cuenta_publicitaria_id) REFERENCES publicidad.cuenta_publicitaria (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.factura_publicidad DROP CONSTRAINT IF EXISTS fk_factura_publicidad_factura_electronica_id;
ALTER TABLE publicidad.factura_publicidad
  ADD CONSTRAINT fk_factura_publicidad_factura_electronica_id
  FOREIGN KEY (factura_electronica_id) REFERENCES tarifas.factura_electronica (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.fila_importacion_catalogo DROP CONSTRAINT IF EXISTS fk_fila_importacion_catalogo_importacion_catalogo_id;
ALTER TABLE publicidad.fila_importacion_catalogo
  ADD CONSTRAINT fk_fila_importacion_catalogo_importacion_catalogo_id
  FOREIGN KEY (importacion_catalogo_id) REFERENCES publicidad.importacion_catalogo (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.fila_importacion_catalogo DROP CONSTRAINT IF EXISTS fk_fila_importacion_catalogo_publicacion_comercial_id;
ALTER TABLE publicidad.fila_importacion_catalogo
  ADD CONSTRAINT fk_fila_importacion_catalogo_publicacion_comercial_id
  FOREIGN KEY (publicacion_comercial_id) REFERENCES publicidad.publicacion_comercial (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.historial_enlace DROP CONSTRAINT IF EXISTS fk_historial_enlace_enlace_corto_id;
ALTER TABLE publicidad.historial_enlace
  ADD CONSTRAINT fk_historial_enlace_enlace_corto_id
  FOREIGN KEY (enlace_corto_id) REFERENCES publicidad.enlace_corto (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.importacion_catalogo DROP CONSTRAINT IF EXISTS fk_importacion_catalogo_cargada_por;
ALTER TABLE publicidad.importacion_catalogo
  ADD CONSTRAINT fk_importacion_catalogo_cargada_por
  FOREIGN KEY (cargada_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.importacion_catalogo DROP CONSTRAINT IF EXISTS fk_importacion_catalogo_confirmada_por;
ALTER TABLE publicidad.importacion_catalogo
  ADD CONSTRAINT fk_importacion_catalogo_confirmada_por
  FOREIGN KEY (confirmada_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.importacion_catalogo DROP CONSTRAINT IF EXISTS fk_importacion_catalogo_socio_comercial_id;
ALTER TABLE publicidad.importacion_catalogo
  ADD CONSTRAINT fk_importacion_catalogo_socio_comercial_id
  FOREIGN KEY (socio_comercial_id) REFERENCES publicidad.socio_comercial (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.impresion_anuncio DROP CONSTRAINT IF EXISTS fk_impresion_anuncio_anuncio_id;
ALTER TABLE publicidad.impresion_anuncio
  ADD CONSTRAINT fk_impresion_anuncio_anuncio_id
  FOREIGN KEY (anuncio_id) REFERENCES publicidad.anuncio (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.impresion_anuncio DROP CONSTRAINT IF EXISTS fk_impresion_anuncio_usuario_id;
ALTER TABLE publicidad.impresion_anuncio
  ADD CONSTRAINT fk_impresion_anuncio_usuario_id
  FOREIGN KEY (usuario_id) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.linea_factura_publicidad DROP CONSTRAINT IF EXISTS fk_linea_factura_publicidad_campana_publicitaria_id;
ALTER TABLE publicidad.linea_factura_publicidad
  ADD CONSTRAINT fk_linea_factura_publicidad_campana_publicitaria_id
  FOREIGN KEY (campana_publicitaria_id) REFERENCES publicidad.campana_publicitaria (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.linea_factura_publicidad DROP CONSTRAINT IF EXISTS fk_linea_factura_publicidad_factura_publicidad_id;
ALTER TABLE publicidad.linea_factura_publicidad
  ADD CONSTRAINT fk_linea_factura_publicidad_factura_publicidad_id
  FOREIGN KEY (factura_publicidad_id) REFERENCES publicidad.factura_publicidad (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.nota_credito_publicidad DROP CONSTRAINT IF EXISTS fk_nota_credito_publicidad_factura_publicidad_id;
ALTER TABLE publicidad.nota_credito_publicidad
  ADD CONSTRAINT fk_nota_credito_publicidad_factura_publicidad_id
  FOREIGN KEY (factura_publicidad_id) REFERENCES publicidad.factura_publicidad (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.paquete_asignado_socio DROP CONSTRAINT IF EXISTS fk_paquete_asignado_socio_asignado_por;
ALTER TABLE publicidad.paquete_asignado_socio
  ADD CONSTRAINT fk_paquete_asignado_socio_asignado_por
  FOREIGN KEY (asignado_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.paquete_asignado_socio DROP CONSTRAINT IF EXISTS fk_paquete_asignado_socio_paquete_socio_id;
ALTER TABLE publicidad.paquete_asignado_socio
  ADD CONSTRAINT fk_paquete_asignado_socio_paquete_socio_id
  FOREIGN KEY (paquete_socio_id) REFERENCES publicidad.paquete_socio (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.paquete_asignado_socio DROP CONSTRAINT IF EXISTS fk_paquete_asignado_socio_socio_comercial_id;
ALTER TABLE publicidad.paquete_asignado_socio
  ADD CONSTRAINT fk_paquete_asignado_socio_socio_comercial_id
  FOREIGN KEY (socio_comercial_id) REFERENCES publicidad.socio_comercial (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.paquete_socio DROP CONSTRAINT IF EXISTS fk_paquete_socio_actualizado_por;
ALTER TABLE publicidad.paquete_socio
  ADD CONSTRAINT fk_paquete_socio_actualizado_por
  FOREIGN KEY (actualizado_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.paquete_socio DROP CONSTRAINT IF EXISTS fk_paquete_socio_creado_por;
ALTER TABLE publicidad.paquete_socio
  ADD CONSTRAINT fk_paquete_socio_creado_por
  FOREIGN KEY (creado_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.paquete_socio_categoria DROP CONSTRAINT IF EXISTS fk_paquete_socio_categoria_categoria_id;
ALTER TABLE publicidad.paquete_socio_categoria
  ADD CONSTRAINT fk_paquete_socio_categoria_categoria_id
  FOREIGN KEY (categoria_id) REFERENCES publicidad.categoria_comercial (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.paquete_socio_categoria DROP CONSTRAINT IF EXISTS fk_paquete_socio_categoria_paquete_socio_id;
ALTER TABLE publicidad.paquete_socio_categoria
  ADD CONSTRAINT fk_paquete_socio_categoria_paquete_socio_id
  FOREIGN KEY (paquete_socio_id) REFERENCES publicidad.paquete_socio (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.permiso_usuario_socio DROP CONSTRAINT IF EXISTS fk_permiso_usuario_socio_otorgado_por;
ALTER TABLE publicidad.permiso_usuario_socio
  ADD CONSTRAINT fk_permiso_usuario_socio_otorgado_por
  FOREIGN KEY (otorgado_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.permiso_usuario_socio DROP CONSTRAINT IF EXISTS fk_permiso_usuario_socio_representante_socio_comercial_id;
ALTER TABLE publicidad.permiso_usuario_socio
  ADD CONSTRAINT fk_permiso_usuario_socio_representante_socio_comercial_id
  FOREIGN KEY (representante_socio_comercial_id) REFERENCES publicidad.representante_socio_comercial (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.permiso_usuario_socio DROP CONSTRAINT IF EXISTS fk_permiso_usuario_socio_revocado_por;
ALTER TABLE publicidad.permiso_usuario_socio
  ADD CONSTRAINT fk_permiso_usuario_socio_revocado_por
  FOREIGN KEY (revocado_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.pieza_creativa DROP CONSTRAINT IF EXISTS fk_pieza_creativa_anunciante_id;
ALTER TABLE publicidad.pieza_creativa
  ADD CONSTRAINT fk_pieza_creativa_anunciante_id
  FOREIGN KEY (anunciante_id) REFERENCES publicidad.anunciante (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.propuesta_destino_enlace DROP CONSTRAINT IF EXISTS fk_propuesta_destino_enlace_enlace_corto_id;
ALTER TABLE publicidad.propuesta_destino_enlace
  ADD CONSTRAINT fk_propuesta_destino_enlace_enlace_corto_id
  FOREIGN KEY (enlace_corto_id) REFERENCES publicidad.enlace_corto (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.publicacion_comercial DROP CONSTRAINT IF EXISTS fk_publicacion_comercial_categoria_id;
ALTER TABLE publicidad.publicacion_comercial
  ADD CONSTRAINT fk_publicacion_comercial_categoria_id
  FOREIGN KEY (categoria_id) REFERENCES publicidad.categoria_comercial (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.publicacion_comercial DROP CONSTRAINT IF EXISTS fk_publicacion_comercial_pieza_creativa_id;
ALTER TABLE publicidad.publicacion_comercial
  ADD CONSTRAINT fk_publicacion_comercial_pieza_creativa_id
  FOREIGN KEY (pieza_creativa_id) REFERENCES publicidad.pieza_creativa (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.publicacion_comercial DROP CONSTRAINT IF EXISTS fk_publicacion_comercial_socio_comercial_id;
ALTER TABLE publicidad.publicacion_comercial
  ADD CONSTRAINT fk_publicacion_comercial_socio_comercial_id
  FOREIGN KEY (socio_comercial_id) REFERENCES publicidad.socio_comercial (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.publicacion_guardada DROP CONSTRAINT IF EXISTS fk_publicacion_guardada_publicacion_comercial_id;
ALTER TABLE publicidad.publicacion_guardada
  ADD CONSTRAINT fk_publicacion_guardada_publicacion_comercial_id
  FOREIGN KEY (publicacion_comercial_id) REFERENCES publicidad.publicacion_comercial (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.publicacion_guardada DROP CONSTRAINT IF EXISTS fk_publicacion_guardada_usuario_id;
ALTER TABLE publicidad.publicacion_guardada
  ADD CONSTRAINT fk_publicacion_guardada_usuario_id
  FOREIGN KEY (usuario_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.publicacion_imagen DROP CONSTRAINT IF EXISTS fk_publicacion_imagen_pieza_creativa_id;
ALTER TABLE publicidad.publicacion_imagen
  ADD CONSTRAINT fk_publicacion_imagen_pieza_creativa_id
  FOREIGN KEY (pieza_creativa_id) REFERENCES publicidad.pieza_creativa (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.publicacion_imagen DROP CONSTRAINT IF EXISTS fk_publicacion_imagen_publicacion_comercial_id;
ALTER TABLE publicidad.publicacion_imagen
  ADD CONSTRAINT fk_publicacion_imagen_publicacion_comercial_id
  FOREIGN KEY (publicacion_comercial_id) REFERENCES publicidad.publicacion_comercial (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.representante_legal_anterior DROP CONSTRAINT IF EXISTS fk_representante_legal_anterior_representante_id;
ALTER TABLE publicidad.representante_legal_anterior
  ADD CONSTRAINT fk_representante_legal_anterior_representante_id
  FOREIGN KEY (representante_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.representante_legal_anterior DROP CONSTRAINT IF EXISTS fk_representante_legal_anterior_socio_comercial_id;
ALTER TABLE publicidad.representante_legal_anterior
  ADD CONSTRAINT fk_representante_legal_anterior_socio_comercial_id
  FOREIGN KEY (socio_comercial_id) REFERENCES publicidad.socio_comercial (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.representante_socio_comercial DROP CONSTRAINT IF EXISTS fk_representante_socio_comercial_registrado_por;
ALTER TABLE publicidad.representante_socio_comercial
  ADD CONSTRAINT fk_representante_socio_comercial_registrado_por
  FOREIGN KEY (registrado_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.representante_socio_comercial DROP CONSTRAINT IF EXISTS fk_representante_socio_comercial_socio_comercial_id;
ALTER TABLE publicidad.representante_socio_comercial
  ADD CONSTRAINT fk_representante_socio_comercial_socio_comercial_id
  FOREIGN KEY (socio_comercial_id) REFERENCES publicidad.socio_comercial (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.representante_socio_comercial DROP CONSTRAINT IF EXISTS fk_representante_socio_comercial_usuario_id;
ALTER TABLE publicidad.representante_socio_comercial
  ADD CONSTRAINT fk_representante_socio_comercial_usuario_id
  FOREIGN KEY (usuario_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.resena_compra DROP CONSTRAINT IF EXISTS fk_resena_compra_compra_a_aliado_id;
ALTER TABLE publicidad.resena_compra
  ADD CONSTRAINT fk_resena_compra_compra_a_aliado_id
  FOREIGN KEY (compra_a_aliado_id) REFERENCES publicidad.compra_a_aliado (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.resena_compra DROP CONSTRAINT IF EXISTS fk_resena_compra_escrita_por;
ALTER TABLE publicidad.resena_compra
  ADD CONSTRAINT fk_resena_compra_escrita_por
  FOREIGN KEY (escrita_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.resena_compra DROP CONSTRAINT IF EXISTS fk_resena_compra_publicacion_comercial_id;
ALTER TABLE publicidad.resena_compra
  ADD CONSTRAINT fk_resena_compra_publicacion_comercial_id
  FOREIGN KEY (publicacion_comercial_id) REFERENCES publicidad.publicacion_comercial (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.resena_compra DROP CONSTRAINT IF EXISTS fk_resena_compra_respondida_por;
ALTER TABLE publicidad.resena_compra
  ADD CONSTRAINT fk_resena_compra_respondida_por
  FOREIGN KEY (respondida_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.resena_compra DROP CONSTRAINT IF EXISTS fk_resena_compra_socio_comercial_id;
ALTER TABLE publicidad.resena_compra
  ADD CONSTRAINT fk_resena_compra_socio_comercial_id
  FOREIGN KEY (socio_comercial_id) REFERENCES publicidad.socio_comercial (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.revision_creativa DROP CONSTRAINT IF EXISTS fk_revision_creativa_pieza_creativa_id;
ALTER TABLE publicidad.revision_creativa
  ADD CONSTRAINT fk_revision_creativa_pieza_creativa_id
  FOREIGN KEY (pieza_creativa_id) REFERENCES publicidad.pieza_creativa (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.revision_creativa DROP CONSTRAINT IF EXISTS fk_revision_creativa_revisada_por;
ALTER TABLE publicidad.revision_creativa
  ADD CONSTRAINT fk_revision_creativa_revisada_por
  FOREIGN KEY (revisada_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.segmento_audiencia DROP CONSTRAINT IF EXISTS fk_segmento_audiencia_creado_por;
ALTER TABLE publicidad.segmento_audiencia
  ADD CONSTRAINT fk_segmento_audiencia_creado_por
  FOREIGN KEY (creado_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.socio_comercial DROP CONSTRAINT IF EXISTS fk_socio_comercial_representante_legal_id;
ALTER TABLE publicidad.socio_comercial
  ADD CONSTRAINT fk_socio_comercial_representante_legal_id
  FOREIGN KEY (representante_legal_id) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.socio_comercial DROP CONSTRAINT IF EXISTS fk_socio_comercial_verificado_por;
ALTER TABLE publicidad.socio_comercial
  ADD CONSTRAINT fk_socio_comercial_verificado_por
  FOREIGN KEY (verificado_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.sucursal_socio DROP CONSTRAINT IF EXISTS fk_sucursal_socio_socio_comercial_id;
ALTER TABLE publicidad.sucursal_socio
  ADD CONSTRAINT fk_sucursal_socio_socio_comercial_id
  FOREIGN KEY (socio_comercial_id) REFERENCES publicidad.socio_comercial (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.sucursal_usuario_socio DROP CONSTRAINT IF EXISTS fk_sucursal_usuario_socio_otorgado_por;
ALTER TABLE publicidad.sucursal_usuario_socio
  ADD CONSTRAINT fk_sucursal_usuario_socio_otorgado_por
  FOREIGN KEY (otorgado_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.sucursal_usuario_socio DROP CONSTRAINT IF EXISTS fk_sucursal_usuario_socio_representante_socio_comercial_id;
ALTER TABLE publicidad.sucursal_usuario_socio
  ADD CONSTRAINT fk_sucursal_usuario_socio_representante_socio_comercial_id
  FOREIGN KEY (representante_socio_comercial_id) REFERENCES publicidad.representante_socio_comercial (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.sucursal_usuario_socio DROP CONSTRAINT IF EXISTS fk_sucursal_usuario_socio_revocado_por;
ALTER TABLE publicidad.sucursal_usuario_socio
  ADD CONSTRAINT fk_sucursal_usuario_socio_revocado_por
  FOREIGN KEY (revocado_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE publicidad.sugerencia_socio DROP CONSTRAINT IF EXISTS fk_sugerencia_socio_compra_a_aliado_id;
ALTER TABLE publicidad.sugerencia_socio
  ADD CONSTRAINT fk_sugerencia_socio_compra_a_aliado_id
  FOREIGN KEY (compra_a_aliado_id) REFERENCES publicidad.compra_a_aliado (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.sugerencia_socio DROP CONSTRAINT IF EXISTS fk_sugerencia_socio_socio_comercial_id;
ALTER TABLE publicidad.sugerencia_socio
  ADD CONSTRAINT fk_sugerencia_socio_socio_comercial_id
  FOREIGN KEY (socio_comercial_id) REFERENCES publicidad.socio_comercial (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.sugerencia_socio DROP CONSTRAINT IF EXISTS fk_sugerencia_socio_sugerida_por;
ALTER TABLE publicidad.sugerencia_socio
  ADD CONSTRAINT fk_sugerencia_socio_sugerida_por
  FOREIGN KEY (sugerida_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE publicidad.version_pagina_enlaces DROP CONSTRAINT IF EXISTS fk_version_pagina_enlaces_pagina_enlaces_id;
ALTER TABLE publicidad.version_pagina_enlaces
  ADD CONSTRAINT fk_version_pagina_enlaces_pagina_enlaces_id
  FOREIGN KEY (pagina_enlaces_id) REFERENCES publicidad.pagina_enlaces (id) ON DELETE RESTRICT ON UPDATE CASCADE;
