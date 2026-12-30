-- hecho_del_aviso_de_medida · módulo 01 — Identidad, Usuarios y Seguridad
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS identidad.hecho_del_aviso_de_medida (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  expediente_medida_cuenta_id        UUID NOT NULL,
  mensaje_id                         UUID NOT NULL,
  hecho                              VARCHAR(20) NOT NULL,
  fuente                             VARCHAR(10),
  ocurrido_en                        TIMESTAMPTZ NOT NULL,
  registrado_en                      TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_hecho_del_aviso_de_medida PRIMARY KEY (id),
  CONSTRAINT ck_hecho_del_aviso_de_medida_hecho CHECK (hecho IN ('VISTO_EN_BANDEJA', 'CORREO_ACEPTADO', 'CORREO_RECHAZADO')),
  CONSTRAINT ck_hecho_del_aviso_de_medida_fuente CHECK (fuente IN ('AL_ENVIAR', 'REBOTE'))
);

COMMENT ON TABLE identidad.hecho_del_aviso_de_medida IS 'Módulo 01 — Identidad, Usuarios y Seguridad. [append-only] Lo que pasó con cada aviso de una medida: se mostró en la bandeja, el correo se aceptó o el correo se rechazó.';
COMMENT ON COLUMN identidad.hecho_del_aviso_de_medida.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN identidad.hecho_del_aviso_de_medida.expediente_medida_cuenta_id IS 'FK, IDX';
COMMENT ON COLUMN identidad.hecho_del_aviso_de_medida.mensaje_id IS 'identificador del envío en notificaciones.';
COMMENT ON COLUMN identidad.hecho_del_aviso_de_medida.hecho IS 'CK: VISTO_EN_BANDEJA|CORREO_ACEPTADO|CORREO_RECHAZADO';
COMMENT ON COLUMN identidad.hecho_del_aviso_de_medida.fuente IS 'de dónde salió un rechazo: el proveedor no lo aceptó, o volvió después.';
