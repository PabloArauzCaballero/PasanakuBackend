package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.SesionDeCargo;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.socios.aplicacion.DocumentosDelExpediente;
import bo.aportaya.publicidad.socios.aplicacion.ExpedientesDeSocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.MotivoDeApertura;
import bo.aportaya.publicidad.web.SociosController;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Condicion 116 · con los permisos que la siembra le da a cada cargo: quien abre el poder o un documento suelto. */
@PruebaWeb(SociosController.class)
class QuienAbreLosReservadosWebTest {

    private static final UUID SOCIO = DocumentoDeSocioWebTest.SOCIO;
    private static final UUID DOC = DocumentoDeSocioWebTest.DOC;
    private static final String MOTIVO = "Comparar la cedula";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private DocumentosDelExpediente documentos;

    @MockitoBean
    private ExpedientesDeSocio expedientes;

    @Test
    @DisplayName("ninguno de los cargos que cargan el expediente puede abrir los reservados")
    void nadieHaceLasDosCosas() {
        assertThat(SesionDeCargo.cargosCon("DOCUMENTO_IDENTIDAD_VER"))
                .isEqualTo(Set.of(
                        "OFICIAL_CUMPLIMIENTO", "ANALISTA_CUMPLIMIENTO", "COMPLIANCE_MANAGER", "COMPLIANCE_ANALYST"))
                .doesNotContainAnyElementsOf(SesionDeCargo.cargosCon("PUBLICIDAD_ANUNCIANTES"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {"OFICIAL_CUMPLIMIENTO", "ANALISTA_CUMPLIMIENTO", "COMPLIANCE_MANAGER", "COMPLIANCE_ANALYST"})
    @DisplayName("Cumplimiento lo abre con motivo, como adjunto y sin cache; sin motivo 400; el de otro negocio 404")
    void cumplimientoAbre(String cargo) throws Exception {
        when(documentos.abrirReservado(eq(SOCIO), eq(DOC), eq(new MotivoDeApertura(MOTIVO)), anyString(), any()))
                .thenReturn(new DocumentosDelExpediente.Contenido(BaseDeSocios.pdf(), "application/pdf"));
        mvc.perform(apertura(SOCIO, "{\"motivo\":\"" + MOTIVO + "\"}").with(SesionDeCargo.de(cargo)))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(BaseDeSocios.pdf()));
        for (String sinMotivo : List.of(
                "{}", "{\"motivo\":\"corto\"}", "{\"motivo\":\"          \"}", "{\"motivo\":\".          .\"}")) {
            mvc.perform(apertura(SOCIO, sinMotivo).with(SesionDeCargo.de(cargo)))
                    .andExpect(status().isBadRequest());
        }
        UUID ajeno = UUID.randomUUID();
        when(documentos.abrirReservado(eq(ajeno), eq(DOC), any(MotivoDeApertura.class), anyString(), any()))
                .thenThrow(ErrorDeSocio.noEncontrado());
        mvc.perform(apertura(ajeno, "{\"motivo\":\"" + MOTIVO + "\"}").with(SesionDeCargo.de(cargo)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("rechaza a todo cargo que no es de Cumplimiento, al portal del negocio y a quien no tiene sesion")
    void losDemasNo() throws Exception {
        String cuerpo = "{\"motivo\":\"" + MOTIVO + "\"}";
        var cargos = new java.util.HashSet<>(SesionDeCargo.cargosCon("PUBLICIDAD_ANUNCIANTES"));
        assertThat(cargos).isNotEmpty();
        cargos.addAll(List.of("ADMIN_PLATAFORMA", "SUPER_ADMIN"));
        for (String cargo : cargos) {
            mvc.perform(apertura(SOCIO, cuerpo).with(SesionDeCargo.de(cargo))).andExpect(status().isForbidden());
        }
        mvc.perform(apertura(SOCIO, cuerpo).with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isForbidden());
        mvc.perform(apertura(SOCIO, cuerpo)).andExpect(status().isUnauthorized());
        verifyNoInteractions(documentos);
    }

    @Test
    @DisplayName("abrir la ficha deja en el rastro el permiso con el que se entro, no siempre el mismo")
    void elPermisoDelRastro() throws Exception {
        String publicidad =
                SesionDeCargo.cargosCon("PUBLICIDAD_ANUNCIANTES").iterator().next();
        for (var caso : java.util.Map.of(
                        "ANALISTA_CUMPLIMIENTO", "DOCUMENTO_IDENTIDAD_VER", publicidad, "PUBLICIDAD_ANUNCIANTES")
                .entrySet()) {
            reset(expedientes);
            when(expedientes.consultar(any(), anyString(), any(), anyString())).thenThrow(ErrorDeSocio.noEncontrado());
            mvc.perform(get("/socios/expedientes/" + SOCIO).with(SesionDeCargo.de(caso.getKey())))
                    .andExpect(status().isNotFound());
            verify(expedientes).consultar(eq(SOCIO), eq(caso.getValue()), any(), anyString());
        }
    }

    @Test
    @DisplayName("rechaza que Cumplimiento cargue o decida: ver el expediente no es administrarlo")
    void cumplimientoNoAdministra() throws Exception {
        String socio = "/socios/expedientes/" + SOCIO;
        for (var pedido : List.of(
                post(socio + "/decision").content("{\"decision\":\"APROBAR\",\"version\":1}"),
                post(socio + "/cribado"),
                get(socio + "/documentos/" + DOC + "/contenido"))) {
            mvc.perform(pedido.contentType(MediaType.APPLICATION_JSON)
                            .header("Idempotency-Key", UUID.randomUUID())
                            .with(SesionDeCargo.de("ANALISTA_CUMPLIMIENTO")))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(documentos);
    }

    private static MockHttpServletRequestBuilder apertura(UUID socio, String cuerpo) {
        return post("/socios/expedientes/{socioId}/documentos/{documentoId}/apertura", socio, DOC)
                .header("Idempotency-Key", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }
}
