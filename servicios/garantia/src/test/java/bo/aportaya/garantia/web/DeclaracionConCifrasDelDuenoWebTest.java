package bo.aportaya.garantia.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento;
import bo.aportaya.garantia.aplicacion.CU27RestringirDeudor;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente;
import bo.aportaya.garantia.aplicacion.ReclamosEnCurso;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * H3.S1.M1 (garantia 5.0.0) · declarar un incumplimiento: el monto y los dias de mora los afirma {@code aportes}, no el
 * cliente. Capa web: el cuerpo con las cifras del cliente es 400 y si el dueno no contesta es 503 AP-CU25-12.
 */
@PruebaWeb(IncumplimientosController.class)
class DeclaracionConCifrasDelDuenoWebTest {

    private static final String CLAVE = "b2000000-0000-4000-8000-0000000000ff";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.garantia.aplicacion.AvisarDeNuevo avisarDeNuevo;

    @MockitoBean
    private bo.aportaya.garantia.aplicacion.ConsultarMisExpedientes misExpedientes;

    @MockitoBean
    private CU25DeclararIncumplimiento cu25;

    @MockitoBean
    private bo.aportaya.garantia.aplicacion.AdministradorDelGrupo administradorDelGrupo;

    @MockitoBean
    private bo.aportaya.garantia.aplicacion.DeclararConLaObligacionDeSuDueno declarador;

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

    @Nested
    @DisplayName("Declarar con las cifras del dueno")
    class Declarar {

        @Test
        @DisplayName(
                "rechaza (invalido) · H3.S1.M1 / 5.0.0: el monto y los dias de mora ya no los manda el cliente: 400, nada corre")
        void montoYDiasDelClienteYaNoSeAceptan() throws Exception {
            mvc.perform(
                            post("/incumplimientos")
                                    .with(Sesiones.como("SERVICIO_GARANTIA", "SERVICIO_GARANTIA"))
                                    .header("Idempotency-Key", CLAVE)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            declaracion()
                                                    .replace(
                                                            "\"afectoALaEntrega\":true,",
                                                            "\"montoInvolucrado\":{\"monto\":\"350.00\",\"moneda\":\"BOB\"},\"diasMora\":15,")))
                    .andExpect(status().isBadRequest());
            verifyNoInteractions(cu25);
            verifyNoInteractions(declarador);
        }

        @Test
        @DisplayName("rechaza (limite) · si aportes no contesta, 503 reintentable AP-CU25-12 y no se abre nada")
        void duenoCaido() throws Exception {
            when(declarador.declarar(any(), any()))
                    .thenThrow(new bo.aportaya.plataforma.dominio.ServicioNoDisponible(
                            bo.aportaya.plataforma.dominio.CodigoError.de(25, 12), "No pudimos leer el saldo.", 30));

            mvc.perform(post("/incumplimientos")
                            .with(Sesiones.como("SERVICIO_GARANTIA", "SERVICIO_GARANTIA"))
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(declaracion()))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.codigo").value("AP-CU25-12"));
            verifyNoInteractions(cu25);
        }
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
