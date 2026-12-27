package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** CU-192 y CU-193 · cada ruta del libro con el rol real de la base (ADR-093): con su permiso anda, con el de la bitacora no. */
class CU192RolRealTest extends BaseDelLibro {

    private static final String LEER = "CONTABILIDAD_LIBRO_LEER";

    private void soloCon(String permiso, Supplier<MockHttpServletRequestBuilder> pedido) throws Exception {
        long antes = rastrosDelOperador();
        assertThat(estado(pedido.get(), "SYSTEMS_ADMIN", "AUDITORIA_LEER")).isEqualTo(403);
        assertThat(rastrosDelOperador()).as("un rechazo no lee nada").isEqualTo(antes);
        assertThat(estado(pedido.get(), permiso)).isEqualTo(200);
        assertThat(rastrosDelOperador()).as("toda lectura deja rastro").isGreaterThan(antes);
    }

    private int estado(MockHttpServletRequestBuilder pedido, String... permisos) throws Exception {
        return mvc.perform(pedido.param("desde", DIA)
                        .param("hasta", DIA)
                        .with(Sesiones.de(operador, "BACKOFFICE", permisos)))
                .andReturn()
                .getResponse()
                .getStatus();
    }

    private long rastrosDelOperador() {
        return contar("SELECT count(*)::int FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?", operador);
    }

    @Test
    @DisplayName(
            "rls · las ocho rutas del libro responden con su permiso y rechazan a quien solo lee la bitácora, sin rastro")
    void cadaRuta() throws Exception {
        UUID recarga = UUID.randomUUID();
        UUID asiento = asientoCuadrado("BILLETERA", UUID.randomUUID(), "10.00");
        movimiento("RECARGA", "ORDEN_RECARGA", recarga, "10.00", "BOB", asiento);

        soloCon(LEER, () -> get("/contabilidad/asientos"));
        soloCon(LEER, () -> get("/contabilidad/asientos/{asientoId}", asiento));
        soloCon(LEER, () -> get("/contabilidad/operaciones/{clase}/{operacionId}", "RECARGA", recarga));
        soloCon(LEER, () -> get("/contabilidad/operaciones/{clase}", "RECARGA").param("ids", recarga.toString()));
        soloCon(LEER, () -> get("/contabilidad/control"));
        soloCon(LEER, () -> get("/contabilidad/control/movimientos-por-revisar"));
        soloCon(LEER, () -> get("/contabilidad/control/asientos-que-no-cuadran"));
        soloCon("CONTABILIDAD_ERP_REPORTES", () -> get("/contabilidad/asientos/exportacion"));
    }
}
