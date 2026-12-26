package bo.aportaya.publicidad;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;

/** Las filas que las pruebas de publicidad necesitan. */
class FixturaDePublicidad {

    private static final AtomicInteger SECUENCIA = new AtomicInteger(80_800_000);

    private final DSLContext dsl;

    FixturaDePublicidad(DSLContext dsl) {
        this.dsl = dsl;
    }

    UUID usuario() {
        UUID id = UUID.randomUUID();
        long numero = SECUENCIA.incrementAndGet();
        dsl.execute(
                """
                INSERT INTO identidad.usuario
                    (id, codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento,
                     estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
                VALUES (?, ?, 'Publicidad', 'Prueba', ?, DATE '1990-01-01', 'ACTIVO', 'COMPLETO',
                        'es', 'America/La_Paz', now())
                """,
                id,
                "PUB-" + numero, // de la secuencia: 8 caracteres de un UUID chocaban de vez en cuando
                "+591" + numero);
        return id;
    }

    /**
     * El usuario CREADOR de un grupo que anuncia (S2, D25): ya no hay organizador profesional, el anunciante tipo
     * ORGANIZADOR se identifica por ese usuario ({@code anunciante.usuario_creador_id}, sin clave foranea: identidad es
     * otro servicio). {@code estado} se conserva por compatibilidad de las pruebas y ya no se escribe en ningun lado.
     */
    UUID organizador(String estado) {
        return usuario();
    }

    /** El usuario dueno del anunciante creador: es el mismo usuario creador (R-PUB-05 no lo deja moderar su pieza). */
    UUID usuarioDelOrganizador(UUID usuarioCreadorId) {
        return usuarioCreadorId;
    }

    UUID socio(String estado) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO publicidad.socio_comercial
                    (id, razon_social, numero_documento, email_contacto, estado, creado_en)
                VALUES (?, ?, ?, 'contacto@ejemplo.bo', ?, now())
                """,
                id,
                "Socio " + SECUENCIA.incrementAndGet(),
                "NIT-PUB-" + SECUENCIA.incrementAndGet(),
                estado);
        if ("ACTIVO".equals(estado)) {
            verificar(id);
        }
        return id;
    }

    /** El expediente KYB APROBADO por otra persona y el paquete sin topes: lo que la tienda exige para vender. */
    void verificar(UUID socio) {
        dsl.execute(
                """
                INSERT INTO publicidad.expediente_kyb_socio
                    (id, socio_comercial_id, estado, cribado_id, resultado_cribado, kyc_representante_aprobado,
                     abierto_por, resuelto_por, resuelto_en, clave_idempotencia, creado_en, actualizado_en)
                VALUES (gen_random_uuid(), ?, 'APROBADO', gen_random_uuid(), 'SIN_COINCIDENCIA', TRUE, ?, ?, now(),
                        gen_random_uuid()::text, now(), now())
                """,
                socio,
                usuario(),
                usuario());
        dsl.execute(
                """
                INSERT INTO publicidad.paquete_asignado_socio
                    (id, socio_comercial_id, paquete_socio_id, clave_idempotencia, vigente_desde)
                VALUES (gen_random_uuid(), ?, 'e7000000-0000-4000-8000-000000000001', gen_random_uuid()::text, now())
                """,
                socio);
    }

    UUID espacio(String codigo, String tipo, int capacidad, boolean activo) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO publicidad.espacio_publicitario
                    (id, codigo, nombre, tipo, capacidad_maxima_simultanea, activo)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                id,
                codigo,
                "Espacio " + codigo,
                tipo,
                (short) capacidad,
                activo);
        return id;
    }

    UUID segmento(UUID creadoPor) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO publicidad.segmento_audiencia (id, nombre, criterios, reutilizable, creado_por, creado_en)
                VALUES (?, ?, '{"ciudad": "Santa Cruz"}'::jsonb, true, ?, now())
                """,
                id,
                "Segmento " + SECUENCIA.incrementAndGet(),
                creadoPor);
        return id;
    }

    /** Una pieza creativa ya aprobada, sin pasar por el caso de uso. */
    UUID piezaAprobada(UUID anuncianteId) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO publicidad.pieza_creativa
                    (id, anunciante_id, titulo, url_recurso, tipo_recurso, estado_moderacion, creada_en)
                VALUES (?, ?, ?, 'https://cdn.aportaya.bo/pieza.png', 'IMAGEN', 'APROBADA', now())
                """,
                id,
                anuncianteId,
                "Pieza " + SECUENCIA.incrementAndGet());
        return id;
    }

    /**
     * Una cuenta por cobrar de erp, con su tercero.
     *
     * <p>Vive en el esquema de otro servicio, y publicidad no la escribe en produccion:
     * la crea CU-104 y aca llega como dato. La fixtura la arma porque
     * {@code factura_publicidad.cuenta_por_cobrar_id} tiene clave foranea contra ella.
     */
    UUID cuentaPorCobrar(String monto) {
        UUID terceroId = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO erp.tercero_comercial (id, tipo, razon_social, numero_documento, estado)
                VALUES (?, 'CLIENTE', 'Anunciante de prueba', ?, 'ACTIVO')
                """,
                terceroId,
                "NIT-CXC-" + SECUENCIA.incrementAndGet());
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO erp.cuenta_por_cobrar
                    (id, origen_tipo, origen_id, tercero_comercial_id, monto, moneda,
                     monto_cobrado, fecha_vencimiento, estado, abierta_por)
                VALUES (?, 'OTRO', gen_random_uuid(), ?, ?::numeric, 'BOB', 0,
                        current_date + 30, 'PENDIENTE', gen_random_uuid())
                """,
                id,
                terceroId,
                monto);
        return id;
    }

    /** Una factura electronica de modulo 11: el comprobante fiscal del periodo. */
    UUID facturaElectronica(UUID usuarioId, String monto) {
        return facturaElectronica(usuarioId, monto, "BOB", "VALIDADA");
    }

    UUID facturaElectronica(UUID usuarioId, String monto, String moneda, String estadoFiscal) {
        UUID datosId = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO tarifas.datos_facturacion
                    (id, usuario_id, tipo_documento, numero_documento, razon_social, email_envio, actualizado_en)
                VALUES (?, ?, 'NIT', ?, 'Anunciante de prueba', 'anunciante@ejemplo.bo', now())
                """,
                datosId,
                usuarioId,
                "NIT-FE-" + SECUENCIA.incrementAndGet());
        UUID id = UUID.randomUUID();
        int numero = SECUENCIA.incrementAndGet();
        dsl.execute(
                """
                INSERT INTO tarifas.factura_electronica
                    (id, usuario_id, datos_facturacion_id, nit_emisor, sucursal, punto_venta, numero_factura,
                     cuf, cufd, fecha_emision, monto_total, moneda, estado_fiscal, hash_documento)
                VALUES (?, ?, ?, '1234567890', 0, 0, ?, ?, ?, now(), ?::numeric, ?, ?, ?)
                """,
                id,
                usuarioId,
                datosId,
                (long) numero,
                "CUF-" + numero,
                "CUFD-" + numero,
                monto,
                moneda,
                estadoFiscal,
                "hash-" + numero);
        return id;
    }

    /** Deja el esquema como estaba. Sin SQL concatenado: lo prohibe el contrato. */
    void limpiar() {
        for (String[] tabla : new String[][] {
            {"publicidad", "conversion_anuncio"},
            {"publicidad", "clic_anuncio"},
            {"publicidad", "impresion_anuncio"},
            {"publicidad", "anuncio"},
            {"publicidad", "factura_publicidad"}
        }) {
            dsl.deleteFrom(DSL.table(DSL.name(tabla[0], tabla[1]))).execute();
        }
    }
}
