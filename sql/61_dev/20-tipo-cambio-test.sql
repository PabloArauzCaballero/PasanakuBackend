-- Tipo de cambio BOB -> USD SINTETICO para DEV y TEST: sin una fila, toda acreditacion de billetera de una persona (la recarga con «Simular pago», un aporte desde el saldo) falla al confirmar con R-UIF-04 y la app solo ve un error.
-- GENERADO desde infra/seeders/dev/20-tipo-cambio-test.json — no editar a mano.

-- SINTETICO · apto_produccion=false. Una sola fila con id estable; el conflicto es la clave natural (uq_tipo_cambio_moneda_destino_fecha_moneda_origen, REV-A R-A-08): si ya hay una cotizacion BOB->USD de esa fecha, no se inserta nada y la siembra no aborta.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO tipo_cambio (id, moneda_origen, moneda_destino, fecha, tipo_cambio, fuente, cargado_en) VALUES
      ('7c3e0f2a-5d1b-4b8e-9a64-20261204c0a1', 'BOB', 'USD', '2026-01-01', 0.143678, 'MANUAL', '2026-12-04T00:00:00Z')
    ON CONFLICT (moneda_destino, fecha, moneda_origen) DO NOTHING;
  END IF;
END $siembra$;
