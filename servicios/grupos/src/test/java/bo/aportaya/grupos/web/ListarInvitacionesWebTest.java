package bo.aportaya.grupos.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.grupos.aplicacion.CU20CrearGrupo;
import bo.aportaya.grupos.aplicacion.CU59CalcularPlazo;
import bo.aportaya.grupos.aplicacion.CU64TraspasarCupo;
import bo.aportaya.grupos.aplicacion.CU65Retirarse;
import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso;
import bo.aportaya.grupos.aplicacion.CU68Postular;
import bo.aportaya.grupos.aplicacion.CU69Enlace;
import bo.aportaya.grupos.aplicacion.CU69Invitar;
import bo.aportaya.grupos.aplicacion.CanjearInvitacion;
import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.dominio.InvitacionVigente;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** CU-69 · la lista de lo que se puede anular: quien administra, sin el celular completo y con tope. */
@PruebaWeb(
        value = GruposController.class,
        properties = {
            "aportaya.tarifas.codigo-tarifario=TAR-2026",
            "aportaya.grupo.afinidad-neutra=0.50",
            "aportaya.grupo.servicio-de-licencia=http://cumplimiento:8080",
            "aportaya.grupo.tope-de-reenvios-de-invitacion=3",
        })
@Import(InvitacionesWeb.class)
@MockitoBean(types = bo.aportaya.grupos.aplicacion.CU69EnlaceDeGrupo.class)
class ListarInvitacionesWebTest {

    private static final UUID GRUPO = UUID.fromString("c9000000-0000-4000-8000-000000000001");
    private static final UUID INVITACION = UUID.fromString("c9000000-0000-4000-8000-000000000002");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CanjearInvitacion canjearInvitacion;

    @MockitoBean
    private CU20CrearGrupo cu20;

    @MockitoBean
    private CU59CalcularPlazo cu59;

    @MockitoBean
    private CU64TraspasarCupo cu64;

    @MockitoBean
    private CU65Retirarse cu65;

    @MockitoBean
    private CU68Postular cu68;

    @MockitoBean
    private AdmisionDelGrupo admision;

    @MockitoBean
    private CU68AceptarIngreso cu68Decision;

    @MockitoBean
    private CU69Enlace enlaces;

    @MockitoBean
    private CU69Invitar cu69;

    @MockitoBean
    private Consultas consultas;

    @MockitoBean
    private HechosDeOtrosServicios afuera;

    @MockitoBean
    private RespuestasAOtrosServicios respuestas;

    @MockitoBean
    private IntegrantesDelGrupo integrantesDelGrupo;

    @MockitoBean
    private GruposDeBackoffice gruposDeBackoffice;

    private org.springframework.test.web.servlet.ResultActions listar(RequestPostProcessor sesion, String limite)
            throws Exception {
        var pedido = get("/grupos/{g}/invitaciones", GRUPO).with(sesion);
        return mvc.perform(limite == null ? pedido : pedido.param("limite", limite));
    }

    @Test
    @DisplayName("correcto: quien administra ve la invitación con el celular enmascarado y sin enlace ni secreto")
    void correcto() throws Exception {
        var ahora = OffsetDateTime.parse("2026-12-01T12:00:00Z");
        when(cu69.pendientes(eq(GRUPO), eq(50), any()))
                .thenReturn(List.of(new InvitacionVigente(
                        INVITACION, "+59171234567", null, "ENLACE", ahora, ahora.plusDays(7))));

        listar(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"), null)
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.invitaciones[0].invitacionId").value(INVITACION.toString()))
                .andExpect(jsonPath("$.invitaciones[0].telefonoEnmascarado").value("********4567"))
                .andExpect(jsonPath("$.invitaciones[0].canal").value("ENLACE"))
                .andExpect(jsonPath("$.invitaciones[0].enlace").doesNotExist())
                .andExpect(jsonPath("$.invitaciones[0].token").doesNotExist())
                .andExpect(content()
                        .string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("71234567"))));
    }

    @Test
    @DisplayName("límite: sin invitaciones responde la lista vacía; un tope fuera de rango es 400")
    void limite() throws Exception {
        when(cu69.pendientes(eq(GRUPO), eq(100), any())).thenReturn(List.of());

        listar(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"), "100")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invitaciones").isEmpty());
        listar(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"), "101").andExpect(status().isBadRequest());
        listar(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"), "0").andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("inválido: sin sesión 401, sin permiso 403 y quien no administra ese grupo AP-CU69-07")
    void rechazados() throws Exception {
        mvc.perform(get("/grupos/{grupoId}/invitaciones", GRUPO).with(anonymous()))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/grupos/{grupoId}/invitaciones", GRUPO).with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu69);

        when(cu69.pendientes(eq(GRUPO), eq(50), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(69, 7), "No podes invitar a este grupo."));
        listar(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"), null)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU69-07"));
    }
}
