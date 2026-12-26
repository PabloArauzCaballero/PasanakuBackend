package bo.aportaya.nucleofinanciero.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDelPeriodo;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Prueba de CONTRATO del lado productor de lo que {@code erp} le pide al libro (H4.S5.M1): la forma que lee
 * {@code LibroContablePorHttp} y la matriz negativa de autorizacion (403 para usuarios finales, otros servicios y
 * CONTABILIDAD humana; 401 sin token; el caso de uso no corre).
 */
@PruebaWeb(ContabilidadController.class)
@MockitoBean(
        types = {
            bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado.class,
            bo.aportaya.nucleofinanciero.aplicacion.ConsultarTesoreria.class,
            bo.aportaya.nucleofinanciero.aplicacion.CierreDiarioDesdeContabilidad.class
        })
class LibroContableWebTest {

    private static final UUID PERIODO = UUID.fromString("eeeeeeee-0000-4000-8000-000000000051");
    private static final UUID CUENTA = UUID.fromString("eeeeeeee-0000-4000-8000-000000000052");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarLibroDelPeriodo libro;

    @Test
    @DisplayName("200: SERVICIO_ERP recibe totales por moneda y saldos por cuenta como cadena con moneda")
    void saldos() throws Exception {
        when(libro.saldos(eq(PERIODO), any()))
                .thenReturn(new ConsultarLibroDelPeriodo.Saldos(
                        PERIODO,
                        List.of(new ConsultarLibroDelPeriodo.Total(
                                "BOB", new BigDecimal("1750.50"), new BigDecimal("1750.50"))),
                        List.of(new ConsultarLibroDelPeriodo.Saldo(
                                "1.1.01", "ACTIVO", "BOB", new BigDecimal("-20.00")))));

        mvc.perform(get("/contabilidad/periodos/{id}/saldos-del-libro", PERIODO).with(Sesiones.como("SERVICIO_ERP")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periodoId").value(PERIODO.toString()))
                .andExpect(jsonPath("$.totales[0].debe.monto").value("1750.50"))
                .andExpect(jsonPath("$.totales[0].haber.moneda").value("BOB"))
                .andExpect(jsonPath("$.saldos[0].codigo").value("1.1.01"))
                .andExpect(jsonPath("$.saldos[0].saldo.monto").value("-20.00"));
    }

    @Test
    @DisplayName("200: las cuentas de una plantilla con su marca de movimiento")
    void cuentas() throws Exception {
        when(libro.cuentas(any(), any()))
                .thenReturn(List.of(new ConsultarLibroDelPeriodo.Cuenta(CUENTA, "1.1.01", false)));

        mvc.perform(get("/contabilidad/cuentas-contables")
                        .param("ids", CUENTA.toString())
                        .with(Sesiones.como("SERVICIO_ERP")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cuentas[0].id").value(CUENTA.toString()))
                .andExpect(jsonPath("$.cuentas[0].esCuentaDeMovimiento").value(false));
    }

    @Test
    @DisplayName("200: las cuentas de gasto con su nombre; 401 sin token; 400 con una moneda desconocida")
    void cuentasDeGasto() throws Exception {
        when(libro.cuentasDeGasto(eq(bo.aportaya.plataforma.dominio.Moneda.BOB), any()))
                .thenReturn(List.of(new ConsultarLibroDelPeriodo.CuentaDeGasto(CUENTA, "5.3.02", "Gastos generales")));
        var pedido = get("/contabilidad/cuentas-de-gasto");

        mvc.perform(pedido.param("moneda", "BOB").with(Sesiones.como("SERVICIO_ERP")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cuentas[0].id").value(CUENTA.toString()))
                .andExpect(jsonPath("$.cuentas[0].codigo").value("5.3.02"))
                .andExpect(jsonPath("$.cuentas[0].nombre").value("Gastos generales"));
        mvc.perform(get("/contabilidad/cuentas-de-gasto").param("moneda", "BOB"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/contabilidad/cuentas-de-gasto").param("moneda", "EUR").with(Sesiones.como("SERVICIO_ERP")))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("403: CONTABILIDAD humana, un titular, otro servicio y una sesion sin permisos no leen el libro")
    void otrosNoLeen() throws Exception {
        for (var sesion : List.of(
                Sesiones.como("CONTABILIDAD"),
                Sesiones.como("PARTICIPANTE", "BILLETERA_VER"),
                Sesiones.como("SERVICIO_CUMPLIMIENTO"),
                Sesiones.sinPermisos())) {
            mvc.perform(get("/contabilidad/periodos/{id}/saldos-del-libro", PERIODO)
                            .with(sesion))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/contabilidad/cuentas-contables")
                            .param("ids", CUENTA.toString())
                            .with(sesion))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/contabilidad/cuentas-de-gasto")
                            .param("moneda", "BOB")
                            .with(sesion))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(libro);
    }

    @Test
    @DisplayName("401: sin token; 400: periodo que no es UUID")
    void sinTokenYMalFormado() throws Exception {
        mvc.perform(get("/contabilidad/periodos/{id}/saldos-del-libro", PERIODO))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/contabilidad/periodos/{id}/saldos-del-libro", "no-es-uuid")
                        .with(Sesiones.como("SERVICIO_ERP")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(libro);
    }
}
