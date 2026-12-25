-- indicador_sin_valor · módulo 09 — Auditoría, Reportes y Cumplimiento
-- clase de dominio: IndicadorSinValor
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS auditoria.indicador_sin_valor (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  codigo                             VARCHAR(40) NOT NULL,
  periodo                            VARCHAR(10) NOT NULL,
  unidad                             VARCHAR(15),
  motivo                             VARCHAR(25) NOT NULL,
  reconstruible                      BOOLEAN DEFAULT FALSE NOT NULL,
  calculado_en                       TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_indicador_sin_valor PRIMARY KEY (id),
  CONSTRAINT ck_indicador_sin_valor_motivo CHECK (motivo IN ('FUENTE_NO_CONFIGURADA', 'MUESTRA_INSUFICIENTE', 'NO_IMPLEMENTADO', 'SIN_DATOS', 'SIN_HISTORIA'))
);

COMMENT ON TABLE auditoria.indicador_sin_valor IS 'Módulo 09 — Auditoría, Reportes y Cumplimiento. Los períodos en que un indicador no tiene valor, con el motivo: no hubo datos, la muestra no alcanza, falta la fuente o esa foto ya no se puede reconstruir.';
COMMENT ON COLUMN auditoria.indicador_sin_valor.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN auditoria.indicador_sin_valor.codigo IS 'UQ+periodo+unidad';
COMMENT ON COLUMN auditoria.indicador_sin_valor.unidad IS 'NULL';
COMMENT ON COLUMN auditoria.indicador_sin_valor.motivo IS 'CK';
