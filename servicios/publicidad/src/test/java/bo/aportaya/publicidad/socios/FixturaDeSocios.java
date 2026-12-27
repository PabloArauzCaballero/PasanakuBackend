package bo.aportaya.publicidad.socios;

import bo.aportaya.plataforma.dominio.ArchivoPorLeer;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import bo.aportaya.publicidad.socios.aplicacion.AsignacionDeAcceso;
import bo.aportaya.publicidad.socios.dominio.BeneficiarioFinal;
import bo.aportaya.publicidad.socios.dominio.PermisoDelSocio;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.jooq.DSLContext;

/** Las filas, los archivos y las sesiones SINTETICAS de las pruebas de socios; {@code fixtura} entra como duena de la base. */
abstract class FixturaDeSocios {

    static volatile bo.aportaya.publicidad.socios.dominio.FrenoEnCumplimiento.Respuesta diceCumplimiento =
            bo.aportaya.publicidad.socios.dominio.FrenoEnCumplimiento.Respuesta.LIBRE;

    static final bo.aportaya.publicidad.socios.dominio.FrenoEnCumplimiento enCumplimiento = socio -> diceCumplimiento;
    static final io.micrometer.core.instrument.MeterRegistry metricas =
            new io.micrometer.core.instrument.simple.SimpleMeterRegistry();

    static final AtomicLong SECUENCIA = new AtomicLong(System.nanoTime() % 1_000_000_000L);

    static DSLContext fixtura;

    static UUID usuario() {
        UUID id = UUID.randomUUID();
        long n = SECUENCIA.incrementAndGet();
        fixtura.execute(
                """
                INSERT INTO identidad.usuario
                    (id, codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento,
                     estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
                VALUES (?, ?, 'Prueba', 'Socios', ?, DATE '1990-01-01', 'ACTIVO', 'COMPLETO', 'es', 'America/La_Paz', now())
                """,
                id,
                "SOC-" + SufijoUnico.nuevo(),
                "+5917" + String.format("%07d", n % 10_000_000L));
        return id;
    }

    static ContextoSesion sesionDe(UUID usuarioId) {
        return ContextoSesion.de(
                usuarioId, "OPERADOR_PUBLICIDAD", new Traza(UUID.randomUUID().toString()));
    }

    /** Contenido SINTETICO con la firma real de cada tipo (no es un documento de nadie). */
    static byte[] pdf() {
        return "%PDF-1.4\n% documento sintetico de prueba\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    }

    static byte[] png() {
        // Un PNG de 1x1 completo: la carga lo recorre para quitarle los metadatos y rechaza uno cortado.
        return java.util.Base64.getDecoder()
                .decode(
                        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==");
    }

    static byte[] ejecutable() {
        return new byte[] {'M', 'Z', (byte) 0x90, 0, 3, 0, 0, 0, 4, 0, 0, 0};
    }

    /** Una pieza y su publicacion (fixtura SINTETICA) con ese estado y esa moderacion. Devuelve la publicacion. */
    static UUID productoSintetico(UUID socio, String estado, String moderacion) {
        UUID anunciante = fixtura.fetchOne("SELECT id FROM publicidad.anunciante WHERE socio_comercial_id = ?", socio)
                .get(0, UUID.class);
        UUID pieza = UUID.randomUUID();
        UUID publicacion = UUID.randomUUID();
        fixtura.execute(
                """
                INSERT INTO publicidad.pieza_creativa (id, anunciante_id, titulo, texto, url_recurso, tipo_recurso, estado_moderacion)
                VALUES (?, ?, 'Producto de prueba', 'Sintetico', 'socios/prueba/productos/x', 'IMAGEN', ?)
                """,
                pieza,
                anunciante,
                moderacion);
        fixtura.execute(
                """
                INSERT INTO publicidad.publicacion_comercial
                    (id, socio_comercial_id, pieza_creativa_id, precio, moneda, entrega_estimada_dias, vigente_desde, estado)
                VALUES (?, ?, ?, 45.00, 'BOB', 3, now(), ?)
                """,
                publicacion,
                socio,
                pieza,
                estado);
        return publicacion;
    }

    /** Un usuario sintetico con un vinculo ACTIVO y ese rol en el socio. */
    static UUID vinculado(UUID socio, String rol) {
        UUID u = usuario();
        fixtura.execute(
                """
                INSERT INTO publicidad.representante_socio_comercial (socio_comercial_id, usuario_id, estado, rol, registrado_por)
                VALUES (?, ?, 'ACTIVO', ?, ?)
                """,
                socio,
                u,
                rol,
                u);
        return u;
    }

    /** Una sucursal ACTIVA de ese negocio (fixtura SINTETICA). */
    static UUID sucursalDe(UUID socio) {
        return fixtura.fetchOne(
                        """
                        INSERT INTO publicidad.sucursal_socio (socio_comercial_id, nombre, direccion, ciudad, latitud, longitud, horario, estado, clave_idempotencia, actualizada_en)
                        VALUES (?, gen_random_uuid()::text, 'Calle de prueba', 'La Paz', -16.5, -68.13, '[]', 'ACTIVA', gen_random_uuid()::text, now()) RETURNING id
                        """,
                        socio)
                .get(0, UUID.class);
    }

    static ContextoSesion portal(UUID usuarioId) {
        return ContextoSesion.de(
                usuarioId, "ANUNCIANTE", new Traza(UUID.randomUUID().toString()));
    }

    /** Un ZIP con esas entradas (nombre → bytes). */
    static byte[] zip(java.util.Map<String, byte[]> entradas) {
        var b = new java.io.ByteArrayOutputStream();
        try (var z = new java.util.zip.ZipOutputStream(b)) {
            for (var e : entradas.entrySet()) {
                z.putNextEntry(new java.util.zip.ZipEntry(e.getKey()));
                z.write(e.getValue());
                z.closeEntry();
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        return b.toByteArray();
    }

    static byte[] csv(String... filas) {
        return (String.join(",", bo.aportaya.publicidad.socios.dominio.PlanillaDeCatalogo.COLUMNAS) + "\n"
                        + String.join("\n", filas) + "\n")
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    static int contar(String sql, Object... p) {
        return ((Number) fixtura.fetchOne(sql, p).get(0)).intValue();
    }

    static String uno(String sql, Object... p) {
        var f = fixtura.fetchOne(sql, p);
        return f == null ? null : String.valueOf(f.get(0));
    }

    static boolean frenado(UUID socio) {
        return "true".equals(uno("SELECT publicidad.negocio_frenado(?)", socio));
    }

    /** Un control en listas con coincidencia sin resolver, anotado como lo anota el alta. Devuelve su cribado. */
    static UUID controlAnotado(UUID socio) {
        UUID cribado = UUID.randomUUID();
        new bo.aportaya.publicidad.socios.infraestructura.ControlesEnListasRepositorio()
                .anotar(
                        fixtura,
                        new bo.aportaya.publicidad.socios.dominio.ControlEnListas.Nuevo(
                                socio,
                                cribado,
                                false,
                                "Persona Sintetica",
                                "3000020",
                                null,
                                "COINCIDENCIA_POTENCIAL",
                                false),
                        java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC));
        return cribado;
    }

    static BeneficiarioFinal beneficiario(String nombre, String documento, String porcentaje) {
        return new BeneficiarioFinal(
                UUID.randomUUID(),
                nombre,
                documento,
                BeneficiarioFinal.Criterio.PARTICIPACION,
                new java.math.BigDecimal(porcentaje),
                false,
                null);
    }

    static int version(UUID socio) {
        return contar(
                "SELECT COALESCE(version, 0) FROM publicidad.expediente_kyb_socio WHERE socio_comercial_id = ?", socio);
    }

    static boolean existe(UUID usuario) {
        return contar("SELECT count(*) FROM identidad.usuario WHERE id = ?", usuario) == 1;
    }

    static AsignacionDeAcceso rol(String rol) {
        return new AsignacionDeAcceso(rol, List.of(), true, java.util.Set.of());
    }

    static AsignacionDeAcceso aMedida(PermisoDelSocio... permisos) {
        return new AsignacionDeAcceso("A_MEDIDA", List.of(permisos), true, java.util.Set.of());
    }

    static ArchivoPorLeer porLeer(byte[] datos) {
        return ArchivoPorLeer.de(datos);
    }
}
