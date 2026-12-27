package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.jooq.DSLContext;
import org.jooq.exception.DataAccessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El codigo bajo prueba nunca corre como el dueno de la base, tampoco si se sale de la transaccion. */
class ConexionConRolRepositorioTest extends BaseDeCU08 {

    private static String rol(DSLContext base) {
        return base.fetchValue("SELECT current_user::text").toString();
    }

    @Test
    @DisplayName("rls: el codigo bajo prueba entra con svc_identidad dentro y fuera de una transaccion")
    void elCodigoEntraConSuRol() {
        assertThat(rol(dsl)).isEqualTo("svc_identidad");
        assertThat(transaccion.<String>execute(t -> rol(dsl))).isEqualTo("svc_identidad");
        assertThatThrownBy(() -> dsl.execute("DELETE FROM identidad.usuario"))
                .isInstanceOfSatisfying(
                        DataAccessException.class, e -> assertThat(e.sqlState()).isEqualTo("42501"));
    }

    @Test
    @DisplayName("rls: lo que siembra la prueba va como el dueno, y dentro de la transaccion comparte la del codigo")
    void loQueSiembraLaPrueba() {
        assertThat(rol(siembra)).isNotEqualTo("svc_identidad");
        transaccion.executeWithoutResult(t -> {
            String conexion = "SELECT pg_backend_pid()";
            assertThat(siembra.fetchValue(conexion)).isEqualTo(dsl.fetchValue(conexion));
            assertThat(rol(siembra)).isEqualTo("svc_identidad");
            assertThat(rol(TransaccionesDePrueba.comoDueno(siembra))).isNotEqualTo("svc_identidad");
            assertThat(rol(dsl)).isEqualTo("svc_identidad");
        });
    }
}
