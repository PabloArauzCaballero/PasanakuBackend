package bo.aportaya.garantia.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.garantia.aplicacion.AdministradorDelGrupo;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante;
import bo.aportaya.garantia.aplicacion.CU67DisolverConCifrasDeSusDuenos;
import bo.aportaya.garantia.aplicacion.CU67DisolverGrupo;
import bo.aportaya.garantia.aplicacion.ReclamosEnCurso;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Las partidas a aclarar: cada operación con su permiso, y apagada mientras el Modelo A no se encienda. */
@PruebaWeb(GarantiaController.class)
class PartidasAAclararWebTest {

    private static final String LISTA = "/garantia/partidas-a-aclarar";
    private static final String PROPUESTA =
            "/garantia/partidas-a-aclarar/b5000000-0000-4000-8000-000000000034/propuesta";
    private static final String AUTORIZACION =
            "/garantia/partidas-a-aclarar/b5000000-0000-4000-8000-000000000034/autorizacion";
    private static final String MOTIVO = "{\"motivo\":\"pago de mas\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AdministradorDelGrupo administradorDelGrupo;

    @MockitoBean
    private CU66ReemplazarParticipante cu66;

    @MockitoBean
    private CU67DisolverGrupo cu67;

    @MockitoBean
    private CU67DisolverConCifrasDeSusDuenos cu67ConCifras;

    @MockitoBean
    private ReclamosEnCurso reclamosEnCurso;

    @Test
    @DisplayName("rechaza sin sesion y cada firma con el permiso de la otra o el del organizador")
    void cadaFirmaConSuPermiso() throws Exception {
        mvc.perform(get(LISTA)).andExpect(status().isUnauthorized());
        mvc.perform(post(PROPUESTA)).andExpect(status().isUnauthorized());
        mvc.perform(post(AUTORIZACION)).andExpect(status().isUnauthorized());
        for (String permiso : new String[] {"GRUPO_ADMINISTRAR", "REPARTO_RECARGOS_AUTORIZAR"}) {
            mvc.perform(con(PROPUESTA, permiso)).andExpect(status().isForbidden());
        }
        for (String permiso : new String[] {"GRUPO_ADMINISTRAR", "REPARTO_RECARGOS_PREPARAR"}) {
            mvc.perform(con(AUTORIZACION, permiso)).andExpect(status().isForbidden());
        }
    }

    @Test
    @DisplayName(
            "la lista: 401 sin sesion, 403 sin ninguno de los dos permisos, y pasa la guardia con cualquiera de ellos")
    void listaConCualquieraDeLosDos() throws Exception {
        mvc.perform(get(LISTA)).andExpect(status().isUnauthorized());
        mvc.perform(get(LISTA).with(Sesiones.como("BACKOFFICE", "GRUPO_ADMINISTRAR")))
                .andExpect(status().isForbidden());
        for (String permiso : new String[] {"REPARTO_RECARGOS_PREPARAR", "REPARTO_RECARGOS_AUTORIZAR"}) {
            // Pasa la guardia y llega a la regla: apagada.
            mvc.perform(get(LISTA).with(Sesiones.como("BACKOFFICE", permiso)))
                    .andExpect(status().isUnprocessableEntity());
        }
    }

    @Test
    @DisplayName("rechaza por apagada: con el interruptor sin encender, ni con permiso se propone ni se autoriza")
    void apagada() throws Exception {
        mvc.perform(con(PROPUESTA, "REPARTO_RECARGOS_PREPARAR")).andExpect(status().isUnprocessableEntity());
        mvc.perform(con(AUTORIZACION, "REPARTO_RECARGOS_AUTORIZAR")).andExpect(status().isUnprocessableEntity());
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder con(
            String ruta, String permiso) {
        return post(ruta)
                .with(Sesiones.como("BACKOFFICE", permiso))
                .contentType(MediaType.APPLICATION_JSON)
                .content(MOTIVO);
    }
}
