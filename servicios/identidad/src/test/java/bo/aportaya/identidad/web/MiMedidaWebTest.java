package bo.aportaya.identidad.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante;
import bo.aportaya.identidad.aplicacion.CU134GestionarMedida;
import bo.aportaya.identidad.aplicacion.CU134LiberarEntrega;
import bo.aportaya.identidad.dominio.RegistroDeMedida;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Contrato HTTP de la medida sobre la cuenta propia (CU-134). */
// Las rutas de CU-134 son parte de IdentidadApi: las sirve IdentidadController (ver RutasDeParticipantes).
@PruebaWeb(IdentidadController.class)
@MockitoBean(
        types = {
            bo.aportaya.identidad.aplicacion.ConsultarContactoEnGrupo.class,
            bo.aportaya.identidad.aplicacion.ProgresoDeTutoriales.class,
            bo.aportaya.identidad.aplicacion.CU134AvisarMedida.class,
            bo.aportaya.identidad.aplicacion.CU181PermitirAvisosComerciales.class,
            bo.aportaya.identidad.aplicacion.ComprobarPermisoVigente.class
        })
class MiMedidaWebTest {

    private static final UUID PARTICIPANTE = UUID.fromString("33333333-4444-4555-8666-777777777777");
    private static final UUID EXPEDIENTE = UUID.fromString("44444444-5555-4666-8777-888888888888");
    private static final OffsetDateTime AHORA = OffsetDateTime.parse("2026-11-25T10:00:00-04:00");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.AvisarASuperusuarios avisosASuperusuarios;

    @MockitoBean
    private CU134ConsultarParticipante consulta;

    @MockitoBean
    private CU134GestionarMedida medidas;

    @MockitoBean
    private CU134LiberarEntrega liberacion;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU134ExportarPadron padron;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU134ExplicarMedida textos;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU134ResolverApelacion apelaciones;

    @Test
    @DisplayName(
            "mi medida: con la sesion restringida, 200 con los plazos y sin motivo ni responsable; sin medida, un campo")
    void miMedida() throws Exception {
        var expediente = vista("EN_DESCARGO").expediente();
        when(consulta.laMia(any()))
                .thenReturn(Optional.of(new CU134ConsultarParticipante.MiMedida(expediente, true, List.of())))
                .thenReturn(Optional.empty());

        mvc.perform(get("/identidad/medidas-cuenta/mia").with(Sesiones.restringida("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.hayMedida").value(true))
                .andExpect(jsonPath("$.expedienteId").value(expediente.id().toString()))
                .andExpect(jsonPath("$.descargoPresentado").value(true))
                .andExpect(content().string(not(containsString("Accesos anomalos"))))
                .andExpect(jsonPath("$.propuestaPor").doesNotExist());
        mvc.perform(get("/identidad/medidas-cuenta/mia").with(Sesiones.restringida("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hayMedida").value(false))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    @DisplayName("mi medida: 401 sin sesion y 403 con un permiso de operador; no se consulta nada")
    void miMedidaSinPermiso() throws Exception {
        mvc.perform(get("/identidad/medidas-cuenta/mia")).andExpect(status().isUnauthorized());
        mvc.perform(get("/identidad/medidas-cuenta/mia").with(Sesiones.como("SOPORTE", "PARTICIPANTES_LEER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(consulta);
    }

    @Test
    @DisplayName("medida vigente: 200 con el booleano y sin la causal")
    void medidaVigente() throws Exception {
        when(consulta.medidaQueRetiene(eq(PARTICIPANTE), any())).thenReturn(Optional.of(EXPEDIENTE));

        mvc.perform(get("/identidad/participantes/{id}/medida-vigente", PARTICIPANTE)
                        .with(Sesiones.como("SERVICIO_ENTREGAS", "PARTICIPANTES_MEDIDA_VIGENTE_LEER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.retenerEntrega").value(true))
                .andExpect(jsonPath("$.causal").doesNotExist());
    }

    @Test
    @DisplayName("medida vigente: la credencial de entregas no abre la ficha ni el directorio (403)")
    void credencialDeEntregasNoLeeFichas() throws Exception {
        mvc.perform(post("/identidad/participantes/{id}/ficha", PARTICIPANTE)
                        .with(Sesiones.como("SERVICIO_ENTREGAS", "PARTICIPANTES_MEDIDA_VIGENTE_LEER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"justificacion\":\"Ticket SOP-0001 de prueba\"}"))
                .andExpect(status().isForbidden());
    }

    private static CU134GestionarMedida.Vista vista(String estado) {
        var e = new RegistroDeMedida.Expediente(
                EXPEDIENTE,
                PARTICIPANTE,
                UUID.randomUUID(),
                "CUENTA_COMPROMETIDA",
                "BLOQUEO_CAUTELAR",
                true,
                "Accesos anomalos",
                estado,
                "ACTIVO",
                UUID.randomUUID(),
                AHORA,
                null,
                null,
                null,
                null,
                null,
                null,
                AHORA.plusDays(90),
                AHORA.plusMonths(12),
                null,
                null);
        return new CU134GestionarMedida.Vista(
                e,
                List.of(new RegistroDeMedida.Hito(null, "CAUTELAR", null, AHORA)),
                Optional.empty(),
                "BLOQUEADO_SEGURIDAD",
                List.of());
    }
}
