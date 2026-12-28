package bo.aportaya.publicidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.aplicacion.CU110AltaDeAnunciante;
import bo.aportaya.publicidad.aplicacion.CU111CrearCampana;
import bo.aportaya.publicidad.aplicacion.CU112ModerarPieza;
import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio;
import bo.aportaya.publicidad.aplicacion.CU114LiquidarPublicidad;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados;
import bo.aportaya.publicidad.aplicacion.ConsultarListadosDePublicidad;
import bo.aportaya.publicidad.aplicacion.PropiedadDeAnunciante;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-112 · el contrato HTTP de la version leida: obligatoria al moderar, y 409 si la pieza cambio. */
@PruebaWeb(PublicidadController.class)
class ModeracionConVersionWebTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.publicidad.aplicacion.ConsultarLiquidacionesPendientes liquidacionesPendientes;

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
    bo.aportaya.publicidad.aplicacion.CU114CorregirFactura correccionDeFactura;

    @MockitoBean
    private PropiedadDeAnunciante propiedad;

    @MockitoBean
    private ConsultarListadosDePublicidad listados;

    @MockitoBean
    private CU138ConsultarCatalogoDeAliados catalogo;

    @Test
    @DisplayName("CU-112 · sin decir que version se leyo es 400; si la pieza cambio, 409 con su codigo")
    void versionLeida() throws Exception {
        when(cu112.moderar(any(), any())).thenThrow(new ConflictoDeEstado(CodigoError.de(112, 6), "Esa pieza cambio."));
        for (String[] caso : new String[][] {
            {"{\"decision\":\"APROBADA\"}", "400"},
            {"{\"decision\":\"APROBADA\",\"versionLeida\":\"abc\"}", "400"},
            {"{\"decision\":\"APROBADA\",\"versionLeida\":\"" + "a".repeat(64) + "\"}", "409"}
        }) {
            mvc.perform(post("/publicidad/piezas-creativas/{id}/revision", UUID.randomUUID())
                            .with(Sesiones.como("MODERADOR_CONTENIDO", "PUBLICIDAD_MODERAR"))
                            .header("Idempotency-Key", UUID.randomUUID())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(caso[0]))
                    .andExpect(status().is(Integer.parseInt(caso[1])));
        }
        verify(cu112).moderar(any(), any());
    }
}
