package bo.aportaya.publicidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.aplicacion.CU110AltaDeAnunciante;
import bo.aportaya.publicidad.aplicacion.CU111CrearCampana;
import bo.aportaya.publicidad.aplicacion.CU112ModerarPieza;
import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio;
import bo.aportaya.publicidad.aplicacion.CU114LiquidarPublicidad;
import bo.aportaya.publicidad.aplicacion.PropiedadDeAnunciante;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * H1.S2.M3 (BFLA/BOLA): {@code verificarSocioComercial} pasa un socio de POSTULADO a ACTIVO, y solo lo hace
 * backoffice ({@code PUBLICIDAD_ANUNCIANTES}). Un usuario anunciante (otra persona, sin ese permiso) y el portal de
 * OTRO socio reciben 403 y el caso de uso no se entera; sin sesion, 401. El permiso lo decide el servidor, no la
 * interfaz (regla 95.6.1). Aqui el caso de uso esta doblado; el efecto sobre la fila lo prueba CU110Test.
 */
@PruebaWeb(PublicidadController.class)
class VerificarSocioComercialWebTest {

    private static final UUID SOCIO = UUID.fromString("5a000000-0000-4000-8000-0000000000c2");
    private static final String RUTA = "/publicidad/socios-comerciales/" + SOCIO + "/verificacion";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU110AltaDeAnunciante cu110;

    @MockitoBean
    private CU111CrearCampana cu111;

    @MockitoBean
    private CU112ModerarPieza cu112;

    @MockitoBean
    private CU113EntregarAnuncio cu113;

    @MockitoBean
    private CU114LiquidarPublicidad cu114;

    @MockitoBean
    private bo.aportaya.publicidad.aplicacion.ConsultarListadosDePublicidad listados;

    @MockitoBean
    private bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados catalogo;

    @MockitoBean
    private PropiedadDeAnunciante propiedad;

    @Test
    @DisplayName(
            "verificar: el usuario anunciante (otra persona, sin el permiso de backoffice) recibe 403 y no llega al "
                    + "caso de uso; sin sesion 401; el portal de otro socio 403")
    void verificarAjeno() throws Exception {
        mvc.perform(post(RUTA).header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isUnauthorized());
        mvc.perform(post(RUTA)
                        .header("Idempotency-Key", UUID.randomUUID())
                        .with(Sesiones.como("ANUNCIANTE", "PUBLICIDAD_CAMPANA_GESTIONAR")))
                .andExpect(status().isForbidden());
        mvc.perform(post(RUTA)
                        .header("Idempotency-Key", UUID.randomUUID())
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu110);
    }

    @Test
    @DisplayName("verificar: backoffice (correcto) llega al caso de uso con el socio de la ruta y responde 200")
    void verificarBackoffice() throws Exception {
        when(cu110.verificarSocio(any(), any())).thenReturn(true);
        mvc.perform(post(RUTA)
                        .header("Idempotency-Key", UUID.randomUUID())
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isOk());
        verify(cu110).verificarSocio(any(), any());
    }
}
