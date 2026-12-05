-- denuncia_resena · módulo 14 — Publicidad y Campañas
-- clase de dominio: DenunciaResena
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.denuncia_resena (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  resena_compra_id                   UUID NOT NULL,
  denunciada_por                     UUID NOT NULL,
  motivo                             VARCHAR(20) NOT NULL,
  detalle                            VARCHAR(500),
  estado                             VARCHAR(12) NOT NULL,
  creada_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_denuncia_resena PRIMARY KEY (id),
  CONSTRAINT ck_denuncia_resena_motivo CHECK (motivo IN ('DATOS_PERSONALES', 'FALSA', 'OFENSIVA', 'OTRO', 'SPAM')),
  CONSTRAINT ck_denuncia_resena_estado CHECK (estado IN ('ABIERTA', 'DESCARTADA', 'PROCEDENTE'))
);

COMMENT ON TABLE publicidad.denuncia_resena IS 'Módulo 14 — Publicidad y Campañas. la denuncia de una reseña por parte de cualquier persona con sesión, con su motivo.

Para qué sirve: el botón «Denunciar» de D8: una reseña denunciada pasa a EN_REVISION y entra a la bandeja de moderación; el socio no la puede borrar por su cuenta.';
COMMENT ON COLUMN publicidad.denuncia_resena.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.denuncia_resena.resena_compra_id IS 'la reseña denunciada.';
COMMENT ON COLUMN publicidad.denuncia_resena.denunciada_por IS 'quien denuncia; una denuncia por persona y reseña.';
COMMENT ON COLUMN publicidad.denuncia_resena.motivo IS 'OFENSIVA, DATOS_PERSONALES, FALSA, SPAM u OTRO.';
COMMENT ON COLUMN publicidad.denuncia_resena.detalle IS 'texto opcional de quien denuncia, filtrado igual que la reseña.';
COMMENT ON COLUMN publicidad.denuncia_resena.estado IS 'ABIERTA hasta que moderación la resuelve PROCEDENTE o DESCARTADA.';
COMMENT ON COLUMN publicidad.denuncia_resena.creada_en IS 'cuándo se denunció.';
