-- Generado por scripts/generar_ddl.py — no editar a mano.
-- Borrador del alta incompleta (kyc): lo que la persona ya cargo para retomar el alta en otro
-- momento. Lo usa BorradorOnboardingRepositorio. Una fila por correo; vence a los 7 dias (expira_en) y
-- se borra al terminar el alta. Anchos y enumerados: contrato BorradorOnboarding (identidad.yaml).
CREATE TABLE IF NOT EXISTS kyc.borrador_onboarding (
  correo                 VARCHAR(150) NOT NULL,
  telefono_e164          VARCHAR(20),
  nombres                VARCHAR(80),
  apellidos              VARCHAR(80),
  fecha_nacimiento       DATE,
  tipo_documento         VARCHAR(25),
  numero_documento       VARCHAR(30),
  lugar_expedicion       VARCHAR(5),
  fecha_expiracion       DATE,
  actividad_economica    VARCHAR(10),
  detalle_actividad      VARCHAR(100),
  origen_de_fondos       VARCHAR(20),
  detalle_del_origen     VARCHAR(100),
  monto_mensual_estimado TEXT,
  paso_pendiente         VARCHAR(10) NOT NULL DEFAULT 'datos',
  actualizado_en         TIMESTAMPTZ NOT NULL DEFAULT now(),
  expira_en              TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_kyc_borrador_onboarding PRIMARY KEY (correo),
  CONSTRAINT ck_kyc_borrador_tipo_documento CHECK (tipo_documento IN ('CI', 'PASAPORTE', 'CARNET_EXTRANJERO')),
  CONSTRAINT ck_kyc_borrador_paso_pendiente CHECK (paso_pendiente IN ('cuenta', 'correo', 'documento', 'datos', 'actividad', 'contrato'))
);

CREATE INDEX IF NOT EXISTS ix_kyc_borrador_expira
  ON kyc.borrador_onboarding (expira_en);

COMMENT ON TABLE kyc.borrador_onboarding IS 'Datos de un alta a medio llenar para retomarla; se borra al completar el alta.';
COMMENT ON COLUMN kyc.borrador_onboarding.correo IS 'Correo ya confirmado de quien está dándose de alta; identifica el borrador.';
COMMENT ON COLUMN kyc.borrador_onboarding.telefono_e164 IS 'Teléfono en formato E.164 que la persona cargó.';
COMMENT ON COLUMN kyc.borrador_onboarding.nombres IS 'Nombres tal como los escribió la persona.';
COMMENT ON COLUMN kyc.borrador_onboarding.apellidos IS 'Apellidos tal como los escribió la persona.';
COMMENT ON COLUMN kyc.borrador_onboarding.fecha_nacimiento IS 'Fecha de nacimiento declarada.';
COMMENT ON COLUMN kyc.borrador_onboarding.tipo_documento IS 'Tipo de documento elegido.';
COMMENT ON COLUMN kyc.borrador_onboarding.numero_documento IS 'Número de documento que la persona cargó.';
COMMENT ON COLUMN kyc.borrador_onboarding.lugar_expedicion IS 'Lugar de expedición del documento.';
COMMENT ON COLUMN kyc.borrador_onboarding.fecha_expiracion IS 'Vencimiento del documento.';
COMMENT ON COLUMN kyc.borrador_onboarding.actividad_economica IS 'Código de actividad económica elegido.';
COMMENT ON COLUMN kyc.borrador_onboarding.detalle_actividad IS 'Detalle libre de la actividad.';
COMMENT ON COLUMN kyc.borrador_onboarding.origen_de_fondos IS 'Origen de fondos elegido.';
COMMENT ON COLUMN kyc.borrador_onboarding.detalle_del_origen IS 'Detalle libre del origen de fondos.';
COMMENT ON COLUMN kyc.borrador_onboarding.monto_mensual_estimado IS 'Monto mensual estimado tal como llegó en el contrato (texto, sin tope declarado).';
COMMENT ON COLUMN kyc.borrador_onboarding.paso_pendiente IS 'Paso del alta donde la persona retoma.';
COMMENT ON COLUMN kyc.borrador_onboarding.actualizado_en IS 'Último guardado del borrador.';
COMMENT ON COLUMN kyc.borrador_onboarding.expira_en IS 'Desde aquí el borrador ya no se ofrece para retomar (siete días desde el último guardado).';

-- Los permisos por defecto del esquema dan SELECT/INSERT/UPDATE; el borrador ademas se borra al
-- confirmar el alta (BorradorOnboardingRepositorio.eliminar).
GRANT SELECT, INSERT, UPDATE, DELETE ON kyc.borrador_onboarding TO svc_kyc;
