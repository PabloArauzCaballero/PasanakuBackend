package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.ConsultarTitulares;
import bo.aportaya.identidad.infraestructura.ParticipantesRepositorio;
import bo.aportaya.identidad.infraestructura.TitularesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.util.List;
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

/**
 * P-F6-2 (decision de Pablo, 2026-12-04: «registrar con el operador») · la consulta de titulares que kyc le hace a
 * identidad, con el ROL REAL del servicio ({@code svc_identidad}, RLS forzada) y no como dueno de la base. Antes, el
 * rastro de la lectura se escribia con {@code app.rol=sistema} y {@code pol_registro_acceso_datos_reservado} (que solo
 * admite BACKOFFICE, CUMPLIMIENTO y AUDITOR) lo rechazaba con 42501: la cola y la decision de KYC daban
 * {@code AP-CU01-13}. Ahora el rastro se escribe con el contexto del operador que origino la lectura, y la politica no
 * cambia.
 *
 * <p>Tres niveles: correcto (la PERSONA que registra su cuenta de cobro se lee a si misma: lectura propia, consultor =
 * afectado, AMB-F15; y un operador de BACKOFFICE lee dos titulares); limite (BACKOFFICE y AUDITOR sobre otra persona;
 * un id sin cuenta no aparece ni deja rastro); invalido (sin operador, o una persona que pregunta por otra, aunque sea
 * junto con ella misma: 403 del contrato, nada leido y nada escrito).
 * Datos sinteticos.
 */
class CUConsultarTitularesConRolRealTest {

    private static DSLContext dsl;
    private static TransactionTemplate transaccion;
    private static FixturaDeIdentidad fixtura;
    private static ConsultarTitulares consulta;

    @BeforeAll
    static void armar() {
        var contenedor = BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(
                contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(TransaccionesDePrueba.gestor(fuente));
        fixtura = new FixturaDeIdentidad(dsl);
        consulta = new ConsultarTitulares(
                new Datos(dsl), new TitularesRepositorio(), new ParticipantesRepositorio(), Reloj.delSistema());
    }

    @Test
    @DisplayName("rls · correcto: con svc_identidad, el operador de BACKOFFICE lee dos titulares y el rastro queda a"
            + " su nombre (sin 42501)")
    void elOperadorLeeYQuedaElRastro() {
        UUID operador = persona();
        UUID ana = persona();
        UUID beto = persona();

        var leidos =
                comoServicio(() -> consulta.ejecutar(List.of(ana, beto), "10.0.0.7", como(operador, "BACKOFFICE")));

        assertThat(leidos).extracting(ConsultarTitulares.Titular::usuarioId).containsExactlyInAnyOrder(ana, beto);
        assertThat(rastroDe(operador)).isEqualTo(2);
        assertThat(rastroDe(operador, ana)).isEqualTo(1);
        assertThat(rastroDe(operador, beto)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rls · correcto (AMB-F15): la persona se lee a si misma con su token de PARTICIPANTE y el rastro es una"
                    + " lectura propia, consultor = afectado")
    void lecturaPropia() {
        UUID persona = persona();

        var leidos = comoServicio(() -> consulta.ejecutar(List.of(persona), "10.0.0.7", como(persona, "PARTICIPANTE")));

        assertThat(leidos).extracting(ConsultarTitulares.Titular::usuarioId).containsExactly(persona);
        assertThat(rastroDe(persona, persona)).isEqualTo(1);
    }

    @Test
    @DisplayName("rls · limite: un id sin cuenta no aparece ni deja rastro, y AUDITOR (el otro borde de los roles"
            + " privilegiados) tambien deja su fila")
    void desconocidoYAuditor() {
        UUID auditor = persona();
        UUID ana = persona();
        UUID nadie = UUID.randomUUID();

        var leidos = comoServicio(() -> consulta.ejecutar(List.of(ana, nadie), "10.0.0.7", como(auditor, "AUDITOR")));

        assertThat(leidos).extracting(ConsultarTitulares.Titular::usuarioId).containsExactly(ana);
        assertThat(rastroDe(auditor)).isEqualTo(1);
        assertThat(rastroDe(auditor, nadie)).isZero();
    }

    @Test
    @DisplayName("rls · invalido: sin operador, o un PARTICIPANTE que pregunta por otra persona (sola o junto con el),"
            + " se rechaza con 403 del contrato y no se escribe nada")
    void sinOperadorNoHayLectura() {
        UUID ana = persona();
        UUID participante = persona();
        long antes = rastroTotal();

        assertThatThrownBy(() -> comoServicio(() -> consulta.ejecutar(List.of(ana), "10.0.0.7", null)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> comoServicio(
                        () -> consulta.ejecutar(List.of(ana), "10.0.0.7", como(participante, "PARTICIPANTE"))))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> comoServicio(() -> consulta.ejecutar(
                        List.of(ana), "10.0.0.7", ContextoSesion.deSistema(UUID.randomUUID(), nuevaTraza()))))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> comoServicio(() ->
                        consulta.ejecutar(List.of(participante, ana), "10.0.0.7", como(participante, "PARTICIPANTE"))))
                .isInstanceOf(AccessDeniedException.class);

        assertThat(rastroTotal()).isEqualTo(antes);
        assertThat(rastroDe(participante)).isZero();
    }

    private static UUID persona() {
        return fixtura.usuario(telefonoUnico());
    }

    /** Al azar y no por contador: la base es compartida con las otras clases y un contador fijo choca. */
    private static String telefonoUnico() {
        return "+5917%07d".formatted(Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 10_000_000L));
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

    private static int rastroDe(UUID consultor) {
        return (Integer) dsl.fetchValue(
                """
                SELECT count(*)::int FROM comun.registro_acceso_datos
                WHERE usuario_consultor_id = ? AND tipo_dato = 'FICHA_PARTICIPANTE' AND operacion = 'LECTURA'
                """,
                consultor);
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
