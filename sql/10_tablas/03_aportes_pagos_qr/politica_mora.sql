-- politica_mora · módulo 03 — Aportes, Pagos QR y Conciliación
-- clase de dominio: PoliticaMora
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS aportes.politica_mora (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  grupo_id                           UUID,
  dias_gracia                        SMALLINT NOT NULL,
  tipo_recargo                       VARCHAR(20) NOT NULL,
  valor_recargo                      NUMERIC(10,2) NOT NULL,
  tope_recargo                       NUMERIC(14,2) NOT NULL,
  moneda                             CHAR(3),
  dias_para_mora_grave               SMALLINT NOT NULL,
  dias_para_incumplimiento           SMALLINT NOT NULL,
  aplica_automatico                  BOOLEAN DEFAULT FALSE NOT NULL,
  vigente_desde                      TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_politica_mora PRIMARY KEY (id),
  CONSTRAINT ck_politica_mora_tipo_recargo CHECK (tipo_recargo IN ('FIJO', 'PORCENTUAL'))
);

-- Evolucion: CHECK ESTRECHADO (ver CK_ESTRECHADOS en modelo.py). El ADD revalida
-- las filas existentes: falla si queda alguna con un valor retirado, sin tocar el CHECK viejo.
ALTER TABLE aportes.politica_mora DROP CONSTRAINT IF EXISTS ck_politica_mora_tipo_recargo,
  ADD CONSTRAINT ck_politica_mora_tipo_recargo CHECK (tipo_recargo IN ('FIJO', 'PORCENTUAL'));

COMMENT ON TABLE aportes.politica_mora IS 'Módulo 03 — Aportes, Pagos QR y Conciliación. Las reglas de recargo por atraso: cuántos días de gracia, qué tipo de recargo, cuánto, con qué tope, y a partir de cuántos días se considera mora grave o incumplimiento.';
COMMENT ON COLUMN aportes.politica_mora.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN aportes.politica_mora.grupo_id IS 'FK, NULL';
COMMENT ON COLUMN aportes.politica_mora.tipo_recargo IS 'CK';
COMMENT ON COLUMN aportes.politica_mora.vigente_desde IS 'Desde cuándo rige esta versión de la fila: las condiciones se versionan, no se pisan.';
