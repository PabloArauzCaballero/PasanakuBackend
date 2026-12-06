-- Claves foráneas del módulo 16 — KYC y expediente de identidad
-- Generado por scripts/generar_ddl.py — no editar a mano.
-- Se aplican después de crear todas las tablas: el modelo tiene
-- referencias circulares entre módulos.
--
-- Cada una se borra si existe antes de crearse: PostgreSQL no tiene
-- ADD CONSTRAINT IF NOT EXISTS, y sql/aplicar.sql se aplica también
-- sobre una base que ya lo tiene. Borrar y volver a crear —en vez de
-- saltear si ya está— es lo que hace que un ON DELETE cambiado en el
-- modelo quede corregido al reaplicar.

ALTER TABLE kyc.verificacion_kyc DROP CONSTRAINT IF EXISTS fk_verificacion_kyc_documento_id;
ALTER TABLE kyc.verificacion_kyc
  ADD CONSTRAINT fk_verificacion_kyc_documento_id
  FOREIGN KEY (documento_id) REFERENCES kyc.documento_identidad (id) ON DELETE SET NULL ON UPDATE CASCADE;
