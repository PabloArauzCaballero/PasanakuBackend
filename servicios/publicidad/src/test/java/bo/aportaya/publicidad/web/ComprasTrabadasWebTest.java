package bo.aportaya.publicidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.aplicacion.CU110AltaDeAnunciante;
import bo.aportaya.publicidad.aplicacion.CU111CrearCampana;
import bo.aportaya.publicidad.aplicacion.CU112ModerarPieza;
import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio;
import bo.aportaya.publicidad.aplicacion.CU114LiquidarPublicidad;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado;
import bo.aportaya.publicidad.aplicacion.ConsultarComprasTrabadas;
import bo.aportaya.publicidad.aplicacion.ConsultarComprasTrabadas.Pagina;
import bo.aportaya.publicidad.aplicacion.ConsultarListadosDePublicidad;
import bo.aportaya.publicidad.dominio.CompraTrabada;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-139 · quien ve las compras trabadas, y que se le muestra. */
@PruebaWeb(PublicidadController.class)
class ComprasTrabadasWebTest {

    private static final UUID COMPRA = UUID.fromString("c0000000-0000-4000-8000-0000000000c1");

    private static final String RUTA = "/publicidad/compras/trabadas";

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
    private bo.aportaya.publicidad.aplicacion.PropiedadDeAnunciante propiedad;

    @MockitoBean
    private ConsultarListadosDePublicidad listados;

    @MockitoBean
    private CU138ConsultarCatalogoDeAliados catalogo;

    @MockitoBean
    private CU139ComprarAAliado cu139;

    @MockitoBean
    private ConsultarComprasTrabadas trabadas;

    @Test
    @DisplayName("200 con BILLETERA_VER_TERCEROS (Tesorería y Soporte): sin nada de quien compró ni el importe")
    void lista() throws Exception {
        var desde = OffsetDateTime.of(2026, 12, 25, 12, 0, 0, 0, ZoneOffset.UTC);
        when(trabadas.listar(any(), any(), any()))
                .thenReturn(new Pagina(
                        List.of(new CompraTrabada(
                                COMPRA,
                                UUID.randomUUID(),
                                "Comercio de prueba",
                                "PAGAR_AL_NEGOCIO",
                                desde,
                                4,
                                Optional.of("AP-CU13-11"),
                                Optional.of(desde.plusMinutes(1)),
                                true)),
                        Optional.of("mas")));
        for (String rol : List.of("TESORERIA", "SOPORTE")) {
            mvc.perform(get(RUTA).with(Sesiones.como(rol, "BILLETERA_VER_TERCEROS")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[0].compraId").value(COMPRA.toString()))
                    .andExpect(jsonPath("$.items[0].paso").value("PAGAR_AL_NEGOCIO"))
                    .andExpect(jsonPath("$.items[0].ultimoError").value("AP-CU13-11"))
                    .andExpect(jsonPath("$.items[0].length()").value(9))
                    .andExpect(jsonPath("$.proximoCursor").value("mas"));
        }
    }

    @Test
    @DisplayName("matriz negativa: sin sesión 401; quien compra, el negocio o publicidad, 403")
    void negativos() throws Exception {
        mvc.perform(get(RUTA)).andExpect(status().isUnauthorized());
        for (String[] quien : new String[][] {
            {"PARTICIPANTE", "BILLETERA_VER"}, {"ANUNCIANTE", "PORTAL_SOCIO"}, {"OPERADOR", "PUBLICIDAD_ANUNCIANTES"}
        }) {
            mvc.perform(get(RUTA).with(Sesiones.como(quien[0], quien[1]))).andExpect(status().isForbidden());
        }
        verifyNoInteractions(trabadas);
    }

    @Test
    @DisplayName("400: límite fuera de rango")
    void limite() throws Exception {
        mvc.perform(get(RUTA + "?limite=51").with(Sesiones.como("SOPORTE", "BILLETERA_VER_TERCEROS")))
                .andExpect(status().isBadRequest());
    }
}
