package bo.aportaya.garantia.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.garantia.aplicacion.AdministradorDelGrupo;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante;
import bo.aportaya.garantia.aplicacion.CU67DisolverConCifrasDeSusDuenos;
import bo.aportaya.garantia.aplicacion.CU67DisolverGrupo;
import bo.aportaya.garantia.aplicacion.FirmasDelReparto;
import bo.aportaya.garantia.aplicacion.ReclamosEnCurso;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-29 · cada firma del reparto de recargos tiene su permiso. */
@PruebaWeb(GarantiaController.class)
class RepartoDeRecargosWebTest {

    private static final String BASE = "/garantia/fondos/b5000000-0000-4000-8000-000000000029/reparto-de-recargos";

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

    @MockitoBean
    private FirmasDelReparto firmas;

    @Test
    @DisplayName("rechaza las dos firmas sin sesion, y cada una con el permiso de la otra o el del organizador")
    void cadaFirmaConSuPermiso() throws Exception {
        mvc.perform(post(BASE)).andExpect(status().isUnauthorized());
        mvc.perform(post(BASE + "/autorizacion")).andExpect(status().isUnauthorized());
        for (String permiso : new String[] {"GRUPO_ADMINISTRAR", "FONDO_ADMINISTRAR", "REPARTO_RECARGOS_AUTORIZAR"}) {
            mvc.perform(post(BASE).with(Sesiones.como("BACKOFFICE", permiso))).andExpect(status().isForbidden());
        }
        for (String permiso : new String[] {"GRUPO_ADMINISTRAR", "FONDO_ADMINISTRAR", "REPARTO_RECARGOS_PREPARAR"}) {
            mvc.perform(post(BASE + "/autorizacion").with(Sesiones.como("BACKOFFICE", permiso)))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(firmas);
    }
}
