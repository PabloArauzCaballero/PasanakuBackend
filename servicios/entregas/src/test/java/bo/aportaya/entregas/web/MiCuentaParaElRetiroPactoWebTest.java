package bo.aportaya.entregas.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino;
import bo.aportaya.entregas.aplicacion.CU18VerificarPorOperador;
import bo.aportaya.entregas.aplicacion.ConsultarMiCuentaDeCobro;
import bo.aportaya.entregas.aplicacion.VerificacionDeCuentaDePrueba;
import bo.aportaya.entregas.dominio.LecturaDeEntrega.MiCuenta;
import bo.aportaya.entregas.dominio.puertos.TitularDeLaBilletera;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-11 · la mitad PRODUCTORA de {@code contratos/pactos/nucleo-financiero-entregas-cuenta-de-cobro.json}: el controlador
 * REAL, con la lectura doblada, responde EXACTAMENTE el ejemplo del pacto. La consumidora es {@code
 * DuenosDeCuentaYNegocioPactoContratoTest} de nucleo-financiero.
 */
@PruebaWeb(CuentasBancariasController.class)
@MockitoBean(
        types = {
            bo.aportaya.entregas.aplicacion.RevisarCuentaPorDecidir.class,
            VerificacionDeCuentaDePrueba.class,
            CU18RegistrarCuentaDestino.class,
            bo.aportaya.entregas.aplicacion.CuentaDestinoConfirmada.class,
            CU18VerificarPorOperador.class,
            TitularDeLaBilletera.class
        })
class MiCuentaParaElRetiroPactoWebTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.CU18ListarCuentasPorVerificar porVerificar;

    @MockitoBean
    private ConsultarMiCuentaDeCobro miCuenta;

    private JsonNode respuesta() throws Exception {
        return json.readTree(
                mvc.perform(get("/cuentas-bancarias/mia").with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString());
    }

    private JsonNode ejemplo(int interaccion) throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        return json.readTree(Files.readString(
                        raiz.resolve("contratos/pactos/nucleo-financiero-entregas-cuenta-de-cobro.json")))
                .path("interacciones")
                .path(interaccion)
                .path("respuesta")
                .path("ejemplo");
    }

    @Test
    @DisplayName("pacto con nucleo-financiero · la cuenta verificada responde el ejemplo exacto, moneda incluida")
    void verificada() throws Exception {
        when(miCuenta.ver(anyString(), any()))
                .thenReturn(Optional.of(new MiCuenta(
                        UUID.fromString("c0000000-0000-4000-8000-0000000000aa"),
                        "****4321",
                        "Banco Sintetico",
                        "VERIFICADA",
                        "BOB",
                        OffsetDateTime.parse("2026-12-05T12:00:00Z"))));

        assertThat(respuesta()).isEqualTo(ejemplo(0));
    }

    @Test
    @DisplayName("pacto con nucleo-financiero · sin cuenta es 200 y la cuenta no viene")
    void sinCuenta() throws Exception {
        when(miCuenta.ver(anyString(), any())).thenReturn(Optional.empty());

        assertThat(respuesta().hasNonNull("cuenta")).isFalse();
        assertThat(ejemplo(1).hasNonNull("cuenta")).isFalse();
    }
}
