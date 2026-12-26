-- tarjeta_de_tablero · módulo 09 — Auditoría, Reportes y Cumplimiento
-- clase de dominio: TarjetaDeTablero
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS auditoria.tarjeta_de_tablero (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  tablero_id                         UUID NOT NULL,
  orden                              SMALLINT NOT NULL,
  codigo                             VARCHAR(40) NOT NULL,
  forma                              VARCHAR(10) NOT NULL,
  CONSTRAINT pk_tarjeta_de_tablero PRIMARY KEY (id),
  CONSTRAINT ck_tarjeta_de_tablero_forma CHECK (forma IN ('BARRAS', 'CIFRA', 'LINEA', 'TABLA'))
);

COMMENT ON TABLE auditoria.tarjeta_de_tablero IS 'Módulo 09 — Auditoría, Reportes y Cumplimiento. Un indicador dentro de un tablero: cuál, en qué lugar y con qué gráfico.';
COMMENT ON COLUMN auditoria.tarjeta_de_tablero.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN auditoria.tarjeta_de_tablero.tablero_id IS 'FK, UQ+codigo';
COMMENT ON COLUMN auditoria.tarjeta_de_tablero.forma IS 'CK';
