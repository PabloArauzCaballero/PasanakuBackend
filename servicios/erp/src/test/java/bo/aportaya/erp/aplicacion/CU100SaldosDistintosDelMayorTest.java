package bo.aportaya.erp.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.sql.SQLException;
import org.jooq.exception.DataAccessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-100 · AP-CU100-12. */
class CU100SaldosDistintosDelMayorTest {

    private static DataAccessException rechazo(String funcion) {
        return new DataAccessException(
                "SQL [UPDATE erp.periodo_contable ...]",
                new SQLException("ERROR: R-CTB-22\n  Where: PL/pgSQL function " + funcion + "() line 6 at RAISE"));
    }

    @Test
    @DisplayName(
            "rechaza R-CTB-22: un saldo distinto del mayor se vuelve AP-CU100-12, tambien pasando antes por la otra traduccion")
    void seTraduce() {
        var error = SaldosDistintosDelMayor.traducir(
                AsientosSinPeriodo.traducir(rechazo("fn_ctb_cierre_con_saldos_del_mayor")));

        assertThat(error).isInstanceOf(ErrorDeNegocio.class);
        assertThat(((ErrorDeNegocio) error).codigo().valor()).isEqualTo("AP-CU100-12");
    }

    @Test
    @DisplayName("rechaza solo eso: cualquier otro fallo queda como esta")
    void otroFallo() {
        var otro = rechazo("fn_ctb_cierre_del_periodo");
        var sinMensaje = new IllegalStateException();

        assertThat(SaldosDistintosDelMayor.traducir(otro)).isSameAs(otro);
        assertThat(SaldosDistintosDelMayor.traducir(sinMensaje)).isSameAs(sinMensaje);
    }
}
