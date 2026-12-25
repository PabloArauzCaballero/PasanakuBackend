package bo.aportaya.erp.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.sql.SQLException;
import org.jooq.exception.DataAccessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-100 · AP-CU100-10. El texto es el que da PostgreSQL con la regla de nucleo-financiero puesta. */
class AsientosSinPeriodoTest {

    private static DataAccessException rechazo(String funcion) {
        return new DataAccessException(
                "SQL [UPDATE erp.periodo_contable ...]",
                new SQLException("ERROR: asientos fuera de todo periodo\n  Where: PL/pgSQL function " + funcion
                        + "() line 11 at RAISE"));
    }

    @Test
    @DisplayName("el rechazo del libro por asientos sin periodo se vuelve AP-CU100-10")
    void seTraduce() {
        var error = AsientosSinPeriodo.traducir(rechazo("fn_ctb_cierre_sin_huecos"));

        assertThat(error).isInstanceOf(ErrorDeNegocio.class);
        assertThat(((ErrorDeNegocio) error).codigo().valor()).isEqualTo("AP-CU100-10");
    }

    @Test
    @DisplayName("cualquier otro fallo queda como esta: no se disfraza")
    void otroFallo() {
        var otro = rechazo("fn_ctb_cierre_del_periodo");
        var sinMensaje = new IllegalStateException();

        assertThat(AsientosSinPeriodo.traducir(otro)).isSameAs(otro);
        assertThat(AsientosSinPeriodo.traducir(sinMensaje)).isSameAs(sinMensaje);
    }
}
