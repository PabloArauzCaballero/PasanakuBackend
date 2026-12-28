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
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda.Categoria;
import bo.aportaya.publicidad.aplicacion.ConsultarListadosDePublicidad;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * {@code GET /publicidad/categorias} con la sesion de un usuario de socio (rol global ANUNCIANTE con PORTAL_SOCIO y SIN
 * PARTICIPANTE): es la lista del formulario «Nuevo producto» del portal. Hasta ahora la guardia pedia PARTICIPANTE y el
 * portal recibia 403, asi que un socio no podia crear productos. Es un catalogo interno codificado (R-PUB-09), sin
 * parametro de objeto ni dato de personas: por eso se abre por permiso de ruta y no hay 404 por objeto. El caso de uso
 * es un doble. Datos SINTETICOS.
 */
@PruebaWeb(PublicidadController.class)
class PortalCategoriasPermisoWebTest {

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
    bo.aportaya.publicidad.aplicacion.CU114CorregirFactura correccionDeFactura;

    @MockitoBean
    private bo.aportaya.publicidad.aplicacion.ConsultarLiquidacionesPendientes pendientes;

    @MockitoBean
    private bo.aportaya.publicidad.aplicacion.PropiedadDeAnunciante propiedad;

    @MockitoBean
    private ConsultarListadosDePublicidad listados;

    @MockitoBean
    private CU138ConsultarCatalogoDeAliados catalogo;

    @MockitoBean
    private CU140ExplorarLaTienda cu140;

    @Test
    @DisplayName(
            "Dado ANUNCIANTE con PORTAL_SOCIO (sin PARTICIPANTE) · Cuando pide las categorias · Entonces 200, no 403")
    void elUsuarioDeSocioLasVe() throws Exception {
        when(cu140.categorias(any()))
                .thenReturn(List.of(new Categoria("ALMACEN", "Almacén y abarrotes", 10, "almacen")));
        mvc.perform(get("/publicidad/categorias").with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].codigo").value("ALMACEN"));
    }

    @Test
    @DisplayName("Dado un participante · Cuando pide las categorias · Entonces sigue en 200")
    void elParticipanteSigueIgual() throws Exception {
        when(cu140.categorias(any())).thenReturn(List.of());
        mvc.perform(get("/publicidad/categorias").with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Matriz negativa · sin token 401")
    void sinTokenEs401() throws Exception {
        mvc.perform(get("/publicidad/categorias")).andExpect(status().isUnauthorized());
        verifyNoInteractions(cu140);
    }

    @Test
    @DisplayName("Matriz negativa · autenticado sin ningun rol util, y operador de publicidad: 403 y no se lee nada")
    void sinPermisoEs403() throws Exception {
        mvc.perform(get("/publicidad/categorias").with(Sesiones.sinPermisos())).andExpect(status().isForbidden());
        mvc.perform(get("/publicidad/categorias").with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu140);
    }
}
