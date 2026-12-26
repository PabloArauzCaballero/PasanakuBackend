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

/**
 * CU-69 · emisión y revocación de invitaciones a nivel HTTP: la matriz negativa de la ruta de
 * revocación y la compensación del enlace cuando la invitación no llega a existir.
 */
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
class GruposInvitacionesWebTest {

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

    private ResultActions invitar() throws Exception {
        return invitarComo(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR"));
    }

    private ResultActions invitarComo(RequestPostProcessor sesion) throws Exception {
        return mvc.perform(post("/grupos/{g}/invitaciones", GRUPO)
                .with(sesion)
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(ENTRADA));
    }

    @Test
    @DisplayName("204: el emisor revoca primero el enlace y despues la invitacion")
    void emisorRevoca() throws Exception {
        when(cu69.consultar(any(), any())).thenReturn(invitacion(Sesiones.USUARIO, GRUPO));
        when(afuera.revocarTokenDeInvitacion(eq(TOKEN), any())).thenReturn(true);

        revocar(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")).andExpect(status().isNoContent());

        verify(afuera).revocarTokenDeInvitacion(eq(TOKEN), any());
        verify(cu69).revocar(any(), any());
    }

    @Test
    @DisplayName("422: otra persona no revoca la invitacion ajena, y no se toca ni el enlace ni el estado")
    void otroUsuarioNoRevoca() throws Exception {
        when(cu69.consultar(any(), any())).thenReturn(invitacion(Sesiones.OTRO_USUARIO, GRUPO));

        revocar(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU69-05"));

        verify(afuera, never()).revocarTokenDeInvitacion(any(), any());
        verify(cu69, never()).revocar(any(), any());
    }

    @Test
    @DisplayName("422: la invitacion de OTRO grupo no se revoca por la ruta de este")
    void otroGrupoNoRevoca() throws Exception {
        when(cu69.consultar(any(), any())).thenReturn(invitacion(Sesiones.USUARIO, UUID.randomUUID()));

        revocar(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")).andExpect(status().isUnprocessableEntity());

        verify(afuera, never()).revocarTokenDeInvitacion(any(), any());
        verify(cu69, never()).revocar(any(), any());
    }

    @Test
    @DisplayName("422: si identidad no confirma la revocacion del enlace, la invitacion NO se da por revocada")
    void sinConfirmacionDelEnlaceNoSeRevoca() throws Exception {
        when(cu69.consultar(any(), any())).thenReturn(invitacion(Sesiones.USUARIO, GRUPO));
        when(afuera.revocarTokenDeInvitacion(eq(TOKEN), any())).thenReturn(false);

        revocar(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")).andExpect(status().isUnprocessableEntity());

        verify(cu69, never()).revocar(any(), any());
    }

    @Test
    @DisplayName("422: la invitacion ajena (de OTRO grupo) no se canjea por la ruta de este, y el enlace NO se consume")
    void invitacionAjenaNoSeCanjea() throws Exception {
        when(cu69.consultar(any(), any())).thenReturn(invitacion(Sesiones.OTRO_USUARIO, UUID.randomUUID()));

        mvc.perform(post("/grupos/{g}/invitaciones/{i}/canje", GRUPO, INVITACION)
                        .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + SECRETO + "\",\"cuposSolicitados\":1}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU69-05"));

        verify(afuera, never()).consumirInvitacion(any(), any(), any(), any());
    }

    @Test
    @DisplayName("401 sin sesion y 403 para un rol ajeno al grupo: no llega al caso de uso")
    void sinSesionOSinPermiso() throws Exception {
        mvc.perform(post("/grupos/{g}/invitaciones/{i}/revocacion", GRUPO, INVITACION))
                .andExpect(status().isUnauthorized());
        revocar(Sesiones.como("SOPORTE", "SOPORTE")).andExpect(status().isForbidden());
        verify(cu69, never()).consultar(any(), any());
    }

    @Test
    @DisplayName("201: la invitacion devuelve el enlace una vez, sin cache")
    void invitacionDevuelveElEnlaceSinCache() throws Exception {
        when(afuera.contactoSuprimidoSiResponde(any(), any(), any())).thenReturn(Optional.of(false));
        when(afuera.usuarioDelTelefono(any())).thenReturn(Optional.empty());
        when(afuera.tokenDeInvitacion(any(), any(), any(), any(), any()))
                .thenReturn(new HechosDeOtrosServicios.TokenInvitacion(
                        TOKEN, SECRETO, OffsetDateTime.now().plusDays(1)));
        when(cu69.invitar(any(), any()))
                .thenReturn(
                        new CU69Invitar.Resultado(Optional.of(INVITACION), "Invitacion disponible para compartir."));

        invitar()
                .andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.token").value(SECRETO));
    }

    @Test
    @DisplayName(
            "503 AP-CU69-20 si notificaciones no contesta: no crea la invitacion, no emite el enlace y no dice que salio")
    void sinRespuestaDeNotificacionesLoDice() throws Exception {
        when(afuera.contactoSuprimidoSiResponde(any(), any(), any())).thenReturn(Optional.empty());

        invitar()
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "30"))
                .andExpect(jsonPath("$.codigo").value("AP-CU69-20"));
        verify(cu69, never()).invitar(any(), any());
        verify(afuera, never()).tokenDeInvitacion(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Si la invitacion no llega a existir (ya hay una vigente), el enlace recien emitido se revoca")
    void enlaceHuerfanoSeRevoca() throws Exception {
        when(afuera.contactoSuprimidoSiResponde(any(), any(), any())).thenReturn(Optional.of(false));
        when(afuera.usuarioDelTelefono(any())).thenReturn(Optional.empty());
        when(afuera.tokenDeInvitacion(any(), any(), any(), any(), any()))
                .thenReturn(new HechosDeOtrosServicios.TokenInvitacion(
                        TOKEN, SECRETO, OffsetDateTime.now().plusDays(1)));
        when(cu69.invitar(any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(69, 9), "Ya hay una invitacion vigente."));

        invitar()
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU69-09"));

        verify(afuera).revocarTokenDeInvitacion(eq(TOKEN), any());
    }

    @Test
    @DisplayName("Una clave que corresponde a OTRA invitacion (69-06) NO revoca el enlace: ese enlace tiene dueno")
    void claveDeOtraInvitacionNoRevocaElEnlaceAjeno() throws Exception {
        when(afuera.contactoSuprimidoSiResponde(any(), any(), any())).thenReturn(Optional.of(false));
        when(afuera.usuarioDelTelefono(any())).thenReturn(Optional.empty());
        when(afuera.tokenDeInvitacion(any(), any(), any(), any(), any()))
                .thenReturn(new HechosDeOtrosServicios.TokenInvitacion(
                        TOKEN, SECRETO, OffsetDateTime.now().plusDays(1)));
        when(cu69.invitar(any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(69, 6), "La clave corresponde a otra invitacion."));

        invitar().andExpect(status().isUnprocessableEntity());

        verify(afuera, never()).revocarTokenDeInvitacion(any(), any());
    }

    @Test
    @DisplayName(
            "quien administra el grupo con el rol PARTICIPANTE invita, y las llamadas dicen que invita esa persona")
    void quienAdministraInvitaConElRolParticipante() throws Exception {
        when(afuera.contactoSuprimidoSiResponde(any(), any(), any())).thenReturn(Optional.of(true));
        when(cu69.invitar(any(), any()))
                .thenReturn(new bo.aportaya.grupos.aplicacion.CU69Invitar.Resultado(Optional.empty(), "Listo"));

        invitarComo(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")).andExpect(status().isCreated());

        verify(afuera).contactoSuprimidoSiResponde(any(), any(), eq(Sesiones.USUARIO));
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
