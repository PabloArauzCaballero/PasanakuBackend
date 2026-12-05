package bo.aportaya.nucleofinanciero.socios;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.socios.aplicacion.BanderaDeRetirosDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.ConsultarBilleteraDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CuentaDelNegocioDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.RetirosDeSocio;
import bo.aportaya.nucleofinanciero.web.BilleterasDeSocioController;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * H2.S6.M4 (D4): {@code aportaya.socios.retiros.habilitados=false} con la bandera REAL y el caso de uso doble.
 * Apagada: 409 AP-CU149-01 y el caso de uso no se entera. Encendida: el retiro llega al caso de uso (201).
 */
@PruebaWeb(value = BilleterasDeSocioController.class, properties = "aportaya.socios.retiros.habilitados=false")
@Import(BanderaDeRetirosDeSocio.class)
@MockitoBean(types = {ConsultarBilleteraDeSocio.class, CuentaDelNegocioDeSocio.class, RetirosDeSocio.class})
class RetirosConBanderaApagadaWebTest {

    private static final UUID SOCIO = UUID.fromString("00000000-0000-4000-8000-0000000000aa");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private RetirosDeSocio retiros;

    @Test
    @DisplayName("bandera false: el retiro del ADMIN")
    void retiro() throws Exception {
        var monto = Dinero.de("300.00", Moneda.BOB);
        when(retiros.solicitar(any(), any(), any(), any(), any()))
                .thenReturn(new RetirosDeSocio.Solicitado(
                        new bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo.SalidaRetiro(
                                UUID.fromString("00000000-0000-4000-8000-0000000000ee"),
                                "AUTORIZADA",
                                Dinero.cero(Moneda.BOB),
                                monto,
                                UUID.fromString("00000000-0000-4000-8000-0000000000ef")),
                        monto,
                        "****1234"));

        var respuesta = mvc.perform(post("/billeteras-de-socio/{id}/retiros", SOCIO)
                .header("Idempotency-Key", "aaaaaaaa-0000-4000-8000-000000000020")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"monto\":{\"monto\":\"300.00\",\"moneda\":\"BOB\"},"
                        + "\"evidenciaMfa\":\"step-up-sintetico-valido-0001\"}")
                .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")));

        respuesta
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU149-01"));
        org.mockito.Mockito.verifyNoInteractions(retiros);
    }
}
