package bo.aportaya.plataforma.pruebas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.SQLException;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** ADR-093 · la conexion de las pruebas nace con el rol real, y con el rigen politicas de fila y permisos. */
class ComoElServicioRepositorioTest {

    private static final String ALTA = "INSERT INTO nucleo_financiero.cuenta_billetera (id) VALUES (?)";

    @BeforeAll
    static void calentarElContenedor() {
        BaseDePrueba.contenedor();
    }

    private static String quien(DataSource fuente) {
        return new JdbcTemplate(fuente).queryForObject("SELECT current_user::text", String.class);
    }

    @Test
    @DisplayName("cada conexion entra con el rol pedido, y RESET ROLE no devuelve al dueno")
    void entraConElRol() throws SQLException {
        assertThat(quien(ComoElServicio.conRol("svc_aportes"))).isEqualTo("svc_aportes");
        try (var c = ComoElServicio.conRol("svc_aportes").getConnection();
                var s = c.createStatement()) {
            s.execute("RESET ROLE");
            try (var r = s.executeQuery("SELECT current_user::text")) {
                assertThat(r.next()).isTrue();
                assertThat(r.getString(1)).isEqualTo("svc_aportes");
            }
        }
        assertThat(quien(ComoElServicio.dueno())).isNotEqualTo("svc_aportes");
    }

    @Test
    @DisplayName("con el rol rigen los permisos: el esquema de otro servicio no se lee")
    void rigenLosPermisos() {
        var servicio = new JdbcTemplate(ComoElServicio.conRol("svc_aportes"));
        assertThatThrownBy(() -> servicio.queryForList("SELECT id FROM identidad.usuario LIMIT 1"))
                .hasStackTraceContaining("permission denied");
    }

    @Test
    @DisplayName("con el rol rige la politica de fila: sin sesion no se inserta una fila de una persona")
    void rigeLaPoliticaDeFila() {
        var servicio = new JdbcTemplate(ComoElServicio.conRol("svc_nucleo_financiero"));
        assertThatThrownBy(() -> servicio.update(ALTA, UUID.randomUUID()))
                .hasStackTraceContaining("row-level security");
    }

    @Test
    @DisplayName("con el rol rige su search_path: lo de otro servicio, sin calificar, ni siquiera existe")
    void rigeSuRutaDeEsquemas() {
        var servicio = new JdbcTemplate(ComoElServicio.conRol("svc_erp"));
        assertThat(servicio.queryForObject("SHOW search_path", String.class).replace(" ", ""))
                .isEqualTo("erp,catalogo,comun");
        assertThatThrownBy(() -> servicio.queryForList("SELECT id FROM usuario LIMIT 1"))
                .hasStackTraceContaining("does not exist");
    }

    @Test
    @DisplayName("no se puede pedir un rol que no sea de servicio")
    void soloRolesDeServicio() {
        assertThatThrownBy(() -> ComoElServicio.conRol("pasanaku")).isInstanceOf(IllegalArgumentException.class);
    }
}
