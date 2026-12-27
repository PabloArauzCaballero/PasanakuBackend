-- entrega_fondo · módulo 04 — Entregas de Fondo
-- clase de dominio: EntregaFondo
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS entregas.entrega_fondo (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  grupo_id                           UUID NOT NULL,
  periodo_id                         UUID NOT NULL,
  turno_id                           UUID NOT NULL,
  cupo_id                            UUID NOT NULL,
  beneficiario_participante_id       UUID NOT NULL,
  cuenta_destino_id                  UUID,
  monto_bolsa_bruto                  NUMERIC(14,2) DEFAULT 0 NOT NULL,
  total_deducciones                  NUMERIC(14,2) DEFAULT 0 NOT NULL,
  monto_neto_a_entregar              NUMERIC(14,2) DEFAULT 0 NOT NULL,
  monto_efectivamente_entregado      NUMERIC(14,2) DEFAULT 0 NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  estado                             VARCHAR(35) NOT NULL,
  metodo_desembolso                  VARCHAR(30) NOT NULL,
  fecha_programada                   DATE NOT NULL,
  fecha_autorizacion                 TIMESTAMPTZ,
  fecha_entrega                      TIMESTAMPTZ,
  autorizada_por                     UUID,
  ejecutada_por                      UUID,
  comprobante_url                    VARCHAR(255),
  hash_comprobante                   VARCHAR(64),
  observaciones                      VARCHAR(400),
  version                            INTEGER DEFAULT 0 NOT NULL,
  CONSTRAINT pk_entrega_fondo PRIMARY KEY (id),
  CONSTRAINT ck_entrega_fondo_estado CHECK (estado IN ('ANULADA', 'AUTORIZADA', 'BLOQUEADA_POR_FONDO_INCOMPLETO', 'BLOQUEADA_POR_VALIDACION', 'CONFIRMADA', 'ENTREGADA', 'EN_PROCESO_DESEMBOLSO', 'LISTA_PARA_ENTREGA', 'PROGRAMADA', 'RECHAZADA_POR_BENEFICIARIO', 'REVERSADA')),
  CONSTRAINT ck_entrega_fondo_metodo_desembolso CHECK (metodo_desembolso IN ('ACH_INTERBANCARIA', 'BILLETERA_MOVIL', 'COMPENSACION_INTERNA', 'QR_ENVIO', 'TRANSFERENCIA_BANCARIA'))
);

-- Evolucion: CHECK ESTRECHADO (ver CK_ESTRECHADOS en modelo.py). El ADD revalida
-- las filas existentes: falla si queda alguna con un valor retirado, sin tocar el CHECK viejo.
ALTER TABLE entregas.entrega_fondo DROP CONSTRAINT IF EXISTS ck_entrega_fondo_metodo_desembolso,
  ADD CONSTRAINT ck_entrega_fondo_metodo_desembolso CHECK (metodo_desembolso IN ('ACH_INTERBANCARIA', 'BILLETERA_MOVIL', 'COMPENSACION_INTERNA', 'QR_ENVIO', 'TRANSFERENCIA_BANCARIA'));

COMMENT ON TABLE entregas.entrega_fondo IS 'Módulo 04 — Entregas de Fondo. El acto de entregar la bolsa de un período al beneficiario del turno.';
COMMENT ON COLUMN entregas.entrega_fondo.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN entregas.entrega_fondo.grupo_id IS 'FK, IDX';
COMMENT ON COLUMN entregas.entrega_fondo.periodo_id IS 'FK';
COMMENT ON COLUMN entregas.entrega_fondo.turno_id IS 'FK';
COMMENT ON COLUMN entregas.entrega_fondo.cupo_id IS 'FK';
COMMENT ON COLUMN entregas.entrega_fondo.beneficiario_participante_id IS 'FK, IDX';
COMMENT ON COLUMN entregas.entrega_fondo.cuenta_destino_id IS 'FK, NULL';
COMMENT ON COLUMN entregas.entrega_fondo.monto_bolsa_bruto IS 'lo que se juntó entre todos.';
COMMENT ON COLUMN entregas.entrega_fondo.total_deducciones IS 'lo que se le descuenta (y que hay que poder explicar línea por línea).';
COMMENT ON COLUMN entregas.entrega_fondo.monto_neto_a_entregar IS 'lo que efectivamente recibe.';
COMMENT ON COLUMN entregas.entrega_fondo.monto_efectivamente_entregado IS 'lo que el proveedor confirmó haber pagado, en la moneda de la entrega. En 0 mientras no hay un pago confirmado.';
COMMENT ON COLUMN entregas.entrega_fondo.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN entregas.entrega_fondo.estado IS 'CK, IDX';
COMMENT ON COLUMN entregas.entrega_fondo.metodo_desembolso IS 'CK';
COMMENT ON COLUMN entregas.entrega_fondo.fecha_programada IS 'IDX';
COMMENT ON COLUMN entregas.entrega_fondo.fecha_autorizacion IS 'NULL';
COMMENT ON COLUMN entregas.entrega_fondo.fecha_entrega IS 'cuándo confirmó el proveedor el pago. Vacía mientras no lo hay.';
COMMENT ON COLUMN entregas.entrega_fondo.autorizada_por IS 'FK, NULL';
COMMENT ON COLUMN entregas.entrega_fondo.ejecutada_por IS 'FK, NULL';
COMMENT ON COLUMN entregas.entrega_fondo.comprobante_url IS 'NULL';
COMMENT ON COLUMN entregas.entrega_fondo.hash_comprobante IS 'NULL';
COMMENT ON COLUMN entregas.entrega_fondo.observaciones IS 'NULL';
