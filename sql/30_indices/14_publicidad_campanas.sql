-- Índices y restricciones de unicidad del módulo 14 — Publicidad y Campañas
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE UNIQUE INDEX IF NOT EXISTS uq_socio_comercial_numero_documento
  ON publicidad.socio_comercial (numero_documento);

DO $nnd$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid
              JOIN pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname = 'publicidad' AND c.relname = 'uq_socio_comercial_matricula_seprec'
               AND i.indnullsnotdistinct) THEN
    DROP INDEX publicidad.uq_socio_comercial_matricula_seprec;
  END IF;
END $nnd$;
CREATE UNIQUE INDEX IF NOT EXISTS uq_socio_comercial_matricula_seprec
  ON publicidad.socio_comercial (matricula_seprec);

CREATE INDEX IF NOT EXISTS ix_socio_comercial_estado
  ON publicidad.socio_comercial (estado);

CREATE INDEX IF NOT EXISTS ix_anunciante_tipo
  ON publicidad.anunciante (tipo);

CREATE INDEX IF NOT EXISTS ix_anunciante_usuario_creador_id
  ON publicidad.anunciante (usuario_creador_id);

CREATE INDEX IF NOT EXISTS ix_anunciante_socio_comercial_id
  ON publicidad.anunciante (socio_comercial_id);

CREATE INDEX IF NOT EXISTS ix_anunciante_usuario_dueno_id
  ON publicidad.anunciante (usuario_dueno_id);

CREATE INDEX IF NOT EXISTS ix_anunciante_estado
  ON publicidad.anunciante (estado);

CREATE INDEX IF NOT EXISTS ix_cuenta_publicitaria_estado
  ON publicidad.cuenta_publicitaria (estado);

CREATE INDEX IF NOT EXISTS ix_campana_publicitaria_cuenta_publicitaria_id
  ON publicidad.campana_publicitaria (cuenta_publicitaria_id);

CREATE INDEX IF NOT EXISTS ix_campana_publicitaria_estado
  ON publicidad.campana_publicitaria (estado);

CREATE UNIQUE INDEX IF NOT EXISTS uq_espacio_publicitario_codigo
  ON publicidad.espacio_publicitario (codigo);

CREATE INDEX IF NOT EXISTS ix_conjunto_anuncios_campana_publicitaria_id
  ON publicidad.conjunto_anuncios (campana_publicitaria_id);

CREATE INDEX IF NOT EXISTS ix_conjunto_anuncios_segmento_audiencia_id
  ON publicidad.conjunto_anuncios (segmento_audiencia_id);

CREATE INDEX IF NOT EXISTS ix_conjunto_anuncios_espacio_publicitario_id
  ON publicidad.conjunto_anuncios (espacio_publicitario_id);

CREATE INDEX IF NOT EXISTS ix_conjunto_anuncios_estado
  ON publicidad.conjunto_anuncios (estado);

CREATE INDEX IF NOT EXISTS ix_pieza_creativa_anunciante_id
  ON publicidad.pieza_creativa (anunciante_id);

CREATE INDEX IF NOT EXISTS ix_pieza_creativa_estado_moderacion
  ON publicidad.pieza_creativa (estado_moderacion);

CREATE INDEX IF NOT EXISTS ix_publicacion_comercial_socio_comercial_id
  ON publicidad.publicacion_comercial (socio_comercial_id);

CREATE INDEX IF NOT EXISTS ix_publicacion_comercial_pieza_creativa_id
  ON publicidad.publicacion_comercial (pieza_creativa_id);

CREATE INDEX IF NOT EXISTS ix_publicacion_comercial_categoria_id
  ON publicidad.publicacion_comercial (categoria_id);

CREATE INDEX IF NOT EXISTS ix_publicacion_comercial_estado
  ON publicidad.publicacion_comercial (estado);

CREATE INDEX IF NOT EXISTS ix_compra_a_aliado_publicacion_comercial_id
  ON publicidad.compra_a_aliado (publicacion_comercial_id);

CREATE INDEX IF NOT EXISTS ix_compra_a_aliado_socio_comercial_id
  ON publicidad.compra_a_aliado (socio_comercial_id);

CREATE INDEX IF NOT EXISTS ix_compra_a_aliado_comprada_por
  ON publicidad.compra_a_aliado (comprada_por);

DO $nnd$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid
              JOIN pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname = 'publicidad' AND c.relname = 'uq_compra_a_aliado_retencion_id'
               AND i.indnullsnotdistinct) THEN
    DROP INDEX publicidad.uq_compra_a_aliado_retencion_id;
  END IF;
END $nnd$;
CREATE UNIQUE INDEX IF NOT EXISTS uq_compra_a_aliado_retencion_id
  ON publicidad.compra_a_aliado (retencion_id);

CREATE INDEX IF NOT EXISTS ix_compra_a_aliado_estado
  ON publicidad.compra_a_aliado (estado);

CREATE UNIQUE INDEX IF NOT EXISTS uq_compra_a_aliado_clave_idempotencia
  ON publicidad.compra_a_aliado (clave_idempotencia);

CREATE INDEX IF NOT EXISTS ix_compra_a_aliado_pieza_creativa_id
  ON publicidad.compra_a_aliado (pieza_creativa_id);

CREATE INDEX IF NOT EXISTS ix_compra_a_aliado_sucursal_socio_id
  ON publicidad.compra_a_aliado (sucursal_socio_id);

CREATE INDEX IF NOT EXISTS ix_sucursal_socio_socio_comercial_id
  ON publicidad.sucursal_socio (socio_comercial_id);

CREATE INDEX IF NOT EXISTS ix_sucursal_socio_estado
  ON publicidad.sucursal_socio (estado);

CREATE UNIQUE INDEX IF NOT EXISTS uq_sucursal_socio_clave_idempotencia
  ON publicidad.sucursal_socio (clave_idempotencia);

CREATE INDEX IF NOT EXISTS ix_publicacion_imagen_publicacion_comercial_id
  ON publicidad.publicacion_imagen (publicacion_comercial_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_publicacion_imagen_pieza_creativa_id
  ON publicidad.publicacion_imagen (pieza_creativa_id);

CREATE INDEX IF NOT EXISTS ix_publicacion_guardada_usuario_id
  ON publicidad.publicacion_guardada (usuario_id);

CREATE INDEX IF NOT EXISTS ix_publicacion_guardada_publicacion_comercial_id
  ON publicidad.publicacion_guardada (publicacion_comercial_id);

CREATE INDEX IF NOT EXISTS ix_codigo_de_entrega_compra_a_aliado_id
  ON publicidad.codigo_de_entrega (compra_a_aliado_id);

CREATE INDEX IF NOT EXISTS ix_representante_socio_comercial_socio_comercial_id
  ON publicidad.representante_socio_comercial (socio_comercial_id);

CREATE INDEX IF NOT EXISTS ix_representante_socio_comercial_usuario_id
  ON publicidad.representante_socio_comercial (usuario_id);

CREATE INDEX IF NOT EXISTS ix_permiso_usuario_socio_representante_socio_comercial_id
  ON publicidad.permiso_usuario_socio (representante_socio_comercial_id);

CREATE INDEX IF NOT EXISTS ix_sucursal_usuario_socio_representante_socio_comercial_id
  ON publicidad.sucursal_usuario_socio (representante_socio_comercial_id);

CREATE INDEX IF NOT EXISTS ix_sucursal_usuario_socio_sucursal_id
  ON publicidad.sucursal_usuario_socio (sucursal_id);

CREATE INDEX IF NOT EXISTS ix_beneficiario_final_socio_socio_comercial_id
  ON publicidad.beneficiario_final_socio (socio_comercial_id);

CREATE INDEX IF NOT EXISTS ix_representante_legal_anterior_socio_comercial_id
  ON publicidad.representante_legal_anterior (socio_comercial_id);

CREATE INDEX IF NOT EXISTS ix_declaracion_sin_vinculo_socio_comercial_id
  ON publicidad.declaracion_sin_vinculo (socio_comercial_id);

CREATE INDEX IF NOT EXISTS ix_coincidencia_por_aclarar_socio_comercial_id
  ON publicidad.coincidencia_por_aclarar (socio_comercial_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_coincidencia_por_aclarar_cribado_id
  ON publicidad.coincidencia_por_aclarar (cribado_id);

CREATE INDEX IF NOT EXISTS ix_cribado_de_socio_socio_comercial_id
  ON publicidad.cribado_de_socio (socio_comercial_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_cribado_de_socio_cribado_id
  ON publicidad.cribado_de_socio (cribado_id);

CREATE INDEX IF NOT EXISTS ix_actuacion_expediente_kyb_socio_comercial_id
  ON publicidad.actuacion_expediente_kyb (socio_comercial_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_paquete_socio_codigo
  ON publicidad.paquete_socio (codigo);

CREATE INDEX IF NOT EXISTS ix_paquete_socio_categoria_paquete_socio_id
  ON publicidad.paquete_socio_categoria (paquete_socio_id);

CREATE INDEX IF NOT EXISTS ix_paquete_socio_categoria_categoria_id
  ON publicidad.paquete_socio_categoria (categoria_id);

CREATE INDEX IF NOT EXISTS ix_paquete_asignado_socio_socio_comercial_id
  ON publicidad.paquete_asignado_socio (socio_comercial_id);

CREATE INDEX IF NOT EXISTS ix_paquete_asignado_socio_paquete_socio_id
  ON publicidad.paquete_asignado_socio (paquete_socio_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_paquete_asignado_socio_clave_idempotencia
  ON publicidad.paquete_asignado_socio (clave_idempotencia);

CREATE UNIQUE INDEX IF NOT EXISTS uq_expediente_kyb_socio_socio_comercial_id
  ON publicidad.expediente_kyb_socio (socio_comercial_id);

CREATE INDEX IF NOT EXISTS ix_expediente_kyb_socio_estado
  ON publicidad.expediente_kyb_socio (estado);

CREATE UNIQUE INDEX IF NOT EXISTS uq_expediente_kyb_socio_clave_idempotencia
  ON publicidad.expediente_kyb_socio (clave_idempotencia);

CREATE INDEX IF NOT EXISTS ix_documento_socio_comercial_socio_comercial_id
  ON publicidad.documento_socio_comercial (socio_comercial_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_documento_socio_comercial_clave_objeto
  ON publicidad.documento_socio_comercial (clave_objeto);

CREATE UNIQUE INDEX IF NOT EXISTS uq_documento_socio_comercial_clave_idempotencia
  ON publicidad.documento_socio_comercial (clave_idempotencia);

CREATE INDEX IF NOT EXISTS ix_importacion_catalogo_socio_comercial_id
  ON publicidad.importacion_catalogo (socio_comercial_id);

CREATE INDEX IF NOT EXISTS ix_importacion_catalogo_estado
  ON publicidad.importacion_catalogo (estado);

CREATE UNIQUE INDEX IF NOT EXISTS uq_importacion_catalogo_clave_idempotencia
  ON publicidad.importacion_catalogo (clave_idempotencia);

CREATE INDEX IF NOT EXISTS ix_fila_importacion_catalogo_importacion_catalogo_id
  ON publicidad.fila_importacion_catalogo (importacion_catalogo_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_fila_importacion_catalogo_importacion_catalogo_id_n_8bc80a
  ON publicidad.fila_importacion_catalogo (importacion_catalogo_id, numero_fila);

CREATE UNIQUE INDEX IF NOT EXISTS uq_enlace_corto_codigo
  ON publicidad.enlace_corto (codigo);

CREATE INDEX IF NOT EXISTS ix_enlace_corto_estado
  ON publicidad.enlace_corto (estado);

CREATE INDEX IF NOT EXISTS ix_propuesta_destino_enlace_enlace_corto_id
  ON publicidad.propuesta_destino_enlace (enlace_corto_id);

CREATE INDEX IF NOT EXISTS ix_propuesta_destino_enlace_estado
  ON publicidad.propuesta_destino_enlace (estado);

CREATE INDEX IF NOT EXISTS ix_historial_enlace_enlace_corto_id
  ON publicidad.historial_enlace (enlace_corto_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_pagina_enlaces_codigo
  ON publicidad.pagina_enlaces (codigo);

CREATE INDEX IF NOT EXISTS ix_version_pagina_enlaces_pagina_enlaces_id
  ON publicidad.version_pagina_enlaces (pagina_enlaces_id);

CREATE INDEX IF NOT EXISTS ix_version_pagina_enlaces_estado
  ON publicidad.version_pagina_enlaces (estado);

CREATE UNIQUE INDEX IF NOT EXISTS uq_termino_sentimiento_termino
  ON publicidad.termino_sentimiento (termino);

CREATE UNIQUE INDEX IF NOT EXISTS uq_categoria_comercial_codigo
  ON publicidad.categoria_comercial (codigo);

CREATE UNIQUE INDEX IF NOT EXISTS uq_resena_compra_compra_a_aliado_id
  ON publicidad.resena_compra (compra_a_aliado_id);

CREATE INDEX IF NOT EXISTS ix_resena_compra_publicacion_comercial_id
  ON publicidad.resena_compra (publicacion_comercial_id);

CREATE INDEX IF NOT EXISTS ix_resena_compra_socio_comercial_id
  ON publicidad.resena_compra (socio_comercial_id);

CREATE INDEX IF NOT EXISTS ix_resena_compra_escrita_por
  ON publicidad.resena_compra (escrita_por);

CREATE INDEX IF NOT EXISTS ix_resena_compra_estado_moderacion
  ON publicidad.resena_compra (estado_moderacion);

CREATE UNIQUE INDEX IF NOT EXISTS uq_resena_compra_clave_idempotencia
  ON publicidad.resena_compra (clave_idempotencia);

CREATE INDEX IF NOT EXISTS ix_denuncia_resena_resena_compra_id
  ON publicidad.denuncia_resena (resena_compra_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_denuncia_resena_clave_idempotencia
  ON publicidad.denuncia_resena (clave_idempotencia);

CREATE INDEX IF NOT EXISTS ix_sugerencia_socio_socio_comercial_id
  ON publicidad.sugerencia_socio (socio_comercial_id);

CREATE INDEX IF NOT EXISTS ix_sugerencia_socio_compra_a_aliado_id
  ON publicidad.sugerencia_socio (compra_a_aliado_id);

CREATE INDEX IF NOT EXISTS ix_sugerencia_socio_sugerida_por
  ON publicidad.sugerencia_socio (sugerida_por);

CREATE INDEX IF NOT EXISTS ix_sugerencia_socio_estado
  ON publicidad.sugerencia_socio (estado);

CREATE UNIQUE INDEX IF NOT EXISTS uq_sugerencia_socio_clave_idempotencia
  ON publicidad.sugerencia_socio (clave_idempotencia);

CREATE INDEX IF NOT EXISTS ix_compra_a_aliado_operacion_compra_a_aliado_id
  ON publicidad.compra_a_aliado_operacion (compra_a_aliado_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_compra_a_aliado_operacion_clave_idempotencia
  ON publicidad.compra_a_aliado_operacion (clave_idempotencia);

CREATE INDEX IF NOT EXISTS ix_revision_creativa_pieza_creativa_id
  ON publicidad.revision_creativa (pieza_creativa_id);

CREATE INDEX IF NOT EXISTS ix_anuncio_conjunto_anuncios_id
  ON publicidad.anuncio (conjunto_anuncios_id);

CREATE INDEX IF NOT EXISTS ix_anuncio_pieza_creativa_id
  ON publicidad.anuncio (pieza_creativa_id);

CREATE INDEX IF NOT EXISTS ix_anuncio_estado
  ON publicidad.anuncio (estado);

CREATE INDEX IF NOT EXISTS ix_impresion_anuncio_anuncio_id
  ON publicidad.impresion_anuncio (anuncio_id);

CREATE INDEX IF NOT EXISTS ix_impresion_anuncio_usuario_id
  ON publicidad.impresion_anuncio (usuario_id);

CREATE INDEX IF NOT EXISTS ix_impresion_anuncio_mostrada_en
  ON publicidad.impresion_anuncio (mostrada_en);

CREATE INDEX IF NOT EXISTS ix_clic_anuncio_impresion_id
  ON publicidad.clic_anuncio (impresion_id);

CREATE INDEX IF NOT EXISTS ix_clic_anuncio_usuario_id
  ON publicidad.clic_anuncio (usuario_id);

CREATE INDEX IF NOT EXISTS ix_clic_anuncio_clic_en
  ON publicidad.clic_anuncio (clic_en);

CREATE INDEX IF NOT EXISTS ix_conversion_anuncio_clic_id
  ON publicidad.conversion_anuncio (clic_id);

CREATE INDEX IF NOT EXISTS ix_conversion_anuncio_impresion_id
  ON publicidad.conversion_anuncio (impresion_id);

CREATE INDEX IF NOT EXISTS ix_conversion_anuncio_referencia_id
  ON publicidad.conversion_anuncio (referencia_id);

CREATE INDEX IF NOT EXISTS ix_factura_publicidad_cuenta_publicitaria_id
  ON publicidad.factura_publicidad (cuenta_publicitaria_id);

CREATE INDEX IF NOT EXISTS ix_factura_publicidad_estado
  ON publicidad.factura_publicidad (estado);

DO $nnd$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid
              JOIN pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname = 'publicidad' AND c.relname = 'uq_linea_factura_publicidad_campana_publicitaria_id_pe_20bf98'
               AND NOT i.indnullsnotdistinct) THEN
    DROP INDEX publicidad.uq_linea_factura_publicidad_campana_publicitaria_id_pe_20bf98;
  END IF;
END $nnd$;
CREATE UNIQUE INDEX IF NOT EXISTS uq_linea_factura_publicidad_campana_publicitaria_id_pe_20bf98
  ON publicidad.linea_factura_publicidad (campana_publicitaria_id, periodo_consumo, factura_publicidad_id) NULLS NOT DISTINCT;

CREATE INDEX IF NOT EXISTS ix_linea_factura_publicidad_campana_publicitaria_id
  ON publicidad.linea_factura_publicidad (campana_publicitaria_id);

CREATE INDEX IF NOT EXISTS ix_nota_credito_publicidad_factura_publicidad_id
  ON publicidad.nota_credito_publicidad (factura_publicidad_id);

CREATE INDEX IF NOT EXISTS ix_nota_credito_publicidad_estado
  ON publicidad.nota_credito_publicidad (estado);

CREATE INDEX IF NOT EXISTS ix_cobro_de_factura_publicidad_factura_publicidad_id
  ON publicidad.cobro_de_factura_publicidad (factura_publicidad_id);
