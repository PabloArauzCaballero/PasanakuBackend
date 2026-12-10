-- pago · módulo 03 — Aportes, Pagos QR y Conciliación
-- clase de dominio: Pago
-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS aportes.pago (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  obligacion_id                      UUID NOT NULL,
  intento_pago_id                    UUID,
  proveedor_id                       UUID,
  monto                              NUMERIC(14,2) NOT NULL,
  moneda                             CHAR(3) NOT NULL,
  monto_comision_proveedor           NUMERIC(10,2) DEFAULT 0 NOT NULL,
  monto_neto_acreditado              NUMERIC(14,2) DEFAULT 0 NOT NULL,
  canal                              VARCHAR(30) NOT NULL,
  estado                             VARCHAR(15) NOT NULL,
  fecha_hora_pago                    TIMESTAMPTZ NOT NULL,
  fecha_hora_acreditacion            TIMESTAMPTZ,
  referencia_proveedor               VARCHAR(80) NOT NULL,
  pagador_nombre                     VARCHAR(120),
  pagador_documento                  VARCHAR(30),
  cuenta_origen_enmascarada          VARCHAR(40),
  registrado_por                     UUID,
  clave_idempotencia                 VARCHAR(80) NOT NULL,
  CONSTRAINT pk_pago PRIMARY KEY (id),
  CONSTRAINT ck_pago_monto CHECK (monto > 0),
  CONSTRAINT ck_pago_monto_comision_proveedor CHECK (monto_comision_proveedor >= 0),
  CONSTRAINT ck_pago_monto_neto_acreditado CHECK (monto_neto_acreditado >= 0),
  CONSTRAINT ck_pago_canal CHECK (canal IN ('BILLETERA_MOVIL', 'COMPENSACION_INTERNA', 'EFECTIVO_AL_ORGANIZADOR', 'QR_INTEROPERABLE', 'TARJETA', 'TRANSFERENCIA_BANCARIA')),
  CONSTRAINT ck_pago_estado CHECK (estado IN ('ACREDITADO', 'ANULADO', 'EN_DISPUTA', 'EN_PROCESO', 'INICIADO', 'RECHAZADO', 'REVERSADO'))
);

-- Evolucion: CHECK ampliado (ver CK_AMPLIADOS en modelo.py).
ALTER TABLE aportes.pago DROP CONSTRAINT IF EXISTS ck_pago_monto_comision_proveedor;
ALTER TABLE aportes.pago ADD CONSTRAINT ck_pago_monto_comision_proveedor CHECK (monto_comision_proveedor >= 0);

-- Evolucion: CHECK ampliado (ver CK_AMPLIADOS en modelo.py).
ALTER TABLE aportes.pago DROP CONSTRAINT IF EXISTS ck_pago_monto_neto_acreditado;
ALTER TABLE aportes.pago ADD CONSTRAINT ck_pago_monto_neto_acreditado CHECK (monto_neto_acreditado >= 0);

-- Evolucion: CHECK ESTRECHADO (ver CK_ESTRECHADOS en modelo.py). El ADD revalida
-- las filas existentes: falla si queda alguna con un valor retirado, sin tocar el CHECK viejo.
ALTER TABLE aportes.pago DROP CONSTRAINT IF EXISTS ck_pago_canal,
  ADD CONSTRAINT ck_pago_canal CHECK (canal IN ('BILLETERA_MOVIL', 'COMPENSACION_INTERNA', 'EFECTIVO_AL_ORGANIZADOR', 'QR_INTEROPERABLE', 'TARJETA', 'TRANSFERENCIA_BANCARIA'));

COMMENT ON TABLE aportes.pago IS 'Módulo 03 — Aportes, Pagos QR y Conciliación. [append-only] Plata que efectivamente se movió. El hecho económico.';
COMMENT ON COLUMN aportes.pago.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN aportes.pago.obligacion_id IS 'FK, IDX';
COMMENT ON COLUMN aportes.pago.intento_pago_id IS 'FK, NULL, UQ';
COMMENT ON COLUMN aportes.pago.proveedor_id IS 'FK, NULL, IDX';
COMMENT ON COLUMN aportes.pago.monto IS 'CK: > 0';
COMMENT ON COLUMN aportes.pago.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
COMMENT ON COLUMN aportes.pago.monto_comision_proveedor IS 'lo que el participante paga no es lo que llega a la bolsa. La pasarela se queda con su comisión. Si esa diferencia no se modela explícitamente, la bolsa nunca cuadra y nadie entiende por qué faltan Bs 3,50.';
COMMENT ON COLUMN aportes.pago.monto_neto_acreditado IS 'lo que el participante paga no es lo que llega a la bolsa. La pasarela se queda con su comisión. Si esa diferencia no se modela explícitamente, la bolsa nunca cuadra y nadie entiende por qué faltan Bs 3,50.';
COMMENT ON COLUMN aportes.pago.canal IS 'CK';
COMMENT ON COLUMN aportes.pago.estado IS 'CK, IDX';
COMMENT ON COLUMN aportes.pago.fecha_hora_pago IS 'IDX';
COMMENT ON COLUMN aportes.pago.fecha_hora_acreditacion IS 'NULL';
COMMENT ON COLUMN aportes.pago.referencia_proveedor IS 'UQ+proveedor_id';
COMMENT ON COLUMN aportes.pago.pagador_nombre IS 'quién pagó realmente. Muchas veces paga el esposo, la madre o el jefe por el participante. Registrarlo es necesario para cumplimiento (detectar que una sola persona está pagando por seis participantes distintos, patrón de participantes ficticios) y para resolver reclamos.';
COMMENT ON COLUMN aportes.pago.pagador_documento IS 'quién pagó realmente. Muchas veces paga el esposo, la madre o el jefe por el participante. Registrarlo es necesario para cumplimiento (detectar que una sola persona está pagando por seis participantes distintos, patrón de participantes ficticios) y para resolver reclamos.';
COMMENT ON COLUMN aportes.pago.cuenta_origen_enmascarada IS 'NULL';
COMMENT ON COLUMN aportes.pago.registrado_por IS 'distingue el pago que entró solo por webhook del que un operador cargó a mano contra un comprobante. Los segundos son intrínsecamente más riesgosos y deben poder auditarse aparte.';
COMMENT ON COLUMN aportes.pago.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
