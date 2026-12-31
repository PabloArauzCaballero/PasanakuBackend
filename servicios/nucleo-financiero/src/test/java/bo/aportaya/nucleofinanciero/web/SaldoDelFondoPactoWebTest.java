package bo.aportaya.nucleofinanciero.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDelPeriodo;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarSaldoDelFondo;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * La mitad PRODUCTORA del pacto {@code contratos/pactos/garantia-nucleo-financiero-saldo-del-fondo.json}: el controlador
 * REAL, con la lectura doblada, responde exactamente el ejemplo. La consumidora es {@code SaldoDelFondoPorHttpTest} de
 * garantia; la suma contra PostgreSQL real, {@code CU24RecuperacionEnBilleteraTest}.
 */
@PruebaWeb(ContabilidadController.class)
@MockitoBean(
        types = {
            bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado.class,
            bo.aportaya.nucleofinanciero.aplicacion.ConsultarTesoreria.class,
            bo.aportaya.nucleofinanciero.aplicacion.CierreDiarioDesdeContabilidad.class
        })
class SaldoDelFondoPactoWebTest {

    private static final String PACTO = "contratos/pactos/garantia-nucleo-financiero-saldo-del-fondo.json";
    private static final UUID GRUPO = UUID.fromString("f3100000-0000-4000-8000-000000000001");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @MockitoBean
    private ConsultarSaldoDelFondo fondo;

    @MockitoBean
    private ConsultarLibroDelPeriodo libro;

    private JsonNode respuestaDelPacto() throws Exception {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return json.readTree(Files.readString(p.resolve(PACTO), StandardCharsets.UTF_8))
                .at("/interacciones/0/respuesta/ejemplo");
    }

    @Test
    @DisplayName("pacto · correcto: el mayor responde exactamente el ejemplo")
    void conSaldo() throws Exception {
        when(fondo.de(eq(GRUPO), eq(Moneda.BOB), any())).thenReturn(Dinero.de("250.00", Moneda.BOB));

        String cuerpo = mvc.perform(get("/contabilidad/grupos/{grupoId}/saldo-del-fondo", GRUPO)
                        .param("moneda", "BOB")
                        .with(Sesiones.como("SERVICIO_GARANTIA")))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(json.readTree(cuerpo)).isEqualTo(respuestaDelPacto());
    }

    @Test
    @DisplayName("pacto · invalido: otra identidad 403 y sin token 401, sin leer el mayor")
    void objetoAjeno() throws Exception {
        for (String rol : new String[] {"PARTICIPANTE", "SERVICIO_APORTES", "SERVICIO_ERP"}) {
            mvc.perform(get("/contabilidad/grupos/{grupoId}/saldo-del-fondo", GRUPO)
                            .param("moneda", "BOB")
                            .with(Sesiones.como(rol)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get("/contabilidad/grupos/{grupoId}/saldo-del-fondo", GRUPO).param("moneda", "BOB"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(fondo);
    }
}
