package bo.aportaya.publicidad.socios;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.publicidad.socios.aplicacion.CU143AltaDeSocioConKyb;
import bo.aportaya.publicidad.socios.aplicacion.CU143AltaDeSocioConKyb.EntradaExpediente;
import bo.aportaya.publicidad.socios.aplicacion.ConfiguracionDeSocios;
import bo.aportaya.publicidad.socios.aplicacion.DocumentosDelExpediente;
import bo.aportaya.publicidad.socios.aplicacion.ExpedientesDeSocio;
import bo.aportaya.publicidad.socios.aplicacion.RolesDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.TransaccionDeSocios;
import bo.aportaya.publicidad.socios.infraestructura.DocumentosDelSocioRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.ExpedienteKybRepositorio;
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
import org.springframework.jdbc.datasource.DriverManagerDataSource;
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
    static DataSourceTransactionManager transacciones;
    static Datos datos;

    DoblesDeSocios.Identidad identidad;
    DoblesDeSocios.Cumplimiento cumplimiento;
    DoblesDeSocios.Nucleo nucleo;
    DoblesDeSocios.Almacen almacen;
    ExpedientesDeSocio expedientes;
    CU143AltaDeSocioConKyb cu143;
    DocumentosDelExpediente documentos;

    @BeforeAll
    static void armarBase() {
        var c = BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(c.getJdbcUrl(), c.getUsername(), c.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        fixtura = DSL.using(fuente, SQLDialect.POSTGRES);
        transacciones = new DataSourceTransactionManager(fuente);
        datos = new Datos(dsl);
        tx = new TransaccionDeSocios(datos, transacciones);
        config = new ConfiguracionDeSocios(List.of("NIT", "MATRICULA_SEPREC", "PODER_REPRESENTANTE"), "INTERMEDIO", "");
        expedientesRepo = new ExpedienteKybRepositorio();
        roles = new RolesDelSocio(new VinculosDelSocioRepositorio());
    }

    @BeforeEach
    void armarDobles() {
        identidad = new DoblesDeSocios.Identidad();
        cumplimiento = new DoblesDeSocios.Cumplimiento();
        nucleo = new DoblesDeSocios.Nucleo();
        almacen = new DoblesDeSocios.Almacen();
        expedientes = new ExpedientesDeSocio(tx, expedientesRepo, nucleo, config);
        cu143 = new CU143AltaDeSocioConKyb(
                tx,
                expedientesRepo,
                expedientes,
                identidad,
                cumplimiento,
                nucleo,
                config,
                new Outbox("publicidad"),
                Reloj.delSistema());
        documentos = new DocumentosDelExpediente(
                tx, expedientesRepo, new DocumentosDelSocioRepositorio(), almacen, Reloj.delSistema());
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
        return new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D};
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
        cu143.designarRepresentante(socio, representante, sesionDe(operador));
        cu143.solicitarCribado(socio, UUID.randomUUID().toString(), sesionDe(operador));
        return socio;
    }

    static int contar(String sql, Object... p) {
        return ((Number) fixtura.fetchOne(sql, p).get(0)).intValue();
    }

    static String uno(String sql, Object... p) {
        var f = fixtura.fetchOne(sql, p);
        return f == null ? null : String.valueOf(f.get(0));
    }
}
