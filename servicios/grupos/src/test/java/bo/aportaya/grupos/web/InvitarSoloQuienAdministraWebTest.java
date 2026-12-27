package bo.aportaya.grupos.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import bo.aportaya.grupos.dominio.InvitacionRegistrada;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** CU-69: invita y revoca quien administra ESE grupo, tambien con el rol PARTICIPANTE; nadie mas llega a otro servicio. */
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
class InvitarSoloQuienAdministraWebTest {

    private static final UUID GRUPO = UUID.fromString("c9000000-0000-4000-8000-000000000001");
    private static final UUID INVITACION = UUID.fromString("c9000000-0000-4000-8000-000000000002");
    private static final UUID TOKEN = UUID.fromString("c9000000-0000-4000-8000-000000000003");
    private static final String CLAVE = "c9000000-0000-4000-8000-0000000000ff";
    private static final String SECRETO = "cd".repeat(32);
    private static final String ENTRADA = "{\"telefonoInvitado\":\"+59171234567\",\"canal\":\"ENLACE\"}";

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

    private InvitacionRegistrada invitacion(UUID emisor, UUID grupo) {
        return new InvitacionRegistrada(
                "ENVIADA", (short) 1, grupo, OffsetDateTime.now().plusDays(1), TOKEN, emisor);
    }

    private ResultActions revocar(RequestPostProcessor sesion) throws Exception {
        return mvc.perform(post("/grupos/{g}/invitaciones/{i}/revocacion", GRUPO, INVITACION)
                .with(sesion));
    }

    private ResultActions invitarComo(RequestPostProcessor sesion) throws Exception {
        return mvc.perform(post("/grupos/{g}/invitaciones", GRUPO)
                .with(sesion)
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(ENTRADA));
    }

    @Test
    @DisplayName(
            "quien administra el grupo con el rol PARTICIPANTE invita, y las llamadas dicen que invita esa persona")
    void quienAdministraInvitaConElRolParticipante() throws Exception {
        when(afuera.contactoSuprimidoSiResponde(any(), any(), any())).thenReturn(Optional.of(true));
        when(afuera.tokenDeInvitacion(any(), any(), any(), any(), any()))
                .thenReturn(new HechosDeOtrosServicios.TokenInvitacion(
                        TOKEN, "a".repeat(64), OffsetDateTime.now().plusDays(1)));
        when(cu69.invitar(any(), any())).thenReturn(new CU69Invitar.Resultado(INVITACION, "Listo"));

        invitarComo(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")).andExpect(status().isCreated());

        verify(afuera).contactoSuprimidoSiResponde(any(), any(), eq(Sesiones.USUARIO));
        verify(afuera).tokenDeInvitacion(any(), any(), any(), any(), eq(Sesiones.USUARIO));
    }

    @Test
    @DisplayName("rechaza a quien no administra ESE grupo: ni al invitar ni al revocar se llama a otro servicio")
    void quienNoAdministraNoLlegaAOtroServicio() throws Exception {
        var noAdministra = new ErrorDeNegocio(CodigoError.de(69, 7), "No podes invitar a este grupo.");
        doThrow(noAdministra).when(cu69).comprobarEmisor(any(), any());
        doThrow(noAdministra).when(cu69).comprobarAdministrador(any(), any());
        when(cu69.consultar(any(), any())).thenReturn(invitacion(Sesiones.USUARIO, GRUPO));

        invitarComo(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU69-07"));
        revocar(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU69-07"));

        verifyNoInteractions(afuera);
        verify(cu69, never()).revocar(any(), any());
    }

    @Test
    @DisplayName("rechaza sin sesion: 401 al invitar y al revocar, sin llamar a nadie")
    void sinSesion() throws Exception {
        invitarComo(
                        org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .anonymous())
                .andExpect(status().isUnauthorized());
        revocar(anonymous()).andExpect(status().isUnauthorized());
        verifyNoInteractions(afuera, cu69);
    }
}
