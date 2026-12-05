-- Columnas opcionales agregadas al modelo, sobre una base que ya existe.
-- Generado por scripts/generar_ddl.py — no editar a mano.
--
-- Solo agrega columnas NULL (COLUMNAS_AGREGADAS del generador): no reescribe
-- la tabla ni puede fallar por datos existentes. Sobre una base recien creada
-- no hace nada: la columna ya nace con la tabla.

ALTER TABLE aportes.conciliacion ADD COLUMN IF NOT EXISTS moneda CHAR(3);
COMMENT ON COLUMN aportes.conciliacion.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
ALTER TABLE aportes.disputa_pago ADD COLUMN IF NOT EXISTS moneda CHAR(3);
COMMENT ON COLUMN aportes.disputa_pago.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
ALTER TABLE aportes.excepcion_conciliacion ADD COLUMN IF NOT EXISTS moneda CHAR(3);
COMMENT ON COLUMN aportes.excepcion_conciliacion.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
ALTER TABLE aportes.extracto_bancario ADD COLUMN IF NOT EXISTS moneda CHAR(3);
COMMENT ON COLUMN aportes.extracto_bancario.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
ALTER TABLE aportes.proveedor_pago ADD COLUMN IF NOT EXISTS clave_idempotencia VARCHAR(100);
COMMENT ON COLUMN aportes.proveedor_pago.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
ALTER TABLE aportes.reembolso ADD COLUMN IF NOT EXISTS clave_idempotencia VARCHAR(100);
COMMENT ON COLUMN aportes.reembolso.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
ALTER TABLE aportes.reembolso ADD COLUMN IF NOT EXISTS moneda CHAR(3);
COMMENT ON COLUMN aportes.reembolso.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
ALTER TABLE cumplimiento.beneficiario_final ADD COLUMN IF NOT EXISTS sustituido_en TIMESTAMPTZ;
COMMENT ON COLUMN cumplimiento.beneficiario_final.sustituido_en IS 'NULL';
ALTER TABLE cumplimiento.entorno_prueba_regulado ADD COLUMN IF NOT EXISTS moneda CHAR(3);
COMMENT ON COLUMN cumplimiento.entorno_prueba_regulado.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
ALTER TABLE cumplimiento.reclamo_cliente ADD COLUMN IF NOT EXISTS moneda CHAR(3);
COMMENT ON COLUMN cumplimiento.reclamo_cliente.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
ALTER TABLE cumplimiento.reporte_regulatorio ADD COLUMN IF NOT EXISTS moneda CHAR(3);
COMMENT ON COLUMN cumplimiento.reporte_regulatorio.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
ALTER TABLE entregas.cuenta_bancaria_beneficiario ADD COLUMN IF NOT EXISTS verificacion_ref VARCHAR(120);
COMMENT ON COLUMN entregas.cuenta_bancaria_beneficiario.verificacion_ref IS 'NULL';
ALTER TABLE entregas.deduccion_entrega ADD COLUMN IF NOT EXISTS clave_idempotencia VARCHAR(100);
COMMENT ON COLUMN entregas.deduccion_entrega.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
ALTER TABLE entregas.fondeo_entrega ADD COLUMN IF NOT EXISTS fondeada_por UUID;
COMMENT ON COLUMN entregas.fondeo_entrega.fondeada_por IS 'FK, NULL';
ALTER TABLE entregas.incidencia_entrega ADD COLUMN IF NOT EXISTS origen VARCHAR(10);
COMMENT ON COLUMN entregas.incidencia_entrega.origen IS 'CK: PERSONA|SISTEMA, NULL';
ALTER TABLE entregas.orden_desembolso ADD COLUMN IF NOT EXISTS anulada_en TIMESTAMPTZ;
COMMENT ON COLUMN entregas.orden_desembolso.anulada_en IS 'NULL';
ALTER TABLE entregas.orden_desembolso ADD COLUMN IF NOT EXISTS anulada_por UUID;
COMMENT ON COLUMN entregas.orden_desembolso.anulada_por IS 'NULL';
ALTER TABLE entregas.orden_desembolso ADD COLUMN IF NOT EXISTS cancelacion_proveedor_ref VARCHAR(80);
COMMENT ON COLUMN entregas.orden_desembolso.cancelacion_proveedor_ref IS 'NULL';
ALTER TABLE entregas.orden_desembolso ADD COLUMN IF NOT EXISTS motivo_anulacion VARCHAR(300);
COMMENT ON COLUMN entregas.orden_desembolso.motivo_anulacion IS 'NULL';
ALTER TABLE entregas.turno_del_grupo ADD COLUMN IF NOT EXISTS titular_usuario_id UUID;
COMMENT ON COLUMN entregas.turno_del_grupo.titular_usuario_id IS 'NULL';
ALTER TABLE entregas.verificacion_cuenta_destino ADD COLUMN IF NOT EXISTS revisa_a_id UUID;
COMMENT ON COLUMN entregas.verificacion_cuenta_destino.revisa_a_id IS 'FK, UQ, NULL, P-25b la decision RECHAZADA que esta revision vuelve a decidir';
ALTER TABLE garantia.abono_recuperacion ADD COLUMN IF NOT EXISTS clave_idempotencia VARCHAR(100);
COMMENT ON COLUMN garantia.abono_recuperacion.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
ALTER TABLE garantia.movimiento_fondo ADD COLUMN IF NOT EXISTS clave_idempotencia VARCHAR(100);
COMMENT ON COLUMN garantia.movimiento_fondo.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
ALTER TABLE grupos.acuerdo ADD COLUMN IF NOT EXISTS entrante_participante_id UUID;
COMMENT ON COLUMN grupos.acuerdo.entrante_participante_id IS 'NULL';
ALTER TABLE grupos.periodo ADD COLUMN IF NOT EXISTS cuotas_confirmadas SMALLINT;
COMMENT ON COLUMN grupos.periodo.cuotas_confirmadas IS 'NULL';
ALTER TABLE grupos.periodo ADD COLUMN IF NOT EXISTS cuotas_confirmadas_en TIMESTAMPTZ;
COMMENT ON COLUMN grupos.periodo.cuotas_confirmadas_en IS 'NULL';
ALTER TABLE nucleo_financiero.bloqueo_saldo ADD COLUMN IF NOT EXISTS registrado_por UUID;
COMMENT ON COLUMN nucleo_financiero.bloqueo_saldo.registrado_por IS 'FK, NULL';
ALTER TABLE nucleo_financiero.cierre_diario ADD COLUMN IF NOT EXISTS moneda CHAR(3);
COMMENT ON COLUMN nucleo_financiero.cierre_diario.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
ALTER TABLE nucleo_financiero.retencion_saldo ADD COLUMN IF NOT EXISTS ejecucion_pendiente BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE organizador.organizador ADD COLUMN IF NOT EXISTS moneda CHAR(3);
COMMENT ON COLUMN organizador.organizador.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
ALTER TABLE publicidad.publicacion_comercial ADD COLUMN IF NOT EXISTS categoria_id UUID;
COMMENT ON COLUMN publicidad.publicacion_comercial.categoria_id IS 'la categoría de la tienda a la que pertenece la oferta ([[categoria_comercial]]); es lo que filtra el carrusel de categorías. Nace opcional para no romper las ofertas que ya existían (expandir, regla 97.3.5) y se vuelve obligatoria cuando todas tengan una (R-PUB-09).';
ALTER TABLE publicidad.publicacion_comercial ADD COLUMN IF NOT EXISTS stock_reservado INTEGER DEFAULT 0 NOT NULL;
ALTER TABLE publicidad.publicacion_comercial ADD COLUMN IF NOT EXISTS stock_total INTEGER;
COMMENT ON COLUMN publicidad.publicacion_comercial.stock_total IS 'NULL';
ALTER TABLE publicidad.socio_comercial ADD COLUMN IF NOT EXISTS descripcion VARCHAR(600);
COMMENT ON COLUMN publicidad.socio_comercial.descripcion IS 'el texto corto con el que el socio se presenta a los compradores. Opcional, público, sin datos de contacto (el filtro de la Ola 2 lo revisa al editarse).';
ALTER TABLE publicidad.socio_comercial ADD COLUMN IF NOT EXISTS logo_url VARCHAR(500);
COMMENT ON COLUMN publicidad.socio_comercial.logo_url IS 'la imagen que identifica al socio en su página y en las tarjetas de la tienda. Opcional: sin logo la app muestra sus iniciales. Es un dato público que el socio decide mostrar, nunca un documento.';
ALTER TABLE tarifas.devolucion_comision ADD COLUMN IF NOT EXISTS clave_idempotencia VARCHAR(100);
COMMENT ON COLUMN tarifas.devolucion_comision.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
ALTER TABLE tarifas.liquidacion_ingresos ADD COLUMN IF NOT EXISTS moneda CHAR(3);
COMMENT ON COLUMN tarifas.liquidacion_ingresos.moneda IS 'Moneda ISO-4217 del importe de la fila: ningún importe existe sin su moneda (regla 91.1.2).';
