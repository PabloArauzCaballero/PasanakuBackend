package bo.aportaya.identidad.web;

import static bo.aportaya.identidad.web.ParticipantesWebTest.EXPEDIENTE;
import static bo.aportaya.identidad.web.ParticipantesWebTest.vista;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante;
import bo.aportaya.identidad.aplicacion.CU134GestionarMedida;
import bo.aportaya.identidad.aplicacion.CU134LiberarEntrega;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-134 · lo que ve de una medida quien atiende a la persona, y lo que ve quien analiza el caso. */
@PruebaWeb(IdentidadController.class)
@MockitoBean(
        types = {
            bo.aportaya.identidad.aplicacion.ConsultarContactoEnGrupo.class,
            bo.aportaya.identidad.aplicacion.ProgresoDeTutoriales.class,
            bo.aportaya.identidad.aplicacion.CU134AvisarMedida.class,
            bo.aportaya.identidad.aplicacion.CU181PermitirAvisosComerciales.class,
            bo.aportaya.identidad.aplicacion.ComprobarPermisoVigente.class
        })
class MedidaEnElMostradorWebTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU134GestionarMedida medidas;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.AvisarASuperusuarios avisosASuperusuarios;

    @MockitoBean
    private CU134ConsultarParticipante consulta;

    @MockitoBean
    private CU134LiberarEntrega liberacion;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU134ExportarPadron padron;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU134ExplicarMedida textos;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU134ResolverApelacion apelaciones;

    @Test
    @DisplayName("consultar expediente: el mostrador ve la medida sin lo que se escribio de la persona")
    void elMostradorNoVeElMotivo() throws Exception {
        when(medidas.consultar(eq(EXPEDIENTE), any(), any())).thenReturn(Optional.of(vista("EN_DESCARGO")));

        mvc.perform(get("/identidad/medidas-cuenta/{id}", EXPEDIENTE)
                        .with(Sesiones.como("PUNTO_RECLAMO", "PARTICIPANTES_LEER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.causal").value("CUENTA_COMPROMETIDA"))
                .andExpect(jsonPath("$.motivo").doesNotExist())
                .andExpect(jsonPath("$.fundamentoDecision").doesNotExist())
                .andExpect(jsonPath("$.lineaDeTiempo[0].estado").value("CAUTELAR"))
                .andExpect(jsonPath("$.lineaDeTiempo[0].motivo").doesNotExist());

        mvc.perform(get("/identidad/medidas-cuenta/{id}", EXPEDIENTE)
                        .with(Sesiones.como(
                                "ANALISTA_CUMPLIMIENTO", "PARTICIPANTES_LEER", "PARTICIPANTES_MEDIDA_MOTIVO_LEER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.motivo").value("Accesos anomalos"));
    }
}
