package bo.aportaya.nucleofinanciero;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.CU10RecargarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarMisRetiros;
import bo.aportaya.nucleofinanciero.aplicacion.DesembolsoDePrueba;
import bo.aportaya.nucleofinanciero.aplicacion.InteresEnLaBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.OrdenesPorSimular;
import bo.aportaya.nucleofinanciero.aplicacion.PagoDeRecargaDePrueba;
import bo.aportaya.nucleofinanciero.aplicacion.QrDeLaRecarga;
import bo.aportaya.nucleofinanciero.aplicacion.QrDeNegocioDePrueba;
import bo.aportaya.nucleofinanciero.aplicacion.RecargasConProveedor;
import bo.aportaya.nucleofinanciero.aplicacion.RetiroDeUnNegocio;
import bo.aportaya.nucleofinanciero.aplicacion.RetirosConProveedor;
import bo.aportaya.nucleofinanciero.aplicacion.SimulacionDeOperacion;
import bo.aportaya.nucleofinanciero.infraestructura.DesembolsosProveedorLocal;
import bo.aportaya.nucleofinanciero.infraestructura.RecargasProveedorLocal;
import bo.aportaya.nucleofinanciero.web.PagosDePruebaController;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * En {@code production}: los casos de uso son los reales y los proveedores de prueba estan a la vista de Spring, que no los
 * crea en ese perfil ni con los dos interruptores puestos. Lo que se comprueba es lo que ve quien pega la direccion con todos los permisos.
 */
@PruebaWeb(PagosDePruebaController.class)
@ActiveProfiles("production")
@TestPropertySource(properties = {"aportaya.recarga.qr.modo=prueba", "aportaya.retiro.desembolso.modo=prueba"})
@Import({
    SimulacionDeOperacion.class,
    PagoDeRecargaDePrueba.class,
    DesembolsoDePrueba.class,
    RecargasProveedorLocal.class,
    DesembolsosProveedorLocal.class
})
class SimulacionDeOperacionEnProduccionWebTest {

    private static final UUID ORDEN = UUID.fromString("eeeeeeee-0000-4000-8000-000000000011");
    private static final String[] TODOS = {"RECARGA_ACREDITAR", "ENTREGA_EJECUTAR", "ADMIN_PLATAFORMA"};

    @Autowired
    private MockMvc mvc;

    @Autowired
    private SimulacionDeOperacion simulacion;

    @MockitoBean
    private OrdenesPorSimular ordenes;

    @MockitoBean
    private InteresEnLaBilletera interes;

    @MockitoBean
    private QrDeNegocioDePrueba negocio;

    @MockitoBean
    private RecargasConProveedor recargas;

    @MockitoBean
    private CU10RecargarSaldo solicitudes;

    @MockitoBean
    private QrDeLaRecarga qrs;

    @MockitoBean
    private ConsultarMisRetiros misRetiros;

    @MockitoBean
    private RetiroDeUnNegocio retirosDeNegocio;

    @MockitoBean
    private RetirosConProveedor retiros;

    @Test
    @DisplayName("en production las cinco operaciones son 404 como una ruta inexistente, con todos los permisos")
    void noExisten() throws Exception {
        for (var pedido : List.of(
                get("/pagos-de-prueba/operacion/recargas"),
                get("/pagos-de-prueba/operacion/retiros"),
                post("/pagos-de-prueba/operacion/recargas/{ordenId}/pago", ORDEN),
                post("/pagos-de-prueba/operacion/recargas/{ordenId}/rechazo", ORDEN),
                post("/pagos-de-prueba/operacion/retiros/{ordenId}/desembolso", ORDEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resultado\":\"PAGADO\"}"))) {
            mvc.perform(pedido.header("Idempotency-Key", UUID.randomUUID())
                            .with(Sesiones.como("ADMIN_PLATAFORMA", TODOS)))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.codigo").value("AP-VAL-05"));
        }
        verify(ordenes, never()).listar(any(), anyInt(), any(), any(), any(), any());
        verify(ordenes, never()).tomar(any(), any(), any(), any(), any());
        verify(recargas, never()).confirmar(any(), any());
        verify(retiros, never()).despachar(any(), any());
    }

    @Test
    @DisplayName("en production no hay nada que simular: es lo que le contesta al menu")
    void nadaQueSimular() {
        org.assertj.core.api.Assertions.assertThat(simulacion.simulaRecargas()).isFalse();
        org.assertj.core.api.Assertions.assertThat(simulacion.simulaRetiros()).isFalse();
    }
}
