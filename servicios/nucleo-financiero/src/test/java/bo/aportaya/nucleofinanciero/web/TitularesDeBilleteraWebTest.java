package bo.aportaya.nucleofinanciero.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarTitularesActivos;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarTitularesActivos.Pagina;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Lado productor del pacto {@code nucleo-financiero-notificaciones-titulares-activos} y su matriz negativa. */
@PruebaWeb(value = BilleteraController.class)
@org.springframework.context.annotation.Import(FondeoDeLaBilletera.class)
@MockitoBean(
        types = {
            bo.aportaya.nucleofinanciero.aplicacion.InteresEnLaBilletera.class,
            bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado.class,
            bo.aportaya.nucleofinanciero.aplicacion.RecargasConProveedor.class,
            bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetiro.class,
            bo.aportaya.nucleofinanciero.aplicacion.ConsultarRecarga.class,
            bo.aportaya.nucleofinanciero.aplicacion.BandejaDeRecargas.class
        })
// Las dependencias de BilleteraController, las mismas que declara InversionesWebTest.
@MockitoBean(
        types = {
            bo.aportaya.nucleofinanciero.aplicacion.ConsultarSaldo.class,
            bo.aportaya.nucleofinanciero.aplicacion.CU10RecargarSaldo.class,
            bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo.class,
            bo.aportaya.nucleofinanciero.aplicacion.ConsultarMovimientosBilletera.class,
            bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo.class,
            bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.class,
            bo.aportaya.nucleofinanciero.aplicacion.CU15EmitirExtracto.class,
            bo.aportaya.nucleofinanciero.aplicacion.CU17BloquearPorAutoridad.class,
            MovimientosDeLaBilletera.class,
            bo.aportaya.nucleofinanciero.dominio.puertos.CotizadorDeComision.class,
            bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor.class,
            bo.aportaya.nucleofinanciero.aplicacion.CotizarOperacion.class,
            bo.aportaya.nucleofinanciero.aplicacion.CuentaPropia.class,
            bo.aportaya.nucleofinanciero.aplicacion.OrdenesExistentes.class,
            QrDeLaBilletera.class
        })
class TitularesDeBilleteraWebTest {

    private static final String RUTA = "/billetera/titulares-activos";
    private static final UUID UNA = UUID.fromString("e3400000-0000-4000-8000-000000000001");
    private static final UUID OTRA = UUID.fromString("e3400000-0000-4000-8000-000000000002");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.nucleofinanciero.aplicacion.CU14RechazarReverso rechazarReverso;

    @MockitoBean
    private ConsultarTitularesActivos titulares;

    @Test
    @DisplayName("200: identificadores y, si quedan mas, la marca para pedirlas")
    void pagina() throws Exception {
        when(titulares.pagina(eq(Optional.empty()), eq(200), any()))
                .thenReturn(new Pagina(List.of(UNA, OTRA), Optional.of(OTRA)));

        mvc.perform(get(RUTA).with(Sesiones.como("SERVICIO_NOTIFICACIONES")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titulares[0]").value(UNA.toString()))
                .andExpect(jsonPath("$.titulares[1]").value(OTRA.toString()))
                .andExpect(jsonPath("$.siguiente").value(OTRA.toString()));
    }

    @Test
    @DisplayName("200: la ultima pagina no trae marca")
    void ultima() throws Exception {
        when(titulares.pagina(eq(Optional.of(OTRA)), eq(500), any()))
                .thenReturn(new Pagina(List.of(), Optional.empty()));

        mvc.perform(get(RUTA)
                        .param("despuesDe", OTRA.toString())
                        .param("limite", "500")
                        .with(Sesiones.como("SERVICIO_NOTIFICACIONES")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titulares").isEmpty())
                .andExpect(jsonPath("$.siguiente").doesNotExist());
    }

    @Test
    @DisplayName("403: el titular, un operador, otro servicio y una sesion sin permisos no leen; 401 sin token")
    void otrosNoLeen() throws Exception {
        for (var sesion : List.of(
                Sesiones.como("PARTICIPANTE", "BILLETERA_VER", "BILLETERA_OPERAR"),
                Sesiones.como("ADMIN_PLATAFORMA", "CATALOGO_EDITAR"),
                Sesiones.como("SERVICIO_CUMPLIMIENTO"),
                Sesiones.sinPermisos())) {
            mvc.perform(get(RUTA).with(sesion)).andExpect(status().isForbidden());
        }
        mvc.perform(get(RUTA)).andExpect(status().isUnauthorized());
        verifyNoInteractions(titulares);
    }

    @Test
    @DisplayName("400: un limite fuera de rango o una marca que no es un identificador")
    void entradaInvalida() throws Exception {
        var servicio = Sesiones.como("SERVICIO_NOTIFICACIONES");
        for (String limite : List.of("0", "501")) {
            mvc.perform(get(RUTA).param("limite", limite).with(servicio)).andExpect(status().isBadRequest());
        }
        mvc.perform(get(RUTA).param("despuesDe", "no-es-uuid").with(servicio)).andExpect(status().isBadRequest());
        verifyNoInteractions(titulares);
    }
}
