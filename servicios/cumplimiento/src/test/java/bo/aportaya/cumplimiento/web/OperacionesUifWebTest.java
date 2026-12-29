package bo.aportaya.cumplimiento.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.cumplimiento.aplicacion.ConsultarFormulariosDeOperaciones;
import bo.aportaya.cumplimiento.aplicacion.ConsultarFormulariosDeOperaciones.Control;
import bo.aportaya.cumplimiento.aplicacion.ConsultarFormulariosDeOperaciones.Pagina;
import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.Corregida;
import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.DiaSinCotizacion;
import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.Formulario;
import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.FueraDeReporte;
import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.MedidoDeNuevo;
import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.SinMedir;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-41 y CU-42 · las lecturas de Cumplimiento: permiso propio, respuesta minima y rechazos con codigo. */
@PruebaWeb(UifController.class)
@Import(OperacionesUifWeb.class)
class OperacionesUifWebTest {

    private static final String FORMULARIOS = "/uif/operaciones/formularios";
    private static final String CONTROL = "/uif/operaciones/control";
    private static final UUID ID = UUID.fromString("c9000000-0000-4000-8000-000000000041");
    private static final UUID TITULAR = UUID.fromString("c9000000-0000-4000-8000-00000000beef");
    private static final OffsetDateTime EN = OffsetDateTime.of(2026, 12, 1, 3, 0, 0, 0, ZoneOffset.UTC);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarFormulariosDeOperaciones consulta;

    @MockitoBean
    private TableroDeCumplimientoWeb tablero;

    @MockitoBean
    private AccionesDeCumplimientoWeb acciones;

    @Test
    @DisplayName("200: los formularios llevan cada importe con su moneda y el titular solo enmascarado")
    void formularios() throws Exception {
        var fila = new Formulario(
                ID,
                TITULAR,
                "****beef",
                ID,
                "PCC-01",
                "i",
                "CARGA_BILLETERA",
                "base",
                true,
                new BigDecimal("7000.00"),
                "BOB",
                new BigDecimal("1005.75"),
                new BigDecimal("1005.75"),
                new BigDecimal("1000.00"),
                "2026-11",
                EN,
                EN,
                "PENDIENTE");
        when(consulta.formularios(any(), any(), any()))
                .thenReturn(new Pagina(List.of(fila), Optional.of(EN), Optional.of(ID)));
        String cuerpo = mvc.perform(get(FORMULARIOS).with(oficial()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].monto.monto").value("7000.00"))
                .andExpect(jsonPath("$.items[0].monto.moneda").value("BOB"))
                .andExpect(jsonPath("$.items[0].umbralUsd.moneda").value("USD"))
                .andExpect(jsonPath("$.items[0].declaracion").value("PENDIENTE"))
                .andExpect(jsonPath("$.proximoAntesDeId").value(ID.toString()))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(cuerpo).contains("****beef").doesNotContain(TITULAR.toString());
    }

    @Test
    @DisplayName("200: el control trae totales y motivos, y lo vuelto a medir con las dos medidas; sin personas")
    void control() throws Exception {
        when(consulta.control(any(), any()))
                .thenReturn(new Control(
                        LocalDate.of(2026, 11, 1),
                        LocalDate.of(2026, 12, 1),
                        Optional.of(LocalDate.of(2026, 11, 15)),
                        4,
                        0,
                        1,
                        List.of(),
                        List.of(new SinMedir(ID, "PENDIENTE_TIPO_CAMBIO", "BOB", LocalDate.of(2026, 11, 30), EN, 1)),
                        1,
                        List.of(new FueraDeReporte(ID, "PCC-01", "2026-11", EN, EN, 1)),
                        2,
                        1,
                        List.of(new Corregida(
                                ID,
                                TITULAR,
                                LocalDate.of(2026, 11, 30),
                                new BigDecimal("1000.00"),
                                new BigDecimal("100.00"),
                                new BigDecimal("0.700000"),
                                new BigDecimal("7.000000"),
                                EN,
                                EN,
                                1)),
                        1,
                        List.of(new MedidoDeNuevo(
                                ID,
                                TITULAR,
                                "PCC-01",
                                "2026-11",
                                new BigDecimal("1000.00"),
                                new BigDecimal("100.00"),
                                new BigDecimal("1000.00"),
                                false,
                                EN,
                                1))));
        mvc.perform(get(CONTROL).with(oficial()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vigenciaDesde").value("2026-11-15"))
                .andExpect(jsonPath("$.totalAnteriores").value(4))
                .andExpect(jsonPath("$.totalSinMedir").value(1))
                .andExpect(jsonPath("$.sinMedir[0].motivo").value("PENDIENTE_TIPO_CAMBIO"))
                .andExpect(jsonPath("$.totalFueraDeReporte").value(1))
                .andExpect(jsonPath("$.fueraDeReporte[0].periodo").value("2026-11"))
                .andExpect(jsonPath("$.sinMedir[0].monto").doesNotExist())
                .andExpect(jsonPath("$.porVolverAMedir").value(2))
                .andExpect(jsonPath("$.corregidas[0].antesUsd.monto").value("1000.00"))
                .andExpect(jsonPath("$.corregidas[0].ahoraUsd.monto").value("100.00"))
                .andExpect(jsonPath("$.corregidas[0].cambioAhora").value("7.000000"))
                .andExpect(jsonPath("$.formulariosMedidosDeNuevo[0].alcanza").value(false))
                .andExpect(content().string(not(containsString(TITULAR.toString()))));
    }

    @Test
    @DisplayName("403: ni la persona, ni quien reporta, ni auditoria, ni otro servicio: el permiso es propio")
    void otrosNoVen() throws Exception {
        for (var sesion : List.of(
                Sesiones.como("PARTICIPANTE", "BILLETERA_VER"),
                Sesiones.como("OFICIAL_CUMPLIMIENTO", "CUMPLIMIENTO_REPORTAR"),
                Sesiones.como("AUDITOR", "AUDITORIA_LEER"),
                Sesiones.como("SOPORTE", "PARTICIPANTES_LEER"),
                Sesiones.como("SERVICIO_NUCLEO_FINANCIERO"),
                Sesiones.sinPermisos())) {
            for (String ruta : List.of(FORMULARIOS, CONTROL)) {
                mvc.perform(get(ruta).with(sesion))
                        .andExpect(status().isForbidden())
                        .andExpect(jsonPath("$.codigo").value("AP-SEG-01"));
            }
        }
        verifyNoInteractions(consulta);
    }

    @Test
    @DisplayName(
            "Tesoreria ve cuantas esperan cotizacion y de que dias, y nada mas; sin el permiso, 403, y sin token, 401")
    void sinCotizacion() throws Exception {
        String ruta = "/uif/operaciones/sin-cotizacion";
        when(consulta.sinCotizacion(any()))
                .thenReturn(List.of(
                        new DiaSinCotizacion(LocalDate.of(2026, 11, 29), 2),
                        new DiaSinCotizacion(LocalDate.of(2026, 11, 30), 1)));
        mvc.perform(get(ruta).with(Sesiones.como("TESORERIA", "TESORERIA_OPERAR")))
                .andExpect(status().isOk())
                .andExpect(content()
                        .json(
                                "{\"total\":3,\"dias\":[{\"fecha\":\"2026-11-29\",\"cuantas\":2},{\"fecha\":\"2026-11-30\",\"cuantas\":1}]}",
                                org.springframework.test.json.JsonCompareMode.STRICT));
        mvc.perform(get(ruta).with(Sesiones.como("SOPORTE", "PARTICIPANTES_LEER")))
                .andExpect(status().isForbidden());
        mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        // Contar no abre lo demas: Tesoreria sigue sin ver formularios ni control.
        for (String reservada : List.of(FORMULARIOS, CONTROL)) {
            mvc.perform(get(reservada).with(Sesiones.como("TESORERIA", "TESORERIA_OPERAR")))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    @DisplayName("401 sin token, 400 con un limite fuera de rango y 422 con el codigo del CU")
    void rechazos() throws Exception {
        mvc.perform(get(FORMULARIOS)).andExpect(status().isUnauthorized());
        mvc.perform(get(CONTROL)).andExpect(status().isUnauthorized());
        mvc.perform(get(FORMULARIOS).param("limite", "101").with(oficial())).andExpect(status().isBadRequest());
        verifyNoInteractions(consulta);
        when(consulta.formularios(any(), any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(41, 5), "Filtro invalido."));
        mvc.perform(get(FORMULARIOS).param("periodo", "2026-13").with(oficial()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU41-05"));
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor oficial() {
        return Sesiones.como("OFICIAL_CUMPLIMIENTO", "OPERACIONES_RELEVANTES_VER");
    }
}
