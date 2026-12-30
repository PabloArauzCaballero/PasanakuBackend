package bo.aportaya.cumplimiento.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.cumplimiento.aplicacion.ConsultarTableroDeCumplimiento;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

/** El indicador de pedidos de autoridades vencidos: solo la cantidad y solo para Cumplimiento. */
@PruebaWeb({UifController.class, CumplimientoController.class})
@Import(TableroDeCumplimientoWeb.class)
@MockitoBean(
        types = {
            OperacionesUifWeb.class,
            AccionesDeCumplimientoWeb.class,
            AfectadosPorIncidenteWeb.class,
            bo.aportaya.cumplimiento.aplicacion.CU02ElevarDiligencia.class,
            bo.aportaya.cumplimiento.aplicacion.CU02ConfirmarSegundaRevision.class,
            bo.aportaya.cumplimiento.aplicacion.CU03DeclararPep.class,
            bo.aportaya.cumplimiento.aplicacion.CU05AceptarContrato.class,
            bo.aportaya.cumplimiento.aplicacion.CU05ConsultarContratosVigentes.class,
            bo.aportaya.cumplimiento.aplicacion.CU54RegistrarRiesgoOperativo.class,
            bo.aportaya.cumplimiento.aplicacion.CU55GestionarIncidente.class,
            bo.aportaya.cumplimiento.aplicacion.ConsultarBandejasLft.class,
            bo.aportaya.cumplimiento.aplicacion.CU44InvestigarYReportar.class,
            bo.aportaya.cumplimiento.aplicacion.CU44DecidirComoRevisor.class
        })
class PedidosVencidosControllerWebTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarTableroDeCumplimiento tablero;

    @Test
    @DisplayName("200: Cumplimiento recibe solo la cantidad de pedidos vencidos")
    void vencidos() throws Exception {
        when(tablero.requerimientosVencidos(any())).thenReturn(3);

        mvc.perform(get("/uif/requerimientos/vencidos").with(Sesiones.como("REQUERIMIENTO_AUTORIDAD_VER")))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"cantidad\":3}", JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @DisplayName("403: nadie ajeno a Cumplimiento sabe de los vencidos, tampoco auditoria, y no se consulta nada")
    @ValueSource(
            strings = {
                "AUDITORIA_LEER",
                "CUMPLIMIENTO_REPORTAR",
                "REQUERIMIENTO_AUTORIDAD_GESTIONAR",
                "TABLERO_CUMPLIMIENTO_VER",
                "TABLERO_SISTEMAS_VER",
                "ADMIN_PLATAFORMA",
                "SYSTEMS_ADMIN"
            })
    void vencidosSinPermiso(String permiso) throws Exception {
        mvc.perform(get("/uif/requerimientos/vencidos").with(Sesiones.como(permiso)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(tablero);
    }
}
