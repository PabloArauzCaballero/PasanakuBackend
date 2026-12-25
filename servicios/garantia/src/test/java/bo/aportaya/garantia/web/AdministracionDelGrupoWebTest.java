package bo.aportaya.garantia.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.garantia.aplicacion.AdministradorDelGrupo;
import bo.aportaya.garantia.aplicacion.AdministradorDelGrupo.NoEsDelGrupo;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante;
import bo.aportaya.garantia.aplicacion.CU67DisolverGrupo;
import bo.aportaya.garantia.aplicacion.ReclamosEnCurso;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * H1.S2.M3 (BOLA) · el reemplazo y la disolucion son de UN grupo. La capa web fija que el guardia corre ANTES del caso de
 * uso: el administrador de otro grupo recibe 404 (la misma respuesta que un recurso inexistente, D4), {@code grupos} sin
 * responder es 503 reintentable, y en ambos casos el caso de uso NUNCA se invoca. Que el guardia decida bien contra la base
 * lo prueba {@code CUAdministradorDelGrupoTest}.
 */
@PruebaWeb(GarantiaController.class)
class AdministracionDelGrupoWebTest {

    private static final UUID GRUPO = UUID.fromString("b4000000-0000-4000-8000-000000000001");
    private static final UUID DISOLUCION = UUID.fromString("b4000000-0000-4000-8000-000000000002");
    private static final UUID REEMPLAZO = UUID.fromString("b4000000-0000-4000-8000-000000000003");

    private static final String DISOLVER =
            """
            {"causal":"MORA_GENERALIZADA","motivo":"seis de diez cupos en mora por tres periodos"}""";

    /** El cuerpo de antes de 4.0.0: las cifras las mandaba el cliente. */
    private static final String DISOLVER_CON_CIFRAS_DEL_CLIENTE =
            """
            {"causal":"MORA_GENERALIZADA","motivo":"seis de diez cupos en mora por tres periodos",
             "totalAportado":{"monto":"12000.00","moneda":"BOB"},
             "totalEntregado":{"monto":"9000.00","moneda":"BOB"},
             "masaDisponible":{"monto":"3000.00","moneda":"BOB"},
             "posiciones":[]}""";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AdministradorDelGrupo administrador;

    @MockitoBean
    private CU66ReemplazarParticipante cu66;

    @MockitoBean
    private CU67DisolverGrupo cu67;

    @MockitoBean
    private bo.aportaya.garantia.aplicacion.CU67DisolverConCifrasDeSusDuenos cu67ConCifras;

    @MockitoBean
    private ReclamosEnCurso reclamosEnCurso;

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder como(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder pedido) {
        return pedido.with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")).contentType(MediaType.APPLICATION_JSON);
    }

    @Test
    @DisplayName(
            "404 al cerrar la disolucion de otro grupo: el mismo cuerpo que una inexistente, y el caso de uso no corre")
    void cerrarDisolucionAjena() throws Exception {
        doThrow(new NoEsDelGrupo(67)).when(administrador).exigirDeLaDisolucion(eq(DISOLUCION), any());

        mvc.perform(como(post("/garantia/disoluciones/{id}/cierre", DISOLUCION)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU67-05"));
        verifyNoInteractions(cu67);
    }

    @Test
    @DisplayName("404 al iniciar la disolucion de un grupo que no administra: el caso de uso no corre")
    void iniciarDisolucionAjena() throws Exception {
        doThrow(new NoEsDelGrupo(67)).when(administrador).exigirDelGrupo(eq(GRUPO), eq(67), any());

        mvc.perform(como(post("/garantia/grupos/{id}/disolucion", GRUPO)).content(DISOLVER))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU67-05"));
        verifyNoInteractions(cu67);
    }

    @Test
    @DisplayName(
            "quien organiza no aprueba un reemplazo (403) y ejecutar el de otro grupo es 404: el caso de uso no corre")
    void reemplazoAjeno() throws Exception {
        doThrow(new NoEsDelGrupo(66)).when(administrador).exigirDelReemplazo(eq(REEMPLAZO), any());

        // 6.0.0: quien organiza ya no aprueba, ni en su grupo ni en otro.
        mvc.perform(como(post("/garantia/reemplazos/{id}/aprobacion", REEMPLAZO)))
                .andExpect(status().isForbidden());
        mvc.perform(como(post("/garantia/reemplazos/{id}/ejecucion", REEMPLAZO)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU66-05"));
        verifyNoInteractions(cu66);
    }

    @Test
    @DisplayName(
            "503 reintentable si grupos no responde: no es un 404 que parezca definitivo, y el caso de uso no corre")
    void gruposNoResponde() throws Exception {
        doThrow(new ServicioNoDisponible(CodigoError.de(67, 6), "No pudimos confirmar quien administra el grupo.", 5))
                .when(administrador)
                .exigirDeLaDisolucion(eq(DISOLUCION), any());

        mvc.perform(como(post("/garantia/disoluciones/{id}/cierre", DISOLUCION)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.codigo").value("AP-CU67-06"));
        verifyNoInteractions(cu67);
    }

    @Test
    @DisplayName(
            "rechaza (invalido) · las cifras que manda el cliente ya no se aceptan: 400 y ningun caso de uso corre")
    void rechazaCifrasDelCliente() throws Exception {
        mvc.perform(como(post("/garantia/grupos/{id}/disolucion", GRUPO)).content(DISOLVER_CON_CIFRAS_DEL_CLIENTE))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu67);
        verifyNoInteractions(cu67ConCifras);
    }

    @Test
    @DisplayName("rechaza (limite) · si algun dueno de las cifras no contesta, 503 reintentable y nada se calcula")
    void rechazaDuenoCaido() throws Exception {
        when(cu67ConCifras.iniciar(eq(GRUPO), eq("MORA_GENERALIZADA"), any(), any()))
                .thenThrow(new bo.aportaya.plataforma.dominio.ServicioNoDisponible(
                        bo.aportaya.plataforma.dominio.CodigoError.de(67, 5), "No pudimos leer las cifras.", 30));

        mvc.perform(como(post("/garantia/grupos/{id}/disolucion", GRUPO)).content(DISOLVER))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("AP-CU67-05"));
        verifyNoInteractions(cu67);
    }
}
