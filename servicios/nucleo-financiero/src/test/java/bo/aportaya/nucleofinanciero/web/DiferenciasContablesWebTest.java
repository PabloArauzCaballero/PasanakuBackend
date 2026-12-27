package bo.aportaya.nucleofinanciero.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado;
import bo.aportaya.nucleofinanciero.aplicacion.CasoContableNoEncontrado;
import bo.aportaya.nucleofinanciero.aplicacion.CierreDiarioDesdeContabilidad;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarControlContable;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarControlContable.CasoConPasos;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarControlContable.Pagina;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarControlContable.UltimoControl;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarTesoreria;
import bo.aportaya.nucleofinanciero.aplicacion.ResolverCasoContable;
import bo.aportaya.nucleofinanciero.dominio.DiferenciasContables.Caso;
import bo.aportaya.nucleofinanciero.dominio.DiferenciasContables.Comparado;
import bo.aportaya.nucleofinanciero.dominio.DiferenciasContables.Control;
import bo.aportaya.nucleofinanciero.dominio.DiferenciasContables.Desde;
import bo.aportaya.nucleofinanciero.dominio.DiferenciasContables.Paso;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** CU-230 · el control y sus casos por HTTP: quien ve, quien explica y quien cierra. */
@PruebaWeb(ContabilidadController.class)
@MockitoBean(
        types = {ConsultarTesoreria.class, CierreDiarioDesdeContabilidad.class, CU13LiberarRetencionDelMercado.class})
class DiferenciasContablesWebTest {

    private static final UUID CASO = UUID.fromString("eeeeeeee-0000-4000-8000-000000000230");
    private static final OffsetDateTime HORA = OffsetDateTime.parse("2026-12-25T08:50:00Z");
    private static final String EXPLICACION = "{\"explicacion\":\"Falto el asiento de una recarga.\"}";
    private static final String MOTIVO = "{\"motivo\":\"Falta decir cual asiento.\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarControlContable consultas;

    @MockitoBean
    private ResolverCasoContable resolver;

    private static RequestPostProcessor contabilidad() {
        return Sesiones.como(
                "CONTABILIDAD", "AUDITORIA_LEER", "CONTABILIDAD_CASOS_EXPLICAR", "CONTABILIDAD_CASOS_RESOLVER");
    }

    private static RequestPostProcessor tesoreria() {
        return Sesiones.como("TESORERIA", "CONTABILIDAD_CASOS_EXPLICAR");
    }

    private static MockHttpServletRequestBuilder accion(String paso, String cuerpo) {
        var pedido = post("/contabilidad/casos/{id}/" + paso, CASO);
        return cuerpo == null
                ? pedido
                : pedido.contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    @Test
    @DisplayName("sin token 401; un rol que no corresponde 403; Tesoreria explica pero no devuelve ni cierra")
    void quienPuede() throws Exception {
        MockHttpServletRequestBuilder[] todas = {
            get("/contabilidad/control-diario"),
            get("/contabilidad/casos"),
            accion("explicacion", EXPLICACION),
            accion("devolucion", MOTIVO),
            accion("cierre", null)
        };
        for (var pedido : todas) {
            mvc.perform(pedido).andExpect(status().isUnauthorized());
            mvc.perform(pedido.with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                    .andExpect(status().isForbidden());
        }
        for (String paso : new String[] {"devolucion", "cierre"}) {
            mvc.perform(accion(paso, paso.equals("cierre") ? null : MOTIVO).with(tesoreria()))
                    .andExpect(status().isForbidden());
        }
        // R-SEG-21: el cargo solo no abre nada; hace falta el permiso.
        mvc.perform(accion("explicacion", EXPLICACION).with(Sesiones.como("CONTABILIDAD")))
                .andExpect(status().isForbidden());
        mvc.perform(accion("cierre", null).with(Sesiones.como("AUDITOR_INTERNO", "AUDITORIA_LEER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(consultas, resolver);

        mvc.perform(accion("explicacion", EXPLICACION).with(tesoreria())).andExpect(status().isNoContent());
        verify(resolver).explicar(eq(CASO), eq("Falto el asiento de una recarga."), any());
    }

    @Test
    @DisplayName("un caso que no existe responde 404 al explicarlo, devolverlo o cerrarlo")
    void casoAjenoOInexistente() throws Exception {
        Mockito.doThrow(new CasoContableNoEncontrado()).when(resolver).explicar(any(), any(), any());
        Mockito.doThrow(new CasoContableNoEncontrado()).when(resolver).devolver(any(), any(), any());
        Mockito.doThrow(new CasoContableNoEncontrado()).when(resolver).cerrar(any(), any());

        mvc.perform(post("/contabilidad/casos/{casoId}/explicacion", CASO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(EXPLICACION)
                        .with(contabilidad()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/contabilidad/casos/{casoId}/devolucion", CASO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(MOTIVO)
                        .with(contabilidad()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/contabilidad/casos/{casoId}/cierre", CASO).with(contabilidad()))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("el ultimo control: lo que falta para comparar viene sin importe, y sin corridas no hay control")
    void ultimo() throws Exception {
        when(consultas.ultimo(any(), any()))
                .thenReturn(Optional.of(new UltimoControl(
                        new Control(UUID.randomUUID(), HORA, 6, 1, 1),
                        List.of(
                                new Comparado(
                                        "MASA",
                                        "PERSONAS",
                                        "BOB",
                                        new BigDecimal("-10.00"),
                                        Optional.of(BigDecimal.ZERO),
                                        Optional.empty(),
                                        "DISTINTO",
                                        true),
                                new Comparado(
                                        "CUSTODIA",
                                        "BANCO",
                                        "BOB",
                                        BigDecimal.ONE,
                                        Optional.empty(),
                                        Optional.<LocalDate>empty(),
                                        "SIN_DATO",
                                        false)))))
                .thenReturn(Optional.empty());

        mvc.perform(get("/contabilidad/control-diario").with(contabilidad()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.control.distintas").value(1))
                .andExpect(jsonPath("$.control.resultados[0].segunLibro").value("-10.00"))
                .andExpect(jsonPath("$.control.resultados[0].segunOrigen").value("0.00"))
                .andExpect(jsonPath("$.control.resultados[1].resultado").value("SIN_DATO"))
                .andExpect(jsonPath("$.control.resultados[1].segunOrigen").doesNotExist());
        mvc.perform(get("/contabilidad/control-diario").with(Sesiones.como("AUDITOR_INTERNO", "AUDITORIA_LEER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.control").doesNotExist());
    }

    @Test
    @DisplayName("los casos traen su recorrido y desde donde seguir; medio cursor se rechaza")
    void casos() throws Exception {
        var caso = new Caso(CASO, "MASA", "PERSONAS", "BOB", new BigDecimal("0.01"), "ABIERTO", HORA, Optional.empty());
        when(consultas.casos(eq(true), any(), eq(1), any(), any()))
                .thenReturn(new Pagina(
                        List.of(new CasoConPasos(
                                caso, List.of(new Paso(CASO, "ABIERTO", Optional.empty(), Optional.empty(), HORA)))),
                        Optional.of(new Desde(HORA, CASO))));

        mvc.perform(get("/contabilidad/casos?soloSinCerrar=true&limite=1").with(contabilidad()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].diferenciaAlAbrir").value("0.01"))
                .andExpect(jsonPath("$.items[0].pasos[0].paso").value("ABIERTO"))
                .andExpect(jsonPath("$.items[0].pasos[0].hechoPor").doesNotExist())
                .andExpect(jsonPath("$.proximoAntesDeId").value(CASO.toString()));
        mvc.perform(get("/contabilidad/casos?antesDeId=" + CASO).with(contabilidad()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU230-05"));
        verify(consultas, Mockito.never()).casos(eq(false), any(), anyInt(), any(), any());
    }

    @Test
    @DisplayName("400 a una explicacion vacia, muy corta o con un campo de mas; 404 a un caso que no existe")
    void entradaInvalida() throws Exception {
        for (String cuerpo : new String[] {
            "{\"explicacion\":\"             \"}",
            "{\"explicacion\":\"corta\"}",
            "{}",
            "{\"explicacion\":\"Falto el asiento de una recarga.\",\"estado\":\"CERRADO\"}"
        }) {
            mvc.perform(accion("explicacion", cuerpo).with(contabilidad())).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(resolver);

        Mockito.doThrow(new CasoContableNoEncontrado()).when(resolver).cerrar(any(), any());
        mvc.perform(accion("cierre", null).with(contabilidad()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU230-01"));
    }
}
