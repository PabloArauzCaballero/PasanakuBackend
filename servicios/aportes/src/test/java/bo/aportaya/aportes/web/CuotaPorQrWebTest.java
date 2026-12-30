package bo.aportaya.aportes.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.CU21OfrecerCuotaPorQr;
import bo.aportaya.aportes.aplicacion.ConsultarEstadoDelParticipante;
import bo.aportaya.aportes.aplicacion.ConsultarPrimeraCuota;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDelPeriodo;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDiario;
import bo.aportaya.aportes.aplicacion.GenerarObligacionesDelPeriodo;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** {@code emitirOrdenDeCobroDeCuota}: la matriz negativa de la ruta. El recorrido real lo prueba CU21CuotaPorQrTest. */
@PruebaWeb(AportesController.class)
class CuotaPorQrWebTest {

    private static final UUID OBLIGACION = UUID.fromString("c2100000-0000-4000-8000-000000000001");
    private static final UUID DUENO = UUID.fromString("c2100000-0000-4000-8000-000000000002");
    private static final UUID PERIODO = UUID.fromString("c2100000-0000-4000-8000-000000000003");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU21OfrecerCuotaPorQr porQr;

    @MockitoBean
    private CU21CobrarAporte cu21;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU21PagarConSaldo conSaldo;

    @MockitoBean
    private HechosDeGrupos grupos;

    @MockitoBean
    private ConsultarEstadoDelParticipante estados;

    @MockitoBean
    private ConsultarRecaudoDelPeriodo recaudos;

    @MockitoBean
    private GenerarObligacionesDelPeriodo calendario;

    @MockitoBean
    private ConsultarRecaudoDiario recaudosDiarios;

    @MockitoBean
    private ConsultarPrimeraCuota primeraCuota;

    private static MockHttpServletRequestBuilder pedido() {
        return post("/aportes/obligaciones/{id}/orden-de-cobro", OBLIGACION)
                .header("Idempotency-Key", "c2100000-0000-4000-8000-0000000000ff")
                .contentType(MediaType.APPLICATION_JSON);
    }

    private void nuncaSeEmitio() {
        verify(porQr, never()).ofrecer(anyString(), any(), anyBoolean(), any());
    }

    @Test
    @DisplayName("invalido · sin sesion 401")
    void sinSesion() throws Exception {
        mvc.perform(pedido()).andExpect(status().isUnauthorized());
        nuncaSeEmitio();
    }

    @Test
    @DisplayName("invalido · sin BILLETERA_OPERAR o con la sesion restringida 403")
    void sinPermiso() throws Exception {
        mvc.perform(pedido().with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isForbidden());
        mvc.perform(pedido().with(Sesiones.restringida("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isForbidden());
        nuncaSeEmitio();
    }

    @Test
    @DisplayName("invalido · la cuota ajena es AP-CU21-06 y no llega a emitir")
    void cuotaAjena() throws Exception {
        when(cu21.contextoDe(any(), any()))
                .thenReturn(Optional.of(new CU21CobrarAporte.ContextoDeObligacion(DUENO, PERIODO)));
        when(grupos.admisibilidad(DUENO, PERIODO))
                .thenReturn(Optional.of(new HechosDeGrupos.Admisibilidad(false, true)));

        mvc.perform(post("/aportes/obligaciones/{id}/orden-de-cobro", OBLIGACION)
                        .header("Idempotency-Key", "c2100000-0000-4000-8000-0000000000fe")
                        .contentType(MediaType.APPLICATION_JSON)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU21-06"));
        nuncaSeEmitio();
    }
}
