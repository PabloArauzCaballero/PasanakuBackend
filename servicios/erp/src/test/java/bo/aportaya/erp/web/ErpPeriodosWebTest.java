package bo.aportaya.erp.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.erp.aplicacion.CU100AbrirCerrarPeriodo;
import bo.aportaya.erp.aplicacion.CU101Presupuestar;
import bo.aportaya.erp.aplicacion.CU102AltaDeTercero;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor;
import bo.aportaya.erp.aplicacion.CU104CobrarCuenta;
import bo.aportaya.erp.aplicacion.CU105DepreciarActivo;
import bo.aportaya.erp.aplicacion.CU106GenerarEstadoFinanciero;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Backoffice carril A · H4 · el contrato HTTP de {@code GET /erp/ejercicios} y {@code GET /erp/periodos/vigente}.
 *
 * <p>Lo que solo se prueba aca: que cualquiera de los permisos que abren la seccion Contabilidad alcance
 * para elegir periodo (no solo el de reportes), que un participante reciba 403, y que la falta de periodo
 * vigente llegue como AP-CU100-04 y no como un 500 ni como un periodo inventado.
 */
@PruebaWeb(ErpController.class)
class ErpPeriodosWebTest {

    private static final UUID EJERCICIO = UUID.fromString("f0000000-0000-4000-8000-000000000031");
    private static final UUID PERIODO = UUID.fromString("f0000000-0000-4000-8000-000000000032");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU100AbrirCerrarPeriodo cu100;

    @MockitoBean
    private CU101Presupuestar cu101;

    @MockitoBean
    private CU102AltaDeTercero cu102;

    @MockitoBean
    private CU103FacturaDeProveedor cu103;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU103AprobarFactura aprobarFactura;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU102ReconfirmarAutor autores;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU210AnularDocumento cu210;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU211FijarTopeDeCompra topes;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU102CuentaDeProveedor cuentas;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU212ArchivoDeFactura archivos;

    @MockitoBean
    private CU104CobrarCuenta cu104;

    @MockitoBean
    private CU105DepreciarActivo cu105;

    @MockitoBean
    private CU106GenerarEstadoFinanciero cu106;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU106DescargarEstadoFinanciero descarga;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU106ListarEstadosFinancieros generados;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU103OpcionesDeGasto opciones;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.ConsultarListadosDeErp listados;

    private static CU100AbrirCerrarPeriodo.PeriodoVigente marzo() {
        return new CU100AbrirCerrarPeriodo.PeriodoVigente(
                PERIODO, EJERCICIO, 2026, 3, "ABIERTO", LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31));
    }

    @Test
    @DisplayName("200: con CONTABILIDAD_ERP_REPORTES lista los ejercicios con sus periodos y el cursor por anio")
    void listaEjercicios() throws Exception {
        when(cu100.ejercicios(eq(Optional.empty()), eq(5), any()))
                .thenReturn(new CU100AbrirCerrarPeriodo.PaginaDeEjercicios(
                        List.of(new CU100AbrirCerrarPeriodo.EjercicioConPeriodos(
                                EJERCICIO,
                                2026,
                                "ABIERTO",
                                LocalDate.of(2026, 1, 1),
                                LocalDate.of(2026, 12, 31),
                                List.of(marzo()))),
                        Optional.of(2026)));

        mvc.perform(get("/erp/ejercicios").with(Sesiones.como("CONTABILIDAD", "CONTABILIDAD_ERP_REPORTES")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].anio").value(2026))
                .andExpect(jsonPath("$.items[0].periodos[0].mes").value(3))
                .andExpect(jsonPath("$.items[0].periodos[0].fechaInicio").value("2026-03-01"))
                .andExpect(jsonPath("$.proximoAntesDeAnio").value(2026));
    }

    @Test
    @DisplayName("200: el cursor antesDeAnio llega al caso de uso")
    void cursorPorAnio() throws Exception {
        when(cu100.ejercicios(any(), any(Integer.class), any()))
                .thenReturn(new CU100AbrirCerrarPeriodo.PaginaDeEjercicios(List.of(), Optional.empty()));

        mvc.perform(get("/erp/ejercicios")
                        .param("antesDeAnio", "2026")
                        .param("limite", "2")
                        .with(Sesiones.como("CONTABILIDAD", "CONTABILIDAD_ERP_REPORTES")))
                .andExpect(status().isOk());
        verify(cu100).ejercicios(eq(Optional.of(2026)), eq(2), any());
    }

    @Test
    @DisplayName("200: quien solo paga facturas tambien puede elegir el periodo (permiso alternativo de la seccion)")
    void permisoAlternativo() throws Exception {
        when(cu100.vigente(any())).thenReturn(marzo());

        mvc.perform(get("/erp/periodos/vigente").with(Sesiones.como("TESORERIA", "CONTABILIDAD_ERP_PAGAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periodoId").value(PERIODO.toString()))
                .andExpect(jsonPath("$.estado").value("ABIERTO"));
    }

    @Test
    @DisplayName("422: sin periodo que contenga hoy la respuesta es AP-CU100-04, no un periodo inventado")
    void sinPeriodoVigente() throws Exception {
        when(cu100.vigente(any()))
                .thenThrow(new ErrorDeNegocio(
                        CodigoError.de(100, 4), "Ningun periodo contable contiene la fecha de hoy."));

        mvc.perform(get("/erp/periodos/vigente").with(Sesiones.como("CONTABILIDAD", "CONTABILIDAD_ERP_REPORTES")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU100-04"));
    }

    @Test
    @DisplayName("403: un participante no ve la contabilidad de la empresa")
    void participanteNoVe() throws Exception {
        mvc.perform(get("/erp/ejercicios").with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/erp/periodos/vigente").with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu100);
    }

    @Test
    @DisplayName("401 sin sesion, y 400 si el limite pasa de 20")
    void sinSesionYLimite() throws Exception {
        mvc.perform(get("/erp/periodos/vigente")).andExpect(status().isUnauthorized());
        mvc.perform(get("/erp/ejercicios")
                        .param("limite", "21")
                        .with(Sesiones.como("CONTABILIDAD", "CONTABILIDAD_ERP_REPORTES")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu100);
    }

    @Test
    @DisplayName("200: los periodos de un ejercicio, con totales sellados solo en el cerrado; 422 si no existe")
    void periodosDelEjercicio() throws Exception {
        when(cu100.periodosDelEjercicio(eq(EJERCICIO), any()))
                .thenReturn(new CU100AbrirCerrarPeriodo.PeriodosDelEjercicio(
                        EJERCICIO,
                        2026,
                        "ABIERTO",
                        List.of(
                                new CU100AbrirCerrarPeriodo.PeriodoConCierre(
                                        PERIODO,
                                        1,
                                        "CERRADO",
                                        LocalDate.of(2026, 1, 1),
                                        LocalDate.of(2026, 1, 31),
                                        Optional.of(java.time.OffsetDateTime.parse("2026-02-02T15:00:00Z")),
                                        Optional.of(new java.math.BigDecimal("1500.00")),
                                        Optional.of(new java.math.BigDecimal("1500.00")),
                                        2,
                                        1),
                                new CU100AbrirCerrarPeriodo.PeriodoConCierre(
                                        UUID.randomUUID(),
                                        2,
                                        "ABIERTO",
                                        LocalDate.of(2026, 2, 1),
                                        LocalDate.of(2026, 2, 28),
                                        Optional.empty(),
                                        Optional.empty(),
                                        Optional.empty(),
                                        0,
                                        0))));
        when(cu100.periodosDelEjercicio(eq(PERIODO), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(100, 5), "Ese ejercicio fiscal no existe."));

        mvc.perform(get("/erp/ejercicios/{id}/periodos", EJERCICIO)
                        .with(Sesiones.como("TESORERIA", "CONTABILIDAD_ERP_COBRAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periodos[0].totalDebe").value("1500.00"))
                .andExpect(jsonPath("$.periodos[0].facturasSinAprobar").value(2))
                .andExpect(
                        jsonPath("$.periodos[0].facturasSinSegundaAprobacion").value(1))
                .andExpect(jsonPath("$.periodos[1].totalDebe").doesNotExist())
                .andExpect(jsonPath("$.periodos[1].estado").value("ABIERTO"));
        mvc.perform(get("/erp/ejercicios/{id}/periodos", PERIODO)
                        .with(Sesiones.como("CONTABILIDAD", "CONTABILIDAD_ERP_REPORTES")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU100-05"));
        mvc.perform(get("/erp/ejercicios/{id}/periodos", EJERCICIO)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("200: el documento sellado con su hash repetido en X-Hash-Contenido; 422 si la integridad no cierra")
    void documentoSellado() throws Exception {
        byte[] contenido =
                "{\"tipo\":\"BALANCE_GENERAL\",\"renglones\":[]}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        when(descarga.descargar(eq(EJERCICIO), any()))
                .thenReturn(new bo.aportaya.erp.aplicacion.CU106DescargarEstadoFinanciero.Documento(
                        EJERCICIO,
                        "BALANCE_GENERAL",
                        java.time.OffsetDateTime.parse("2026-02-02T15:00:00Z"),
                        contenido,
                        "a1b2c3d4e5f6"));
        when(descarga.descargar(eq(PERIODO), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(106, 4), "No se entrega."));

        mvc.perform(get("/erp/estados-financieros/{id}/documento", EJERCICIO)
                        .with(Sesiones.como("AUDITOR_INTERNO", "CONTABILIDAD_ERP_REPORTES")))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("X-Hash-Contenido", "a1b2c3d4e5f6"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .bytes(contenido));
        mvc.perform(get("/erp/estados-financieros/{id}/documento", PERIODO)
                        .with(Sesiones.como("AUDITOR_INTERNO", "CONTABILIDAD_ERP_REPORTES")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU106-04"));
        mvc.perform(get("/erp/estados-financieros/{id}/documento", EJERCICIO)
                        .with(Sesiones.como("TESORERIA", "CONTABILIDAD_ERP_PAGAR")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName(
            "GET /erp/estados-financieros: 200 con CONTABILIDAD_ERP_REPORTES, 403 sin el, 401 sin sesion, 422 con medio cursor")
    void listaLosGenerados() throws Exception {
        var momento = java.time.OffsetDateTime.parse("2026-02-02T15:00:00Z");
        when(generados.listar(eq(java.util.Optional.empty()), any(), eq(25), any()))
                .thenReturn(new bo.aportaya.erp.aplicacion.CU106ListarEstadosFinancieros.Pagina(
                        java.util.List.of(new bo.aportaya.erp.aplicacion.CU106ListarEstadosFinancieros.EstadoGenerado(
                                EJERCICIO, "BALANCE_GENERAL", 2026, 1, momento, "a1b2", true)),
                        java.util.Optional.empty(),
                        java.util.Optional.empty()));
        when(generados.listar(eq(java.util.Optional.of(momento)), any(), eq(25), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(106, 7), "El cursor va entero."));
        var auditor = Sesiones.como("AUDITOR_INTERNO", "CONTABILIDAD_ERP_REPORTES");

        mvc.perform(get("/erp/estados-financieros").with(auditor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].tipo").value("BALANCE_GENERAL"))
                .andExpect(jsonPath("$.items[0].mes").value(1))
                .andExpect(jsonPath("$.items[0].provisorio").value(true));
        mvc.perform(get("/erp/estados-financieros")
                        .param("antesDe", momento.toString())
                        .with(auditor))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU106-07"));
        mvc.perform(get("/erp/estados-financieros").with(Sesiones.como("TESORERIA", "CONTABILIDAD_ERP_PAGAR")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/erp/estados-financieros")).andExpect(status().isUnauthorized());
    }
}
