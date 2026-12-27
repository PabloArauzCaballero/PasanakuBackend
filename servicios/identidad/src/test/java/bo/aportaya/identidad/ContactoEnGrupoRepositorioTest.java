package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.ConsultarContactoEnGrupo;
import bo.aportaya.identidad.infraestructura.ContactoEnGrupoRepositorio;
import bo.aportaya.identidad.infraestructura.clientes.GruposPorHttp;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Perfil del integrante (2026-10-21): el telefono de alguien contra PostgreSQL real, detras de la respuesta de grupos.
 * Grupos es un DOBLE declarado (la respuesta de {@code compartenGrupo}); la forma de su contrato la cubre
 * {@code GruposPorHttpPactoContratoTest}. Datos sinteticos.
 */
class ContactoEnGrupoRepositorioTest {

    private static DSLContext dsl;
    private static PlatformTransactionManager transacciones;
    private static FixturaDeIdentidad fixtura;
    private static ContactoEnGrupoRepositorio repositorio;

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_identidad");
        transacciones = new DataSourceTransactionManager(fuente);
        repositorio = new ContactoEnGrupoRepositorio(
                new Datos(DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES)));
        dsl = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
        fixtura = new FixturaDeIdentidad(dsl);
    }

    /** Grupos como doble: responde lo que la prueba diga, sin red. */
    private static class GruposDoble extends GruposPorHttp {
        private final boolean comparten;

        GruposDoble(boolean comparten) {
            super(org.springframework.web.client.RestClient.builder(), "http://no-se-usa");
            this.comparten = comparten;
        }

        @Override
        public boolean compartenGrupo(UUID grupoId, UUID usuarioId) {
            return comparten;
        }
    }

    private static ContextoSesion de(UUID usuario) {
        return ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private static String telefono() {
        return TelefonosDePrueba.unico();
    }

    /** Como la ruta: la prueba NO abre la transaccion. Abrirla aca escondio que en el servicio nadie la abria. */
    private static String consultar(boolean comparten, UUID quienPregunta, UUID otro) {
        return caso(new GruposDoble(comparten), true).ejecutar(UUID.randomUUID(), otro, de(quienPregunta), "10.0.0.8");
    }

    private static ConsultarContactoEnGrupo caso(GruposPorHttp grupos, boolean habilitado) {
        return new ConsultarContactoEnGrupo(grupos, repositorio, transacciones, habilitado);
    }

    private static long rastrosDe(UUID quien) {
        return dsl.fetchOne("SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?", quien)
                .get(0, Long.class);
    }

    @Test
    @DisplayName("contacto · si grupos dice que comparten, se lee el telefono de la otra persona (no el propio)")
    void compartenLeeElTelefonoDelOtro() {
        String suyo = telefono();
        UUID beto = fixtura.usuario(suyo);
        UUID ana = fixtura.usuario(telefono());

        assertThat(consultar(true, ana, beto)).isEqualTo(suyo);
    }

    @Test
    @DisplayName("rechaza · si grupos dice que no comparten, es 403 y no se lee nada")
    void noCompartenEs403() {
        UUID beto = fixtura.usuario(telefono());
        UUID carla = fixtura.usuario(telefono());

        assertThatThrownBy(() -> consultar(false, carla, beto)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("rechaza · una persona que no existe es el mismo 403: la respuesta no cuenta quien existe")
    void inexistenteEsElMismo403() {
        UUID ana = fixtura.usuario(telefono());

        assertThatThrownBy(() -> consultar(true, ana, UUID.randomUUID())).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName(
            "rechaza · apagado (como nace) es 403 para cualquiera: no le pregunta a grupos ni deja rastro de lectura")
    void apagadoNoPreguntaNiLee() {
        UUID beto = fixtura.usuario(telefono());
        UUID ana = fixtura.usuario(telefono());
        var grupos = new GruposDoble(true) {
            private boolean preguntado;

            @Override
            public boolean compartenGrupo(UUID grupoId, UUID usuarioId) {
                preguntado = true;
                return super.compartenGrupo(grupoId, usuarioId);
            }
        };

        assertThatThrownBy(() -> caso(grupos, false).ejecutar(UUID.randomUUID(), beto, de(ana), "10.0.0.8"))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(grupos.preguntado).isFalse();
        assertThat(rastrosDe(ana)).isZero();
    }

    @Test
    @DisplayName("rechaza · D9 fila 1: leer el contacto de otra persona deja 1 fila de rastro; sin origen no se lee")
    void contactoDejaRastroConElRolReal() {
        UUID beto = fixtura.usuario(telefono());
        UUID ana = fixtura.usuario(telefono());

        consultar(true, ana, beto);

        assertThat(rastrosDe(ana)).isEqualTo(1);
        UUID carla = fixtura.usuario(telefono());
        assertThatThrownBy(() -> caso(new GruposDoble(true), true).ejecutar(UUID.randomUUID(), beto, de(carla), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(rastrosDe(carla)).isZero();
    }
}
