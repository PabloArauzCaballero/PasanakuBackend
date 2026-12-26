package bo.aportaya.aportes.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.aportes.aplicacion.CU100EmitirAvisoDePagoSimulado;
import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela.Resultado;
import bo.aportaya.aportes.aplicacion.CU100SimularPagosDePasarela;
import bo.aportaya.aportes.aplicacion.CU100SimularPagosDePasarela.EstadoAviso;
import bo.aportaya.aportes.aplicacion.CU100SimularPagosDePasarela.EstadoDelLote;
import bo.aportaya.aportes.aplicacion.CU100SimularPagosDePasarela.PagoSimulado;
import bo.aportaya.aportes.aplicacion.CU100SimularPagosDePasarela.ResultadoDelLote;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * EJEC-18 · el contrato HTTP de los botones de la pasarela SIMULADA: el pago propio (app) y el lote del grupo
 * (backoffice). Forma, 400, 401, 403 y 404 de lo ajeno. La pertenencia la decide el caso de uso (probada contra la base
 * en {@code CU100SimularPagosDePasarelaTest}); aca se prueba que la web la respeta y que el rol se exige ANTES de llegar
 * al caso de uso. Que las rutas NO existen fuera de local/test lo prueba {@code PasarelaSimuladaPerfilTest}.
 */
@PruebaWeb(PasarelaSimuladaController.class)
@ActiveProfiles("test")
class PagosSimuladosWebTest {

    private static final UUID PAGO = UUID.fromString("00000000-0000-4000-8000-0000000000b1");
    private static final UUID OBLIGACION = UUID.fromString("00000000-0000-4000-8000-0000000000b2");
    private static final UUID PERIODO = UUID.fromString("00000000-0000-4000-8000-0000000000b3");
    private static final UUID GRUPO = UUID.fromString("00000000-0000-4000-8000-0000000000b4");
    private static final UUID WEBHOOK = UUID.fromString("00000000-0000-4000-8000-0000000000b5");
    private static final String MI_PAGO = "/qr/simulador/pagos/" + PAGO;
    private static final String LOTE = "/qr/simulador/grupos/" + GRUPO + "/avisos-de-pago";
    private static final String LISTADO = "/qr/simulador/grupos/" + GRUPO + "/pagos";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU100EmitirAvisoDePagoSimulado avisos;

    @MockitoBean
    private CU100SimularPagosDePasarela simulacion;

    private static PagoSimulado pago(EstadoAviso estado) {
        return new PagoSimulado(PAGO, OBLIGACION, PERIODO, Dinero.de("250.00", Moneda.BOB), estado);
    }

    @Test
    @DisplayName("correcto · el dueno lee su pago (monto como cadena con moneda) y lo avisa: PROCESADO")
    void duenoLeeYAvisa() throws Exception {
        when(simulacion.consultarMio(eq(PAGO), argThat(c -> Sesiones.USUARIO.equals(c.usuarioId()))))
                .thenReturn(Optional.of(pago(EstadoAviso.SIN_AVISO)));
        when(simulacion.avisarMio(eq(PAGO), argThat(c -> Sesiones.USUARIO.equals(c.usuarioId()))))
                .thenReturn(Optional.of(new Resultado(Resultado.Estado.PROCESADO, WEBHOOK, PAGO, null)));

        mvc.perform(get(MI_PAGO).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.monto.monto").value("250.00"))
                .andExpect(jsonPath("$.monto.moneda").value("BOB"))
                .andExpect(jsonPath("$.estadoAviso").value("SIN_AVISO"))
                .andExpect(jsonPath("$.periodoId").value(PERIODO.toString()));
        mvc.perform(post(MI_PAGO + "/aviso").with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PROCESADO"))
                .andExpect(jsonPath("$.pagoId").value(PAGO.toString()));
    }

    @Test
    @DisplayName("invalido · otra persona: 404 sin cuerpo al leer y al avisar (no confirma que el pago existe)")
    void ajenoEs404() throws Exception {
        when(simulacion.consultarMio(eq(PAGO), any())).thenReturn(Optional.empty());
        when(simulacion.avisarMio(eq(PAGO), any())).thenReturn(Optional.empty());

        mvc.perform(get(MI_PAGO).with(Sesiones.comoOtro("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isNotFound())
                .andExpect(content().string(""));
        mvc.perform(post(MI_PAGO + "/aviso").with(Sesiones.comoOtro("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isNotFound())
                .andExpect(content().string(""));
        verify(simulacion).avisarMio(eq(PAGO), argThat(c -> Sesiones.OTRO_USUARIO.equals(c.usuarioId())));
    }

    @Test
    @DisplayName("invalido · sin sesion 401; sin BILLETERA_VER / BILLETERA_OPERAR 403, sin tocar el caso de uso")
    void pagoPropioSinPermiso() throws Exception {
        mvc.perform(get(MI_PAGO)).andExpect(status().isUnauthorized());
        mvc.perform(post(MI_PAGO + "/aviso")).andExpect(status().isUnauthorized());
        mvc.perform(get(MI_PAGO).with(Sesiones.sinPermisos())).andExpect(status().isForbidden());
        mvc.perform(post(MI_PAGO + "/aviso").with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(simulacion);
    }

    @Test
    @DisplayName("correcto + limite · PAGO_SIMULAR: lista del grupo y lote; repetir el lote devuelve DUPLICADO")
    void loteDelOperador() throws Exception {
        when(simulacion.delGrupo(eq(GRUPO), eq(Optional.of(PERIODO)), any()))
                .thenReturn(List.of(pago(EstadoAviso.SIN_AVISO)));
        when(simulacion.avisarLote(eq(GRUPO), eq(PERIODO), eq(Optional.empty()), any()))
                .thenReturn(List.of(new ResultadoDelLote(PAGO, EstadoDelLote.PROCESADO, null)))
                .thenReturn(List.of(new ResultadoDelLote(PAGO, EstadoDelLote.DUPLICADO, null)));
        String cuerpo = "{\"periodoId\":\"" + PERIODO + "\",\"alcance\":\"TODOS\"}";

        mvc.perform(get(LISTADO).param("periodoId", PERIODO.toString()).with(Sesiones.como("PAGO_SIMULAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].pagoId").value(PAGO.toString()))
                .andExpect(jsonPath("$.items[0].estadoAviso").value("SIN_AVISO"));
        for (String esperado : List.of("PROCESADO", "DUPLICADO")) {
            mvc.perform(post(LOTE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(cuerpo)
                            .with(Sesiones.como("PAGO_SIMULAR")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.resultados[0].estado").value(esperado));
        }
    }

    @Test
    @DisplayName("invalido · lote y listado: sin sesion 401; roles que no son PAGO_SIMULAR 403 (participante incluido)")
    void loteAutorizacionNegativa() throws Exception {
        String cuerpo = "{\"periodoId\":\"" + PERIODO + "\",\"alcance\":\"TODOS\"}";
        mvc.perform(post(LOTE).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isUnauthorized());
        mvc.perform(get(LISTADO)).andExpect(status().isUnauthorized());
        for (var sesion : List.of(
                Sesiones.como("PARTICIPANTE", "BILLETERA_VER", "BILLETERA_OPERAR"),
                Sesiones.como("TESORERIA", "BILLETERA_OPERAR"),
                Sesiones.como("AUDITOR_INTERNO", "AUDITORIA_LEER"),
                Sesiones.como("ADMIN_PLATAFORMA", "ADMIN_PLATAFORMA", "RECARGA_VER"),
                Sesiones.sinPermisos())) {
            mvc.perform(post(LOTE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(cuerpo)
                            .with(sesion))
                    .andExpect(status().isForbidden());
            mvc.perform(get(LISTADO).with(sesion)).andExpect(status().isForbidden());
        }
        verifyNoInteractions(simulacion);
    }

    @Test
    @DisplayName("invalido · lote sin periodo o alcance, con campo no declarado, id que no es uuid o alcance raro: 400")
    void loteCuerpoInvalido() throws Exception {
        for (String cuerpo : List.of(
                "{}",
                "{\"periodoId\":\"" + PERIODO + "\"}",
                "{\"periodoId\":\"" + PERIODO + "\",\"alcance\":\"TODOS\",\"monto\":\"1.00\"}",
                "{\"periodoId\":\"no-es-uuid\",\"alcance\":\"TODOS\"}",
                "{\"periodoId\":\"" + PERIODO + "\",\"alcance\":\"ALGUNOS\"}")) {
            mvc.perform(post(LOTE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(cuerpo)
                            .with(Sesiones.como("PAGO_SIMULAR")))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(simulacion);
    }

    @Test
    @DisplayName("invalido · alcance que no concuerda: SELECCION sin ids o vacia, TODOS con ids -> 422 AP-CU100-13")
    void alcanceQueNoConcuerda() throws Exception {
        for (String cuerpo : List.of(
                "{\"periodoId\":\"" + PERIODO + "\",\"alcance\":\"SELECCION\"}",
                "{\"periodoId\":\"" + PERIODO + "\",\"alcance\":\"SELECCION\",\"pagoIds\":[]}",
                "{\"periodoId\":\"" + PERIODO + "\",\"alcance\":\"TODOS\",\"pagoIds\":[\"" + PAGO + "\"]}")) {
            mvc.perform(post(LOTE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(cuerpo)
                            .with(Sesiones.como("PAGO_SIMULAR")))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.codigo").value("AP-CU100-13"));
        }
        verifyNoInteractions(simulacion);
    }

    @Test
    @DisplayName("correcto · SELECCION con un id pasa ese id (y solo ese) al caso de uso")
    void seleccion() throws Exception {
        when(simulacion.avisarLote(eq(GRUPO), eq(PERIODO), eq(Optional.of(java.util.Set.of(PAGO))), any()))
                .thenReturn(List.of(new ResultadoDelLote(PAGO, EstadoDelLote.PROCESADO, null)));
        mvc.perform(post(LOTE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"periodoId\":\"" + PERIODO + "\",\"alcance\":\"SELECCION\",\"pagoIds\":[\"" + PAGO
                                + "\"]}")
                        .with(Sesiones.como("PAGO_SIMULAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultados[0].estado").value("PROCESADO"));
    }
}
