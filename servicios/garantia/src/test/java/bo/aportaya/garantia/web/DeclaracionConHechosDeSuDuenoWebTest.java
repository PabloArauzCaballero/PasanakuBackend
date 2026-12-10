package bo.aportaya.garantia.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararConLosHechosDeSuDueno;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento;
import bo.aportaya.garantia.aplicacion.CU27RestringirDeudor;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente;
import bo.aportaya.garantia.aplicacion.ReclamosEnCurso;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * H1.S2.M2 (supuesto a confirmar con Pablo) · declarar un incumplimiento ya no recibe el monto ni los dias de mora del
 * cliente (contrato 5.0.0): el pedido llega al caso de uso SIN esos datos y los lee de {@code aportes}. Un cuerpo que
 * todavia los trae es 400 y no llega a ningun caso de uso. El resto del debido proceso: {@code IncumplimientosControllerWebTest}.
 */
@PruebaWeb(IncumplimientosController.class)
class DeclaracionConHechosDeSuDuenoWebTest {

    private static final UUID EXPEDIENTE = UUID.fromString("b2000000-0000-4000-8000-000000000001");
    private static final UUID OBLIGACION = UUID.fromString("b2000000-0000-4000-8000-00000000000f");
    private static final String CLAVE = "b2000000-0000-4000-8000-0000000000ff";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU25DeclararIncumplimiento cu25;

    @MockitoBean
    private CU25DeclararConLosHechosDeSuDueno declaracion;

    @MockitoBean
    private ApelacionDelDescargo apelacionDelDescargo;

    @MockitoBean
    private CU27RestringirDeudor cu27;

    @MockitoBean
    private CU66ReemplazarParticipante cu66;

    @MockitoBean
    private ReclamosEnCurso reclamosEnCurso;

    @MockitoBean
    private ConsultarExpediente consultarExpediente;

    @Test
    @DisplayName(
            "400: un cuerpo que todavia trae el monto o los dias de mora (retirados en 5.0.0) no llega al caso de uso")
    void elMontoYLosDiasYaNoSeMandan() throws Exception {
        for (String campo :
                new String[] {"\"montoInvolucrado\":{\"monto\":\"350.00\",\"moneda\":\"BOB\"}", "\"diasMora\":15"}) {
            mvc.perform(post("/incumplimientos")
                            .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR"))
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(declaracion()
                                    .replace("{\"codigoExpediente\"", "{" + campo + ",\"codigoExpediente\"")))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(cu25);
        verifyNoInteractions(declaracion);
    }

    @Test
    @DisplayName("el pedido llega al caso de uso SIN monto ni dias de mora; es el servidor quien los lee de aportes")
    void elPedidoNoLlevaMontoNiDias() throws Exception {
        when(declaracion.declarar(any(), any()))
                .thenReturn(new CU25DeclararIncumplimiento.SalidaDeclaracion(
                        EXPEDIENTE, "EXP-2026-000123", "ABIERTO", null, true));

        mvc.perform(post("/incumplimientos")
                        .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(declaracion()))
                .andExpect(status().isCreated());

        var pedido = ArgumentCaptor.forClass(CU25DeclararConLosHechosDeSuDueno.Pedido.class);
        verify(declaracion).declarar(pedido.capture(), any());
        assertThat(pedido.getValue().obligacionId()).isEqualTo(OBLIGACION);
        assertThat(pedido.getValue().tipo()).isEqualTo("APORTE_IMPAGO");
        verifyNoInteractions(cu25);
    }

    private static String declaracion() {
        return """
                {"codigoExpediente":"EXP-2026-000123",
                 "usuarioId":"b2000000-0000-4000-8000-00000000000a",
                 "participanteId":"b2000000-0000-4000-8000-00000000000b",
                 "grupoId":"b2000000-0000-4000-8000-00000000000c",
                 "periodoId":"b2000000-0000-4000-8000-00000000000d",
                 "cupoId":"b2000000-0000-4000-8000-00000000000e",
                 "obligacionId":"b2000000-0000-4000-8000-00000000000f",
                 "tipo":"APORTE_IMPAGO","severidad":"GRAVE","origenDeteccion":"AUTOMATICO_VENCIMIENTO",
                 "afectoALaEntrega":true,
                 "tipoDeEvidencia":"LOG_SISTEMA",
                 "descripcionDeLaEvidencia":"obligacion vencida sin pago",
                 "urlDeLaEvidencia":"https://aportaya.bo/ev/1",
                 "hashDeLaEvidencia":"%s"}
                """
                .formatted("ab".repeat(32));
    }
}
