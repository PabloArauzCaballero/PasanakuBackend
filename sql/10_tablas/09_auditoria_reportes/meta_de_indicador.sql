-- meta_de_indicador · módulo 09 — Auditoría, Reportes y Cumplimiento
-- clase de dominio: MetaDeIndicador
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS auditoria.meta_de_indicador (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  codigo                             VARCHAR(40) NOT NULL,
  unidad                             VARCHAR(15) NOT NULL,
  periodo                            VARCHAR(10) NOT NULL,
  valor                              NUMERIC(16,4) NOT NULL,
  estado                             VARCHAR(10) NOT NULL,
  propuesta_por                      UUID NOT NULL,
  propuesta_en                       TIMESTAMPTZ NOT NULL,
  aprobada_por                       UUID,
  aprobada_en                        TIMESTAMPTZ,
  version                            INTEGER DEFAULT 0 NOT NULL,
  CONSTRAINT pk_meta_de_indicador PRIMARY KEY (id),
  CONSTRAINT ck_meta_de_indicador_estado CHECK (estado IN ('APROBADA', 'PROPUESTA'))
);

COMMENT ON TABLE auditoria.meta_de_indicador IS 'Módulo 09 — Auditoría, Reportes y Cumplimiento. La meta de un indicador para un periodo: quién la propuso y quién la aprobó.';
COMMENT ON COLUMN auditoria.meta_de_indicador.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN auditoria.meta_de_indicador.codigo IS 'UQ+unidad+periodo';
COMMENT ON COLUMN auditoria.meta_de_indicador.estado IS 'CK';
COMMENT ON COLUMN auditoria.meta_de_indicador.aprobada_por IS 'NULL';
COMMENT ON COLUMN auditoria.meta_de_indicador.aprobada_en IS 'NULL';
