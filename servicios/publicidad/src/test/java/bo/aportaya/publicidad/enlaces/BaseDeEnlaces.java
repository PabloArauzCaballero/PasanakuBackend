package bo.aportaya.publicidad.enlaces;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.publicidad.enlaces.aplicacion.AbrirEnlace;
import bo.aportaya.publicidad.enlaces.aplicacion.CU185AdministrarEnlaces;
import bo.aportaya.publicidad.enlaces.aplicacion.ConfiguracionDeEnlaces;
import bo.aportaya.publicidad.enlaces.aplicacion.ConsultarEnlaces;
import bo.aportaya.publicidad.enlaces.dominio.Enlace;
import bo.aportaya.publicidad.enlaces.infraestructura.CambiosDeEnlaceRepositorio;
import bo.aportaya.publicidad.enlaces.infraestructura.EnlaceRepositorio;
import bo.aportaya.publicidad.socios.aplicacion.TransaccionDeSocios;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

/**
 * El armado de CU-185 contra PostgreSQL real. TODA conexion abre con el rol {@code svc_publicidad}, el que usa el servicio
 * desplegado: probar como duenio de la base esconde los permisos que faltan. Datos sinteticos.
 */
abstract class BaseDeEnlaces {

    static final String PERMITIDO = "https://aportaya.example/promo";
    static final String AJENO = "https://otro.example/evento";
    static final AtomicReference<Instant> AHORA = new AtomicReference<>();

    static DSLContext dsl;
    static CU185AdministrarEnlaces cu185;
    static ConsultarEnlaces consultas;
    static AbrirEnlace abrir;

    final ContextoSesion operador = persona();
    final ContextoSesion aprobador = persona();

    @BeforeAll
    static void armar() {
        var c = BaseDePrueba.contenedor();
        var fuente = new DriverManagerDataSource(c.getJdbcUrl(), c.getUsername(), c.getPassword());
        var opciones = new Properties();
        opciones.setProperty("options", "-c role=svc_publicidad");
        fuente.setConnectionProperties(opciones);
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        assertThat(dsl.fetchValue("select current_user::text")).isEqualTo("svc_publicidad");

        var tx = new TransaccionDeSocios(new Datos(dsl), new DataSourceTransactionManager(fuente));
        var enlaces = new EnlaceRepositorio();
        var cambios = new CambiosDeEnlaceRepositorio();
        var config = new ConfiguracionDeEnlaces("https://ir.aportaya.example", List.of("aportaya.example"));
        Reloj reloj = AHORA::get;
        cu185 = new CU185AdministrarEnlaces(tx, enlaces, cambios, config, reloj);
        consultas = new ConsultarEnlaces(tx, enlaces, cambios, reloj);
        abrir = new AbrirEnlace(tx, enlaces, reloj);
    }

    @BeforeEach
    void hora() {
        // La base guarda microsegundos: con nanosegundos, el instante exacto del vencimiento no seria el mismo.
        AHORA.set(Instant.now().truncatedTo(ChronoUnit.MICROS));
    }

    static ContextoSesion persona() {
        return ContextoSesion.de(
                UUID.randomUUID(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    Enlace crear(String destino) {
        return cu185.crear("Cartel de prueba", destino, null, "para la feria", operador);
    }

    /** Adelanta el reloj: dos cambios seguidos no comparten instante. */
    static void pasan(long segundos) {
        AHORA.updateAndGet(i -> i.plusSeconds(segundos));
    }

    static Optional<String> abrir(Enlace enlace) {
        return abrir.destinoDe(enlace.codigo(), new Traza(UUID.randomUUID().toString()));
    }

    List<String> acciones(Enlace enlace) {
        return consultas.historial(enlace.id(), null, null, null, operador).items().stream()
                .map(Enlace.Cambio::accion)
                .toList();
    }

    static void rechaza(String codigo, ThrowingCallable accion) {
        ErrorDeNegocio error = catchThrowableOfType(ErrorDeNegocio.class, accion);
        assertThat(error).as("se esperaba " + codigo).isNotNull();
        assertThat(error.codigo().valor()).isEqualTo(codigo);
    }
}
