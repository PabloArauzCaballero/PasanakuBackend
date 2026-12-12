-- traspaso_cupo · módulo 02 — Grupos, Cupos, Turnos y Gobernanza
-- clase de dominio: TraspasoCupo
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS grupos.traspaso_cupo (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  cupo_id                            UUID NOT NULL,
  participante_origen_id             UUID NOT NULL,
  participante_destino_id            UUID NOT NULL,
  motivo                             VARCHAR(30) NOT NULL,
  deuda_transferida                  NUMERIC(14,2) NOT NULL,
  moneda                             CHAR(3),
  derecho_cobro_transferido          BOOLEAN DEFAULT FALSE NOT NULL,
  aprobado_por_acuerdo_id            UUID,
  fecha                              TIMESTAMPTZ NOT NULL,
  revertido_en                       TIMESTAMPTZ,
  CONSTRAINT pk_traspaso_cupo PRIMARY KEY (id),
  CONSTRAINT ck_traspaso_cupo_motivo CHECK (motivo IN ('REEMPLAZO_POR_MORA', 'RETIRO', 'VENTA')),
  CONSTRAINT ck_traspaso_cupo_deuda_transferida CHECK (deuda_transferida >= 0)
);

-- Evolucion: CHECK ampliado (ver CK_AMPLIADOS en modelo.py).
ALTER TABLE grupos.traspaso_cupo DROP CONSTRAINT IF EXISTS ck_traspaso_cupo_deuda_transferida;
ALTER TABLE grupos.traspaso_cupo ADD CONSTRAINT ck_traspaso_cupo_deuda_transferida CHECK (deuda_transferida >= 0);

COMMENT ON TABLE grupos.traspaso_cupo IS 'Módulo 02 — Grupos, Cupos, Turnos y Gobernanza. El cambio de manos de un cupo, de un participante a otro, con lo que se transfiere y lo que no.';
COMMENT ON COLUMN grupos.traspaso_cupo.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN grupos.traspaso_cupo.cupo_id IS 'FK, IDX';
COMMENT ON COLUMN grupos.traspaso_cupo.participante_origen_id IS 'FK';
COMMENT ON COLUMN grupos.traspaso_cupo.participante_destino_id IS 'FK';
COMMENT ON COLUMN grupos.traspaso_cupo.motivo IS 'CK';
COMMENT ON COLUMN grupos.traspaso_cupo.deuda_transferida IS 'CK: >= 0';
COMMENT ON COLUMN grupos.traspaso_cupo.aprobado_por_acuerdo_id IS 'FK, NULL';
COMMENT ON COLUMN grupos.traspaso_cupo.revertido_en IS 'NULL';
