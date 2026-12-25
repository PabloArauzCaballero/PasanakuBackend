package bo.aportaya.publicidad.socios;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.ComoElServicio;
import bo.aportaya.publicidad.socios.aplicacion.ApoyoDeUsuariosDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.AsignacionDeAcceso;
import bo.aportaya.publicidad.socios.aplicacion.CU143AltaDeSocioConKyb;
import bo.aportaya.publicidad.socios.aplicacion.CU143AltaDeSocioConKyb.EntradaExpediente;
import bo.aportaya.publicidad.socios.aplicacion.CU144CargarCatalogo;
import bo.aportaya.publicidad.socios.aplicacion.CU145UsuariosDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.CU146PerfilDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.CU147ProductosDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.CU150AnaliticaDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.CU175PaquetesDeSocio;
import bo.aportaya.publicidad.socios.aplicacion.CambiarAccesoDelUsuario;
import bo.aportaya.publicidad.socios.aplicacion.CargarExpediente;
import bo.aportaya.publicidad.socios.aplicacion.ConfiguracionDeSocios;
import bo.aportaya.publicidad.socios.aplicacion.CribarExpediente;
import bo.aportaya.publicidad.socios.aplicacion.DocumentosDelExpediente;
import bo.aportaya.publicidad.socios.aplicacion.ExpedientesDeSocio;
import bo.aportaya.publicidad.socios.aplicacion.LimitesDelPaquete;
import bo.aportaya.publicidad.socios.aplicacion.RolesDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.TransaccionDeSocios;
import bo.aportaya.publicidad.socios.dominio.BeneficiarioFinal;
import bo.aportaya.publicidad.socios.dominio.PermisoDelSocio;
import bo.aportaya.publicidad.socios.infraestructura.BitacoraDelSocio;
import bo.aportaya.publicidad.socios.infraestructura.CargaDelExpedienteRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.DocumentosDelSocioRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.ExpedienteKybRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.ImportacionesRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.OpinionesDelSocioRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.PaquetesDeSocioRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.ProductosDelSocioRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.RespuestaDeResenaTransitoria;
import bo.aportaya.publicidad.socios.infraestructura.SucursalesDeLaTienda;
import bo.aportaya.publicidad.socios.infraestructura.SucursalesDelSocio;
import bo.aportaya.publicidad.socios.infraestructura.UsuariosDelSocioRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.VinculosDelSocioRepositorio;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

/**
 * El armado de las pruebas del lote L1 contra PostgreSQL REAL (Testcontainers, {@code sql/aplicar.sql} entero): las
 * piezas se construyen a mano, los colaboradores de otros servicios son los {@link DoblesDeSocios} declarados. Datos
 * SINTETICOS: razones sociales «Comercio de prueba N», NIT de secuencia, usuarios «Prueba Socios».
 */
abstract class BaseDeSocios {

    static final AtomicLong SECUENCIA = new AtomicLong(System.nanoTime() % 1_000_000_000L);

    static DSLContext dsl;
    static DSLContext fixtura;
    static TransaccionDeSocios tx;
    static ConfiguracionDeSocios config;
    static ExpedienteKybRepositorio expedientesRepo;
    static RolesDelSocio roles;
    static final CargaDelExpedienteRepositorio cargaRepo = new CargaDelExpedienteRepositorio();
    static final PaquetesDeSocioRepositorio paquetesRepo = new PaquetesDeSocioRepositorio();
    static final UUID GENERAL = UUID.fromString("e7000000-0000-4000-8000-000000000001");
    static DataSourceTransactionManager transacciones;
    static Datos datos;

    DoblesDeSocios.Identidad identidad;
    DoblesDeSocios.Cumplimiento cumplimiento;
    DoblesDeSocios.Nucleo nucleo;
    DoblesDeSocios.Almacen almacen;
    ExpedientesDeSocio expedientes;
    CU143AltaDeSocioConKyb cu143;
    DocumentosDelExpediente documentos;
    CU144CargarCatalogo cu144;
    CU145UsuariosDelSocio cu145;
    CambiarAccesoDelUsuario cambios;
    CargarExpediente cargar;
    CribarExpediente cribar;
    CU175PaquetesDeSocio cu175;
    CU146PerfilDelSocio cu146;
    CU147ProductosDelSocio cu147;
    CU150AnaliticaDelSocio cu150;
    DoblesDeSocios.Accesos accesos;

    @BeforeAll
    static void armarBase() {
        DataSource fuente = ComoElServicio.servicio();
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        fixtura = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
        transacciones = new DataSourceTransactionManager(fuente);
        datos = new Datos(dsl);
        tx = new TransaccionDeSocios(datos, transacciones);
        config = new ConfiguracionDeSocios(
                List.of("NIT", "MATRICULA_SEPREC", "PODER_REPRESENTANTE"),
                "INTERMEDIO",
                new java.math.BigDecimal("20"));
        expedientesRepo = new ExpedienteKybRepositorio();
        roles = new RolesDelSocio(new VinculosDelSocioRepositorio());
        // La categoria HOGAR de la semilla 27 (aplicar.sql no siembra): la misma fila, idempotente.
        fixture(
                """
                INSERT INTO publicidad.categoria_comercial (codigo, nombre, orden, icono_clave, activa)
                VALUES ('HOGAR', 'Hogar', 30, 'hogar', TRUE) ON CONFLICT (codigo) DO NOTHING
                """);
        // Terminos de la semilla minima 28 que usan las pruebas de CU-150 (mismas filas, idempotente).
        fixture(
                """
                INSERT INTO publicidad.termino_sentimiento (termino, polaridad, peso, activo)
                VALUES ('tarde', 'NEGATIVA', 1, TRUE), ('excelente', 'POSITIVA', 3, TRUE)
                ON CONFLICT (termino) DO NOTHING
                """);
    }

    private static void fixture(String sql) {
        fixtura.execute(sql);
    }

    @BeforeEach
    void armarDobles() {
        identidad = new DoblesDeSocios.Identidad();
        cumplimiento = new DoblesDeSocios.Cumplimiento();
        nucleo = new DoblesDeSocios.Nucleo();
        almacen = new DoblesDeSocios.Almacen();
        accesos = new DoblesDeSocios.Accesos(identidad);
        expedientes = new ExpedientesDeSocio(tx, expedientesRepo, cargaRepo, paquetesRepo, accesos, nucleo, config);
        cargar = new CargarExpediente(tx, expedientesRepo, cargaRepo, expedientes, accesos, config, Reloj.delSistema());
        cribar = new CribarExpediente(
                tx, expedientesRepo, cargaRepo, expedientes, accesos, cumplimiento, Reloj.delSistema());
        cu175 = new CU175PaquetesDeSocio(
                tx,
                roles,
                paquetesRepo,
                new BitacoraDelSocio(),
                new bo.aportaya.publicidad.socios.infraestructura.DifusionDeMiembrosRepositorio(),
                Reloj.delSistema());
        cu143 = new CU143AltaDeSocioConKyb(
                tx, expedientesRepo, expedientes, cargaRepo, nucleo, new Outbox("publicidad"), Reloj.delSistema());
        documentos = new DocumentosDelExpediente(
                tx, expedientesRepo, new DocumentosDelSocioRepositorio(), cargaRepo, almacen, Reloj.delSistema());
        var usuariosRepo = new UsuariosDelSocioRepositorio();
        var apoyo = new ApoyoDeUsuariosDelSocio(
                roles,
                usuariosRepo,
                accesos,
                new LimitesDelPaquete(paquetesRepo),
                new BitacoraDelSocio(),
                Reloj.delSistema());
        SucursalesDelSocio delNegocio = new SucursalesDeLaTienda();
        cu145 = new CU145UsuariosDelSocio(tx, roles, usuariosRepo, accesos, delNegocio, apoyo);
        cambios = new CambiarAccesoDelUsuario(tx, usuariosRepo, accesos, delNegocio, apoyo);
        cu146 = new CU146PerfilDelSocio(tx, roles);
        cu147 = new CU147ProductosDelSocio(
                tx,
                roles,
                new ProductosDelSocioRepositorio(),
                new ImportacionesRepositorio(),
                expedientesRepo,
                almacen,
                Reloj.delSistema());
        cu150 = new CU150AnaliticaDelSocio(
                tx, roles, new OpinionesDelSocioRepositorio(), new RespuestaDeResenaTransitoria(), Reloj.delSistema());
        cu144 = new CU144CargarCatalogo(
                tx, roles, new ImportacionesRepositorio(), expedientesRepo, almacen, Reloj.delSistema());
    }

    // ------------------------------------------------------------------ fixtura sintetica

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
                "SOC-" + id.toString().substring(0, 8),
                "+5917" + String.format("%07d", n % 10_000_000L));
        return id;
    }

    static ContextoSesion sesionDe(UUID usuarioId) {
        return ContextoSesion.de(
                usuarioId, "OPERADOR_PUBLICIDAD", new Traza(UUID.randomUUID().toString()));
    }

    static EntradaExpediente entradaSintetica() {
        long n = SECUENCIA.incrementAndGet();
        return new EntradaExpediente(
                "Comercio de prueba " + n,
                String.valueOf(10_000_000L + n % 89_999_999L),
                "SEPREC-" + n,
                "Calle de prueba " + n + ", La Paz",
                "Comercio",
                "contacto" + n + "@ejemplo.bo",
                null);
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

    /**
     * Un expediente listo para decidir: los tres documentos obligatorios, un representante con KYC (el doble de
     * identidad lo informa INTERMEDIO) y el cribado que fije el doble de cumplimiento. Devuelve el socio.
     */
    UUID expedienteCompleto(UUID operador) {
        UUID socio = cu143.abrir(entradaSintetica(), UUID.randomUUID().toString(), sesionDe(operador))
                .ficha()
                .socioId();
        for (String tipo : List.of("NIT", "MATRICULA_SEPREC", "PODER_REPRESENTANTE")) {
            documentos.subir(socio, tipo, pdf(), UUID.randomUUID().toString(), sesionDe(operador));
        }
        UUID representante = usuario();
        identidad.niveles.put(representante, "INTERMEDIO");
        designar(socio, representante, sesionDe(operador));
        beneficiarioUnico(socio, operador);
        cribar(socio, UUID.randomUUID().toString(), sesionDe(operador));
        return socio;
    }

    ExpedientesDeSocio.Vista designar(UUID socio, UUID usuario, ContextoSesion ctx) {
        return cargar.designarRepresentante(socio, usuario, null, version(socio), ctx);
    }

    ExpedientesDeSocio.Vista cribar(UUID socio, String clave, ContextoSesion ctx) {
        return cribar.solicitar(socio, clave, ctx);
    }

    ExpedientesDeSocio.Vista resolver(UUID socio, String decision, String motivo, ContextoSesion ctx) {
        return cu143.resolver(socio, decision, motivo, version(socio), ctx);
    }

    /** Un beneficiario final sintetico con el 100 %, declarado por ese operador. */
    void beneficiarioUnico(UUID socio, UUID operador) {
        cargar.declararBeneficiarios(
                socio, List.of(beneficiario("Persona Duena", "1000001", "100")), version(socio), sesionDe(operador));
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

    void habilitarGeneral(UUID socio) {
        cu175.habilitar(socio, GENERAL, null, UUID.randomUUID().toString(), sesionDe(usuario()));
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

    /** Un socio ACTIVO (expediente aprobado con cuatro ojos) con una publicacion BORRADOR insertada por la fixtura. */
    UUID socioActivoConProducto() {
        UUID socio = expedienteCompleto(usuario());
        resolver(socio, "APROBAR", null, sesionDe(usuario()));
        habilitarGeneral(socio);
        productoSintetico(socio, "BORRADOR", "PENDIENTE");
        return socio;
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

    /** Un socio recien abierto (POSTULADO) por un operador sintetico. */
    UUID socioNuevo() {
        return cu143.abrir(entradaSintetica(), UUID.randomUUID().toString(), sesionDe(usuario()))
                .ficha()
                .socioId();
    }

    /** Un usuario sintetico con un vinculo ACTIVO y ese rol en el socio. */
    /** Una sucursal ACTIVA (fixtura SINTETICA) de ese negocio. */
    static UUID sucursal(UUID socio) {
        UUID id = UUID.randomUUID();
        fixtura.execute(
                """
                INSERT INTO publicidad.sucursal_socio (id, socio_comercial_id, nombre, direccion, ciudad, latitud, longitud, horario, estado, clave_idempotencia, actualizada_en)
                VALUES (?, ?, ?, 'Calle', 'La Paz', 0, 0, '[]', 'ACTIVA', ?, now())
                """,
                id,
                socio,
                "Local " + SECUENCIA.incrementAndGet(),
                id.toString());
        return id;
    }

    /** Limita a esas sucursales a un usuario ya vinculado (fixtura). */
    static UUID limitado(UUID socio, String rol, UUID... sucursales) {
        UUID u = vinculado(socio, rol);
        fixtura.execute(
                "UPDATE publicidad.representante_socio_comercial SET alcance_sucursales = 'ELEGIDAS' WHERE usuario_id = ?",
                u);
        for (UUID s : sucursales) {
            fixtura.execute(
                    """
                    INSERT INTO publicidad.sucursal_usuario_socio (representante_socio_comercial_id, sucursal_socio_id, otorgado_por, otorgado_en)
                    SELECT id, ?, ?, now() FROM publicidad.representante_socio_comercial WHERE usuario_id = ?
                    """,
                    s,
                    u,
                    u);
        }
        return u;
    }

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
}
