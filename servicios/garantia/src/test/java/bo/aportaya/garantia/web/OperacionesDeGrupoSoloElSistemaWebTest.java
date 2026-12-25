package bo.aportaya.garantia.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.garantia.aplicacion.AdministradorDelGrupo;
import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento;
import bo.aportaya.garantia.aplicacion.CU27RestringirDeudor;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente;
import bo.aportaya.garantia.aplicacion.DeclararConLaObligacionDeSuDueno;
import bo.aportaya.garantia.aplicacion.ReclamosEnCurso;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * F1.L2.M01 (SEG-002) · matriz de autorizacion negativa: declarar el incumplimiento y restringir al deudor son del
 * SISTEMA (identidad de servicio de garantia). El organizador, otro servicio, un participante y quien no trae token no
 * llegan al caso de uso.
 */
@PruebaWeb(IncumplimientosController.class)
class OperacionesDeGrupoSoloElSistemaWebTest {

    private static final UUID EXPEDIENTE = UUID.fromString("b2000000-0000-4000-8000-000000000001");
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
    private AdministradorDelGrupo administradorDelGrupo;

    @MockitoBean
    private DeclararConLaObligacionDeSuDueno declarador;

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
            "F1.L2.M01 · declarar, restringir y proponer reemplazo: ni el organizador ni otro servicio ni sin token; solo el sistema")
    void soloElSistemaDeclaraYRestringe() throws Exception {
        var ajenas = new org.springframework.test.web.servlet.request.RequestPostProcessor[] {
            Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR"),
            Sesiones.como("SERVICIO_TRANSPARENCIA", "SERVICIO_TRANSPARENCIA"),
            Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")
        };
        for (var sesionAjena : ajenas) {
            mvc.perform(post("/incumplimientos")
                            .with(sesionAjena)
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(declaracion()))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/incumplimientos/{id}/restriccion", EXPEDIENTE)
                            .with(sesionAjena)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"nivel\":\"NIVEL_1\",\"motivo\":\"mora firme\"}"))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post("/incumplimientos")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(declaracion()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(declarador);
        verifyNoInteractions(cu27);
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
