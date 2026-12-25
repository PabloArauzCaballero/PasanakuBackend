package bo.aportaya.nucleofinanciero.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.socios.aplicacion.CU148ConsultarBilleteraDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149CuentaDelNegocioDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149RetirarSaldoDelSocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * D-2: administrar publicidad ({@code PUBLICIDAD_ADMINISTRAR}) no lee, registra ni verifica la cuenta bancaria donde
 * cobra un socio, ni ve o retira su saldo.
 */
@PruebaWeb(value = BilleterasDeSocioController.class, properties = "aportaya.socios.retiros.habilitados=true")
@org.springframework.context.annotation.Import(
        bo.aportaya.nucleofinanciero.socios.aplicacion.BanderaDeRetirosDeSocio.class)
class AdministrarPublicidadNoTocaCuentasWebTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU148ConsultarBilleteraDeSocio billetera;

    @MockitoBean
    private CU149CuentaDelNegocioDeSocio cuenta;

    @MockitoBean
    private CU149RetirarSaldoDelSocio retiros;

    @ParameterizedTest(name = "{0} {1}: 403")
    @CsvSource({
        "GET, ''",
        "GET, /movimientos",
        "GET, /cuenta-bancaria",
        "PUT, /cuenta-bancaria",
        "POST, /cuenta-bancaria/verificacion",
        "GET, /retiros",
        "POST, /retiros"
    })
    void responde403(String metodo, String sufijo) throws Exception {
        mvc.perform(request(
                                HttpMethod.valueOf(metodo),
                                "/billeteras-de-socio/00000000-0000-4000-8000-0000000000dd" + sufijo)
                        .with(Sesiones.como("ADMIN_PLATAFORMA", "PUBLICIDAD_ADMINISTRAR"))
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(billetera, cuenta, retiros);
    }
}
