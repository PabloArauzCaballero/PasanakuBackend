---
tags:
  - moc
  - modulo/14-publicidad-y-campanas
modulo: "14 — Publicidad y Campañas"
relaciones_fk: 92
---

# 14 — Publicidad y Campañas · relaciones

Las **92 claves foráneas** que salen de las tablas de este módulo.

[[_Relaciones|← Todas las relaciones]] · [[Index]]

| Relación | Destino | Cruza | Opcional |
| --- | --- | :-: | :-: |
| [[actuacion_expediente_kyb.realizada_por → usuario]] | [[usuario]] | ↗ 01 | no |
| [[actuacion_expediente_kyb.socio_comercial_id → socio_comercial]] | [[socio_comercial]] | — | no |
| [[anunciante.socio_comercial_id → socio_comercial]] | [[socio_comercial]] | — | sí |
| [[anuncio.conjunto_anuncios_id → conjunto_anuncios]] | [[conjunto_anuncios]] | — | no |
| [[anuncio.pieza_creativa_id → pieza_creativa]] | [[pieza_creativa]] | — | no |
| [[beneficiario_final_socio.declarado_por → usuario]] | [[usuario]] | ↗ 01 | no |
| [[beneficiario_final_socio.socio_comercial_id → socio_comercial]] | [[socio_comercial]] | — | no |
| [[campana_publicitaria.aprobada_por → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[campana_publicitaria.cuenta_publicitaria_id → cuenta_publicitaria]] | [[cuenta_publicitaria]] | — | no |
| [[clic_anuncio.impresion_id → impresion_anuncio]] | [[impresion_anuncio]] | — | no |
| [[clic_anuncio.usuario_id → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[codigo_de_entrega.compra_a_aliado_id → compra_a_aliado]] | [[compra_a_aliado]] | — | no |
| [[coincidencia_por_aclarar.aclarada_por → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[coincidencia_por_aclarar.confirmada_por → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[coincidencia_por_aclarar.socio_comercial_id → socio_comercial]] | [[socio_comercial]] | — | no |
| [[compra_a_aliado.comprada_por → usuario]] | [[usuario]] | ↗ 01 | no |
| [[compra_a_aliado.entregada_por → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[compra_a_aliado.publicacion_comercial_id → publicacion_comercial]] | [[publicacion_comercial]] | — | no |
| [[compra_a_aliado.socio_comercial_id → socio_comercial]] | [[socio_comercial]] | — | no |
| [[compra_a_aliado.sucursal_socio_id → sucursal_socio]] | [[sucursal_socio]] | — | sí |
| [[compra_a_aliado_operacion.compra_a_aliado_id → compra_a_aliado]] | [[compra_a_aliado]] | — | no |
| [[conjunto_anuncios.campana_publicitaria_id → campana_publicitaria]] | [[campana_publicitaria]] | — | no |
| [[conjunto_anuncios.espacio_publicitario_id → espacio_publicitario]] | [[espacio_publicitario]] | — | no |
| [[conjunto_anuncios.segmento_audiencia_id → segmento_audiencia]] | [[segmento_audiencia]] | — | no |
| [[conversion_anuncio.clic_id → clic_anuncio]] | [[clic_anuncio]] | — | sí |
| [[conversion_anuncio.impresion_id → impresion_anuncio]] | [[impresion_anuncio]] | — | sí |
| [[cribado_de_socio.liberado_por → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[cribado_de_socio.representante_id → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[cribado_de_socio.resuelto_por → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[cribado_de_socio.socio_comercial_id → socio_comercial]] | [[socio_comercial]] | — | no |
| [[cuenta_publicitaria.anunciante_id → anunciante]] | [[anunciante]] | — | no |
| [[denuncia_resena.denunciada_por → usuario]] | [[usuario]] | ↗ 01 | no |
| [[denuncia_resena.resena_compra_id → resena_compra]] | [[resena_compra]] | — | no |
| [[documento_socio_comercial.socio_comercial_id → socio_comercial]] | [[socio_comercial]] | — | no |
| [[documento_socio_comercial.subido_por → usuario]] | [[usuario]] | ↗ 01 | no |
| [[expediente_kyb_socio.abierto_por → usuario]] | [[usuario]] | ↗ 01 | no |
| [[expediente_kyb_socio.resuelto_por → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[expediente_kyb_socio.socio_comercial_id → socio_comercial]] | [[socio_comercial]] | — | no |
| [[factura_publicidad.cuenta_por_cobrar_id → cuenta_por_cobrar]] | [[cuenta_por_cobrar]] | ↗ 13 | sí |
| [[factura_publicidad.cuenta_publicitaria_id → cuenta_publicitaria]] | [[cuenta_publicitaria]] | — | no |
| [[factura_publicidad.factura_electronica_id → factura_electronica]] | [[factura_electronica]] | ↗ 11 | sí |
| [[fila_importacion_catalogo.importacion_catalogo_id → importacion_catalogo]] | [[importacion_catalogo]] | — | no |
| [[fila_importacion_catalogo.publicacion_comercial_id → publicacion_comercial]] | [[publicacion_comercial]] | — | sí |
| [[importacion_catalogo.cargada_por → usuario]] | [[usuario]] | ↗ 01 | no |
| [[importacion_catalogo.confirmada_por → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[importacion_catalogo.socio_comercial_id → socio_comercial]] | [[socio_comercial]] | — | no |
| [[impresion_anuncio.anuncio_id → anuncio]] | [[anuncio]] | — | no |
| [[impresion_anuncio.usuario_id → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[paquete_asignado_socio.asignado_por → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[paquete_asignado_socio.paquete_socio_id → paquete_socio]] | [[paquete_socio]] | — | no |
| [[paquete_asignado_socio.socio_comercial_id → socio_comercial]] | [[socio_comercial]] | — | no |
| [[paquete_socio.actualizado_por → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[paquete_socio.creado_por → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[paquete_socio_categoria.categoria_id → categoria_comercial]] | [[categoria_comercial]] | — | no |
| [[paquete_socio_categoria.paquete_socio_id → paquete_socio]] | [[paquete_socio]] | — | no |
| [[permiso_usuario_socio.otorgado_por → usuario]] | [[usuario]] | ↗ 01 | no |
| [[permiso_usuario_socio.representante_socio_comercial_id → representante_socio_comercial]] | [[representante_socio_comercial]] | — | no |
| [[permiso_usuario_socio.revocado_por → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[pieza_creativa.anunciante_id → anunciante]] | [[anunciante]] | — | no |
| [[posible_vinculo_negocio.beneficiario_final_socio_id → beneficiario_final_socio]] | [[beneficiario_final_socio]] | — | no |
| [[posible_vinculo_negocio.persona_id → usuario]] | [[usuario]] | ↗ 01 | no |
| [[posible_vinculo_negocio.resuelto_por → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[posible_vinculo_negocio.socio_comercial_id → socio_comercial]] | [[socio_comercial]] | — | no |
| [[publicacion_comercial.categoria_id → categoria_comercial]] | [[categoria_comercial]] | — | sí |
| [[publicacion_comercial.pieza_creativa_id → pieza_creativa]] | [[pieza_creativa]] | — | no |
| [[publicacion_comercial.socio_comercial_id → socio_comercial]] | [[socio_comercial]] | — | no |
| [[publicacion_guardada.publicacion_comercial_id → publicacion_comercial]] | [[publicacion_comercial]] | — | no |
| [[publicacion_guardada.usuario_id → usuario]] | [[usuario]] | ↗ 01 | no |
| [[publicacion_imagen.pieza_creativa_id → pieza_creativa]] | [[pieza_creativa]] | — | no |
| [[publicacion_imagen.publicacion_comercial_id → publicacion_comercial]] | [[publicacion_comercial]] | — | no |
| [[representante_legal_anterior.representante_id → usuario]] | [[usuario]] | ↗ 01 | no |
| [[representante_legal_anterior.socio_comercial_id → socio_comercial]] | [[socio_comercial]] | — | no |
| [[representante_socio_comercial.registrado_por → usuario]] | [[usuario]] | ↗ 01 | no |
| [[representante_socio_comercial.socio_comercial_id → socio_comercial]] | [[socio_comercial]] | — | no |
| [[representante_socio_comercial.usuario_id → usuario]] | [[usuario]] | ↗ 01 | no |
| [[resena_compra.compra_a_aliado_id → compra_a_aliado]] | [[compra_a_aliado]] | — | no |
| [[resena_compra.escrita_por → usuario]] | [[usuario]] | ↗ 01 | no |
| [[resena_compra.publicacion_comercial_id → publicacion_comercial]] | [[publicacion_comercial]] | — | no |
| [[resena_compra.respondida_por → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[resena_compra.socio_comercial_id → socio_comercial]] | [[socio_comercial]] | — | no |
| [[revision_creativa.pieza_creativa_id → pieza_creativa]] | [[pieza_creativa]] | — | no |
| [[revision_creativa.revisada_por → usuario]] | [[usuario]] | ↗ 01 | no |
| [[segmento_audiencia.creado_por → usuario]] | [[usuario]] | ↗ 01 | no |
| [[socio_comercial.representante_legal_id → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[socio_comercial.verificado_por → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[sucursal_socio.socio_comercial_id → socio_comercial]] | [[socio_comercial]] | — | no |
| [[sucursal_usuario_socio.otorgado_por → usuario]] | [[usuario]] | ↗ 01 | no |
| [[sucursal_usuario_socio.representante_socio_comercial_id → representante_socio_comercial]] | [[representante_socio_comercial]] | — | no |
| [[sucursal_usuario_socio.revocado_por → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[sugerencia_socio.compra_a_aliado_id → compra_a_aliado]] | [[compra_a_aliado]] | — | no |
| [[sugerencia_socio.socio_comercial_id → socio_comercial]] | [[socio_comercial]] | — | no |
| [[sugerencia_socio.sugerida_por → usuario]] | [[usuario]] | ↗ 01 | no |
