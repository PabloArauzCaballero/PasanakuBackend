package bo.aportaya.identidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante;
import bo.aportaya.identidad.aplicacion.CU134ExplicarMedida;
import bo.aportaya.identidad.aplicacion.CU134GestionarMedida;
import bo.aportaya.identidad.aplicacion.CU134LiberarEntrega;
import bo.aportaya.identidad.aplicacion.CU134ResolverApelacion;
import bo.aportaya.identidad.dominio.LoQueLeeLaPersona;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-134 · lo que ve la titular, y quien escribe y quien revisa lo que ella lee. */
@PruebaWeb(IdentidadController.class)
@MockitoBean(
        types = {
            bo.aportaya.identidad.aplicacion.ConsultarContactoEnGrupo.class,
            bo.aportaya.identidad.aplicacion.ProgresoDeTutoriales.class,
            bo.aportaya.identidad.aplicacion.CU134AvisarMedida.class,
            bo.aportaya.identidad.aplicacion.CU181PermitirAvisosComerciales.class
        })
class MiMedidaWebTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU134ConsultarParticipante consulta;

    @MockitoBean
    private CU134GestionarMedida medidas;

    @MockitoBean
    private CU134LiberarEntrega liberacion;

    @MockitoBean
    private CU134ExplicarMedida textos;

    @MockitoBean
    private CU134ResolverApelacion apelaciones;

    @Test
    @DisplayName(
            "mi medida: con la sesion restringida, 200 con los plazos y sin el motivo interno ni responsable; sin medida, todo vacio")
    void miMedida() throws Exception {
        var expediente = ParticipantesWebTest.vista("EN_DESCARGO").expediente().paraLaTitular(List.of());
        when(consulta.laMia(any()))
                .thenReturn(Optional.of(new CU134ConsultarParticipante.MiMedida(expediente, true, List.of())))
                .thenReturn(Optional.empty());

        mvc.perform(get("/identidad/medidas-cuenta/mia").with(Sesiones.restringida("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.hayMedida").value(true))
                .andExpect(jsonPath("$.expedienteId").value(expediente.id().toString()))
                .andExpect(jsonPath("$.descargoPresentado").value(true))
                .andExpect(jsonPath("$.causal").value(LoQueLeeLaPersona.SIN_CAUSAL))
                .andExpect(jsonPath("$.motivo").value(LoQueLeeLaPersona.NEUTRO))
                .andExpect(jsonPath("$.propuestaPor").doesNotExist());
        mvc.perform(get("/identidad/medidas-cuenta/mia").with(Sesiones.restringida("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hayMedida").value(false))
                .andExpect(jsonPath("$.expedienteId").isEmpty())
                .andExpect(jsonPath("$.causal").isEmpty())
                .andExpect(jsonPath("$.motivo").isEmpty())
                .andExpect(jsonPath("$.textos").isEmpty())
                .andExpect(jsonPath("$.estado").isEmpty());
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
    @DisplayName(
            "textos: escribe quien propone y revisa quien decide; cada uno recibe 403 en lo del otro y la persona en los dos")
    void textosCadaUnoLoSuyo() throws Exception {
        when(textos.escribir(eq(ParticipantesWebTest.EXPEDIENTE), any(), any()))
                .thenReturn(ParticipantesWebTest.vista("CAUTELAR"));
        when(textos.revisar(eq(ParticipantesWebTest.EXPEDIENTE), eq(true), any(), any()))
                .thenReturn(ParticipantesWebTest.vista("CAUTELAR"));
        String hechos = "{\"relacionConCumplimiento\":\"NINGUNA\",\"texto\":\"" + "a".repeat(60) + "\"}";
        String revision = "{\"aprobado\":true}";

        enviar("hechos", hechos, "FRAUD_ANALYST", "PARTICIPANTES_MEDIDA_PROPONER")
                .andExpect(status().isOk());
        enviar("hechos/revision", revision, "RESPONSABLE_SEGURIDAD", "PARTICIPANTES_MEDIDA_DECIDIR")
                .andExpect(status().isOk());
        enviar("hechos", hechos, "RESPONSABLE_SEGURIDAD", "PARTICIPANTES_MEDIDA_DECIDIR")
                .andExpect(status().isForbidden());
        enviar("hechos/revision", revision, "FRAUD_ANALYST", "PARTICIPANTES_MEDIDA_PROPONER")
                .andExpect(status().isForbidden());
        enviar("hechos", hechos, "PARTICIPANTE", "PARTICIPANTE").andExpect(status().isForbidden());
        enviar("hechos/revision", revision, "PARTICIPANTE", "PARTICIPANTE").andExpect(status().isForbidden());
        enviar(
                        "hechos",
                        "{\"relacionConCumplimiento\":\"NINGUNA\",\"texto\":\"corto\"}",
                        "FRAUD_ANALYST",
                        "PARTICIPANTES_MEDIDA_PROPONER")
                .andExpect(status().isBadRequest());
        mvc.perform(post("/identidad/medidas-cuenta/{id}/hechos", ParticipantesWebTest.EXPEDIENTE)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(hechos))
                .andExpect(status().isUnauthorized());
    }

    private org.springframework.test.web.servlet.ResultActions enviar(
            String ruta, String cuerpo, String rol, String permiso) throws Exception {
        return mvc.perform(post("/identidad/medidas-cuenta/" + ParticipantesWebTest.EXPEDIENTE + "/" + ruta)
                .with(Sesiones.como(rol, permiso))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }
}
