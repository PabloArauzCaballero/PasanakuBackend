package bo.aportaya.aportes.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.CU21PagarConSaldo;
import bo.aportaya.aportes.aplicacion.ConsultarCuotasDelPeriodo;
import bo.aportaya.aportes.aplicacion.ConsultarEstadoDelParticipante;
import bo.aportaya.aportes.aplicacion.ConsultarObligacionesPorVencer;
import bo.aportaya.aportes.aplicacion.ConsultarPrimeraCuota;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDelPeriodo;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDiario;
import bo.aportaya.aportes.aplicacion.GenerarObligacionesDelPeriodo;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.dominio.ObligacionPorVencer;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** D-16 · {@code GET /aportes/obligaciones/abiertas-por-vencimiento}: lado productor del pacto con notificaciones. */
@PruebaWeb(AportesController.class)
class ObligacionesPorVencerWebTest {

    private static final UUID GRUPO = UUID.fromString("e0000000-0000-4000-8000-000000000001");
    private static final String RUTA =
            "/aportes/obligaciones/abiertas-por-vencimiento?desde=2026-12-01&hasta=2026-12-10&limite=60";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarObligacionesPorVencer porVencer;

    @MockitoBean
    private ConsultarCuotasDelPeriodo cuotas;

    @MockitoBean
    private CU21CobrarAporte cu21;

    @MockitoBean
    private CU21PagarConSaldo pagoConSaldo;

    @MockitoBean
    private HechosDeGrupos grupos;

    @MockitoBean
    private ConsultarEstadoDelParticipante estados;

    @MockitoBean
    private ConsultarRecaudoDelPeriodo recaudos;

    @MockitoBean
    private GenerarObligacionesDelPeriodo calendario;

    @MockitoBean
    private ConsultarRecaudoDiario recaudosDiarios;

    @MockitoBean
    private ConsultarPrimeraCuota primeraCuota;

    @Test
    @DisplayName("pacto · notificaciones, con su identidad, recibe exactamente el ejemplo de su pacto")
    void pacto() throws Exception {
        var p = java.nio.file.Path.of("").toAbsolutePath();
        while (!java.nio.file.Files.isDirectory(p.resolve("contratos/pactos"))) {
            p = p.getParent();
        }
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        var e = json.readTree(p.resolve("contratos/pactos/aportes-notificaciones-obligaciones-consulta.json")
                        .toFile())
                .path("interacciones")
                .path(0)
                .at("/respuesta/ejemplo");
        var o = e.at("/obligaciones/0");
        when(porVencer.entre(any(), any(), any(), eq(60), any()))
                .thenReturn(new ConsultarObligacionesPorVencer.Pagina(
                        List.of(new ObligacionPorVencer(
                                UUID.fromString(o.path("obligacionId").asText()),
                                UUID.fromString(o.path("grupoId").asText()),
                                UUID.fromString(o.path("participanteId").asText()),
                                new BigDecimal(o.at("/saldoPendiente/monto").asText()),
                                o.at("/saldoPendiente/moneda").asText(),
                                LocalDate.parse(o.path("fechaLimitePago").asText()))),
                        Optional.empty()));

        var cuerpo = mvc.perform(get(RUTA).with(Sesiones.como("PARTICIPANTE", "SERVICIO_NOTIFICACIONES")))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        // Sin pagina siguiente el cursor no viaja: el consumidor lo lee como ausente.
        var esperado = (com.fasterxml.jackson.databind.node.ObjectNode) e.deepCopy();
        esperado.remove("proximoDespuesDe");
        esperado.remove("proximoDespuesDeId");
        var recibido = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(cuerpo);
        recibido.remove("proximoDespuesDe");
        recibido.remove("proximoDespuesDeId");
        org.assertj.core.api.Assertions.assertThat(recibido).isEqualTo(esperado);
    }

    @ParameterizedTest(name = "invalido · {0} con {1}: 403 y no se lee nada")
    @CsvSource({
        "PARTICIPANTE, BILLETERA_VER",
        "ORGANIZADOR, BILLETERA_VER",
        "PARTICIPANTE, SERVICIO_GRUPOS",
        "OPERADOR, COBRANZA_GESTIONAR"
    })
    void soloNotificaciones(String rol, String permiso) throws Exception {
        mvc.perform(get(RUTA).with(Sesiones.como(rol, permiso))).andExpect(status().isForbidden());
        verifyNoInteractions(porVencer);
    }

    @Test
    @DisplayName("invalido · sin token 401; limite fuera de 1..60, rango invertido o cursor a medias 400")
    void invalidos() throws Exception {
        mvc.perform(get(RUTA)).andExpect(status().isUnauthorized());
        for (String consulta : List.of(
                "desde=2026-12-01&hasta=2026-12-10&limite=61",
                "desde=2026-12-10&hasta=2026-12-01",
                "desde=2026-12-01&hasta=2026-12-10&despuesDe=2026-12-02")) {
            mvc.perform(get("/aportes/obligaciones/abiertas-por-vencimiento?" + consulta)
                            .with(Sesiones.como("PARTICIPANTE", "SERVICIO_NOTIFICACIONES")))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(porVencer);
    }
}
