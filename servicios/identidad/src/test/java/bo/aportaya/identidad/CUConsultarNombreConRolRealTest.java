package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.ConsultarNombreDelTitular;
import bo.aportaya.identidad.infraestructura.ParticipantesRepositorio;
import bo.aportaya.identidad.infraestructura.TitularesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.util.UUID;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.support.TransactionTemplate;

/** CU-15 · el nombre para el extracto, con {@code svc_identidad} y la RLS real. Datos sinteticos. */
class CUConsultarNombreConRolRealTest {

    private static DSLContext dsl;
    private static TransactionTemplate transaccion;
    private static FixturaDeIdentidad fixtura;
    private static ConsultarNombreDelTitular consulta;

    @BeforeAll
    static void armar() {
        var contenedor = BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(
                contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(TransaccionesDePrueba.gestor(fuente));
        fixtura = new FixturaDeIdentidad(dsl);
        consulta = new ConsultarNombreDelTitular(
                new Datos(dsl), new TitularesRepositorio(), new ParticipantesRepositorio(), Reloj.delSistema());
    }

    @Test
    @DisplayName("rls · correcto: la persona lee su nombre y nada mas, y el rastro es una lectura propia")
    void propia() {
        UUID ana = persona();
        String esperado = (String) dsl.fetchValue(
                "SELECT nombres || ' ' || apellidos FROM identidad.usuario WHERE id = ?", ana);

        assertThat(comoServicio(() -> consulta.ejecutar(ana, "10.0.0.7", como(ana, "PARTICIPANTE"))))
                .contains(esperado);
        assertThat(rastroDe(ana, ana)).isEqualTo(1);
    }

    @Test
    @DisplayName("rls · limite: un operador lee el de otro a su nombre; una cuenta que no existe no deja rastro")
    void operador() {
        UUID ana = persona();
        UUID operador = persona();
        UUID nadie = UUID.randomUUID();

        assertThat(comoServicio(() -> consulta.ejecutar(ana, "10.0.0.7", como(operador, "BACKOFFICE"))))
                .isPresent();
        assertThat(comoServicio(() -> consulta.ejecutar(nadie, "10.0.0.7", como(operador, "BACKOFFICE"))))
                .isEmpty();
        assertThat(rastroDe(operador, ana)).isEqualTo(1);
        assertThat(rastroDe(operador, nadie)).isZero();
    }

    @Test
    @DisplayName("rls · invalido: una persona que pregunta por otra se rechaza, sin leer ni escribir")
    void ajena() {
        UUID ana = persona();
        UUID beto = persona();
        long antes = rastroTotal();

        assertThatThrownBy(() ->
                        comoServicio(() -> consulta.ejecutar(ana, "10.0.0.7", como(beto, "PARTICIPANTE"))))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(rastroTotal()).isEqualTo(antes);
    }

    private static UUID persona() {
        return fixtura.usuario(telefonoUnico());
    }

    /** Al azar y no por contador: la base es compartida con las otras clases y un contador fijo choca. */
    private static String telefonoUnico() {
        return TelefonosDePrueba.unico();
    }

    private static Traza nuevaTraza() {
        return new Traza(UUID.randomUUID().toString());
    }

    private static ContextoSesion como(UUID usuario, String rol) {
        return ContextoSesion.de(usuario, rol, nuevaTraza());
    }

    private static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(estado -> {
            dsl.execute("SET LOCAL ROLE svc_identidad");
            return acto.get();
        });
    }

    private static int rastroDe(UUID consultor, UUID afectado) {
        return (Integer) dsl.fetchValue(
                """
                SELECT count(*)::int FROM comun.registro_acceso_datos
                WHERE usuario_consultor_id = ? AND usuario_afectado_id = ?
                """,
                consultor,
                afectado);
    }

    private static long rastroTotal() {
        return (Long) dsl.fetchValue("SELECT count(*) FROM comun.registro_acceso_datos");
    }
}
