package bo.aportaya.nucleofinanciero.socios;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.socios.aplicacion.BanderaDeRetirosDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU148ConsultarBilleteraDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149CuentaDelNegocioDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149RetirarSaldoDelSocio;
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
 * H2.S6.M4 (D4): {@code aportaya.socios.retiros.habilitados=true} con la bandera REAL y el caso de uso doble.
 * Apagada: 409 AP-CU149-01 y el caso de uso no se entera. Encendida: el retiro llega al caso de uso (201).
 */
@PruebaWeb(value = BilleterasDeSocioController.class, properties = "aportaya.socios.retiros.habilitados=true")
@Import(BanderaDeRetirosDeSocio.class)
@MockitoBean(
        types = {
            CU148ConsultarBilleteraDeSocio.class,
            CU149CuentaDelNegocioDeSocio.class,
            CU149RetirarSaldoDelSocio.class
        })
class RetirosConBanderaEncendidaWebTest {

    private static final UUID SOCIO = UUID.fromString("00000000-0000-4000-8000-0000000000aa");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private CU149RetirarSaldoDelSocio retiros;

    @Test
    @DisplayName("bandera true: el retiro del ADMIN")
    void retiro() throws Exception {
        var monto = Dinero.de("300.00", Moneda.BOB);
        when(retiros.solicitar(any(), any(), any(), any(), anyBoolean(), any()))
                .thenReturn(new CU149RetirarSaldoDelSocio.Solicitado(
                        new bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo.SalidaRetiro(
                                UUID.fromString("00000000-0000-4000-8000-0000000000ee"),
                                "AUTORIZADA",
                                Dinero.cero(Moneda.BOB),
                                monto,
                                UUID.fromString("00000000-0000-4000-8000-0000000000ef")),
                        monto,
                        "****1234",
                        java.time.OffsetDateTime.parse("2026-12-05T10:15:30Z")));

        var respuesta = mvc.perform(post("/billeteras-de-socio/{id}/retiros", SOCIO)
                .header("Idempotency-Key", "aaaaaaaa-0000-4000-8000-000000000020")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"monto\":{\"monto\":\"300.00\",\"moneda\":\"BOB\"},"
                        + "\"evidenciaMfa\":\"step-up-sintetico-valido-0001\"}")
                .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")));

        respuesta.andExpect(status().isCreated()).andExpect(jsonPath("$.estado").value("AUTORIZADA"));
        org.mockito.Mockito.verify(retiros).solicitar(any(), any(), any(), any(), anyBoolean(), any());
    }
}
