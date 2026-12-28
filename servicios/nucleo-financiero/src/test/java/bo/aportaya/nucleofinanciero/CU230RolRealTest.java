package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import bo.aportaya.plataforma.pruebas.web.Sesiones;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** CU-230 y CU-193 · las lecturas nuevas con el rol real de la base (ADR-093). */
class CU230RolRealTest extends BaseDelLibro {

    private int estado(MockHttpServletRequestBuilder pedido, String... permisos) throws Exception {
        return mvc.perform(pedido.with(Sesiones.de(operador, "BACKOFFICE", permisos)))
                .andReturn()
                .getResponse()
                .getStatus();
    }

    @Test
    @DisplayName("rls · el control, sus casos y los reportes del periodo responden con su permiso y con ningun otro")
    void lecturas() throws Exception {
        asientoCuadrado("BILLETERA", java.util.UUID.randomUUID(), "10.00");

        assertThat(estado(get("/contabilidad/control-diario"), "BILLETERA_VER")).isEqualTo(403);
        assertThat(estado(get("/contabilidad/control-diario"), "AUDITORIA_LEER"))
                .isEqualTo(200);
        assertThat(estado(get("/contabilidad/casos"), "BILLETERA_VER")).isEqualTo(403);
        assertThat(estado(get("/contabilidad/casos"), "AUDITORIA_LEER")).isEqualTo(200);

        var sumas =
                get("/contabilidad/reportes/sumas-y-saldos").param("desde", DIA).param("hasta", DIA);
        assertThat(estado(sumas, "CONTABILIDAD_LIBRO_LEER")).isEqualTo(403);
        assertThat(estado(sumas, "CONTABILIDAD_ERP_REPORTES")).isEqualTo(200);

        var mayor = get("/contabilidad/reportes/mayor")
                .param("desde", DIA)
                .param("hasta", DIA)
                .param("cuentaCodigo", FixturaDeEspejo.actual().codigoCustodia());
        assertThat(estado(mayor, "CONTABILIDAD_LIBRO_LEER")).isEqualTo(403);
        assertThat(estado(mayor, "CONTABILIDAD_ERP_REPORTES")).isEqualTo(200);
    }
}
