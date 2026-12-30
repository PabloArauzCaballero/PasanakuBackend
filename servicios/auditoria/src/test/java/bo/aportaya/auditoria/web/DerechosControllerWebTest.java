package bo.aportaya.auditoria.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.auditoria.aplicacion.AtenderDerechosDeDatos;
import bo.aportaya.auditoria.aplicacion.AtenderDerechosDeDatos.Detalle;
import bo.aportaya.auditoria.aplicacion.AtenderDerechosDeDatos.Pagina;
import bo.aportaya.auditoria.aplicacion.CU07EjercerDerechos;
import bo.aportaya.auditoria.aplicacion.CU07EjercerDerechos.EntradaDerechos;
import bo.aportaya.auditoria.aplicacion.CU07EjercerDerechos.MisDerechos;
import bo.aportaya.auditoria.aplicacion.ConsultarBitacora;
import bo.aportaya.auditoria.aplicacion.GestionarCatalogosOperativos;
import bo.aportaya.auditoria.dominio.LoQueSeConserva;
import bo.aportaya.auditoria.dominio.RespuestaFija;
import bo.aportaya.auditoria.dominio.SolicitudDeDatos;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** CU-07 en el borde: cada uno pide lo suyo, atiende solo quien tiene el permiso propio y borrar lleva dos personas. */
@PruebaWeb(AuditoriaController.class)
@Import(DerechosDeDatosWeb.class)
@MockitoBean(types = {GestionarCatalogosOperativos.class, ConsultarBitacora.class})
class DerechosControllerWebTest {

    private static final UUID ID = UUID.fromString("a0000000-0000-4000-8000-000000000002");
    private static final UUID TITULAR = UUID.fromString("a0000000-0000-4000-8000-00000000beef");
    private static final String CLAVE = "a0000000-0000-4000-8000-0000000000ff";
    private static final String DERECHOS = "/auditoria/derechos";
    private static final String MIOS = "/auditoria/mis-derechos";
    private static final String PEDIDO = "{\"tipo\":\"CANCELACION\",\"descripcion\":\"Quiero que borren mis datos\"}";
    private static final String BORRADO =
            "{\"ultimaActividad\":\"2026-01-15\",\"motivo\":\"Sin saldo ni deuda ni grupos\"}";
    private static final String RESPUESTA =
            "{\"respuesta\":\"CUENTA_CON_PENDIENTES\",\"notaInterna\":\"Tiene un grupo activo\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU07EjercerDerechos pedir;

    @MockitoBean
    private AtenderDerechosDeDatos atender;

    private static SolicitudDeDatos solicitud(String estado, Optional<SolicitudDeDatos.Borrado> borrado) {
        return new SolicitudDeDatos(
                ID,
                TITULAR,
                "CANCELACION",
                "Quiero que borren mis datos",
                estado,
                OffsetDateTime.parse("2027-01-15T23:59:59-04:00"),
                OffsetDateTime.parse("2026-12-24T12:00:00Z"),
                Optional.empty(),
                Optional.of("Nota interna sintetica"),
                Optional.empty(),
                Optional.of(LocalDate.parse("2026-01-15")),
                borrado);
    }

    private static Optional<SolicitudDeDatos.Borrado> propuesto(boolean confirmado) {
        var cuando = OffsetDateTime.parse("2026-12-24T13:00:00Z");
        return Optional.of(new SolicitudDeDatos.Borrado(
                Sesiones.USUARIO,
                cuando,
                "Sin saldo ni deuda ni grupos",
                confirmado ? Optional.of(cuando) : Optional.empty()));
    }

    private static RequestPostProcessor atiende(UUID quien) {
        return Sesiones.enSesion(quien, UUID.randomUUID(), "BACKOFFICE", "DERECHOS_DATOS_ATENDER");
    }

    private ResultActions enviar(String ruta, String cuerpo, RequestPostProcessor quien) throws Exception {
        return enviar(post(ruta), cuerpo, quien);
    }

    private ResultActions enviar(MockHttpServletRequestBuilder ruta, String cuerpo, RequestPostProcessor quien)
            throws Exception {
        var pedido = ruta.with(quien).header("Idempotency-Key", CLAVE);
        return mvc.perform(
                cuerpo == null
                        ? pedido
                        : pedido.contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    @Test
    @DisplayName("Correcto · la persona pide lo suyo: el titular sale del token, no del cuerpo")
    void pidoLoMio() throws Exception {
        when(pedir.ejecutar(any(), any(), any())).thenReturn(solicitud("RECIBIDA", Optional.empty()));
        enviar(MIOS, PEDIDO, Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("RECIBIDA"))
                .andExpect(jsonPath("$.respondemosHasta").exists());
        var entrada = ArgumentCaptor.forClass(EntradaDerechos.class);
        verify(pedir).ejecutar(entrada.capture(), eq(UUID.fromString(CLAVE)), any());
        assertThat(entrada.getValue().usuarioId()).isEqualTo(Sesiones.USUARIO);
        enviar(
                        MIOS,
                        PEDIDO.replace("{\"tipo\"", "{\"usuarioId\":\"" + TITULAR + "\",\"tipo\""),
                        Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName(
            "Límite · un borrado aprobado se ve como aprobado y en proceso, sin decir quienes firmaron ni que ya se hizo")
    void veoLoMio() throws Exception {
        when(pedir.mios(any()))
                .thenReturn(new MisDerechos(
                        15,
                        List.of(solicitud("EN_PROCESO", propuesto(true))),
                        List.of(new LoQueSeConserva(
                                "Tus movimientos y pagos", 15, List.of("Código de Comercio art. 52")))));
        mvc.perform(get(MIOS).with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pedidos[0].estado").value("EN_PROCESO"))
                .andExpect(jsonPath("$.pedidos[0].borradoAprobado").value(true))
                .andExpect(jsonPath("$.pedidos[0].respuesta").isEmpty())
                .andExpect(jsonPath("$.seConserva[0].anios").value(15))
                .andExpect(content().string(not(containsString(Sesiones.USUARIO.toString()))))
                .andExpect(content().string(not(containsString("Sin saldo ni deuda"))));
    }

    @ParameterizedTest(name = "400 · {0}")
    @ValueSource(strings = {"SUPRESION", "borrar", "", "ACCESO_TOTAL"})
    @DisplayName("Inválido · un derecho que el contrato no enumera no llega al caso de uso")
    void tipoFueraDelContrato(String tipo) throws Exception {
        enviar(MIOS, PEDIDO.replace("CANCELACION", tipo), Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                .andExpect(status().isBadRequest());
        enviar(
                        MIOS,
                        PEDIDO.replace("Quiero que borren mis datos", "borrar"),
                        Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(pedir);
    }

    @Test
    @DisplayName("Correcto · la cola enmascara a la persona y no trae lo que escribio; el detalle si")
    void colaYDetalle() throws Exception {
        when(atender.cola(eq(true), any(), anyInt(), any()))
                .thenReturn(new Pagina(List.of(solicitud("EN_PROCESO", propuesto(false))), Optional.empty()));
        mvc.perform(get(DERECHOS).with(atiende(Sesiones.OTRO_USUARIO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].titularEnmascarado").value("****beef"))
                .andExpect(jsonPath("$.items[0].esperaConfirmacion").value(true))
                .andExpect(content().string(not(containsString(TITULAR.toString()))))
                .andExpect(content().string(not(containsString("Quiero que borren"))));
        when(atender.abrir(eq(ID), any(), any()))
                .thenReturn(new Detalle(
                        solicitud("EN_PROCESO", propuesto(false)), false, true, List.of("pago (Norma)"), false));
        mvc.perform(get(DERECHOS + "/" + ID).with(atiende(Sesiones.USUARIO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.descripcion").value("Quiero que borren mis datos"))
                .andExpect(jsonPath("$.propuestoPorVos").value(true))
                .andExpect(jsonPath("$.borradoHabilitado").value(false))
                .andExpect(jsonPath("$.retenidoPorLey[0]").value("pago (Norma)"))
                .andExpect(jsonPath("$.esperaConfirmacion").value(true))
                .andExpect(jsonPath("$.notaInterna").value("Nota interna sintetica"))
                .andExpect(jsonPath("$.respuestasPosibles[0].respuesta").value("CUENTA_CON_PENDIENTES"))
                .andExpect(jsonPath("$.respuestasPosibles[0].texto").value(containsString("grupos activos")));
    }

    @Test
    @DisplayName(
            "reserva · quien trabaja aca y pidio lo suyo no ve la propuesta, ni su motivo, ni la nota; en la app tampoco")
    void loPropio() throws Exception {
        when(atender.abrir(eq(ID), any(), any()))
                .thenReturn(new Detalle(solicitud("EN_PROCESO", propuesto(false)), true, false, List.of(), true));
        when(atender.cola(eq(true), any(), anyInt(), any()))
                .thenReturn(new Pagina(List.of(solicitud("EN_PROCESO", propuesto(false))), Optional.empty()));
        when(pedir.mios(any()))
                .thenReturn(new CU07EjercerDerechos.MisDerechos(
                        15, List.of(solicitud("EN_PROCESO", propuesto(false))), List.of()));
        mvc.perform(get(DERECHOS + "/" + ID).with(atiende(TITULAR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.esperaConfirmacion").value(false))
                .andExpect(jsonPath("$.motivoDelBorrado").isEmpty())
                .andExpect(jsonPath("$.ultimaActividad").isEmpty())
                .andExpect(jsonPath("$.notaInterna").isEmpty())
                .andExpect(jsonPath("$.respuestasPosibles").isEmpty());
        mvc.perform(get(DERECHOS).with(atiende(TITULAR)))
                .andExpect(jsonPath("$.items[0].esperaConfirmacion").value(false));
        mvc.perform(get(MIOS).with(Sesiones.enSesion(TITULAR, UUID.randomUUID(), "PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Nota interna"))))
                .andExpect(content().string(not(containsString("Sin saldo ni deuda"))));
    }

    @Test
    @DisplayName("Correcto e inválido · otra persona confirma o descarta; quien propuso recibe AP-CU07-06")
    void segundaFirma() throws Exception {
        when(atender.propuestoPor(eq(ID), any())).thenReturn(Sesiones.USUARIO);
        when(atender.confirmarBorrado(eq(ID), any())).thenReturn(solicitud("EN_PROCESO", propuesto(true)));
        when(atender.descartarBorrado(eq(ID), any())).thenReturn(solicitud("EN_PROCESO", Optional.empty()));
        for (String acto : List.of("/borrado/confirmacion", "/borrado/descarte")) {
            enviar(DERECHOS + "/" + ID + acto, null, atiende(Sesiones.USUARIO))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.codigo").value("AP-CU07-06"));
        }
        verify(atender, never()).confirmarBorrado(any(), any());
        enviar(DERECHOS + "/" + ID + "/borrado/confirmacion", null, atiende(Sesiones.OTRO_USUARIO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("EN_PROCESO"))
                .andExpect(jsonPath("$.borradoAprobado").value(true));
        enviar(DERECHOS + "/" + ID + "/borrado/descarte", null, atiende(Sesiones.OTRO_USUARIO))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Correcto · contestar, proponer un borrado y abrir el pedido de otra persona")
    void actos() throws Exception {
        when(atender.responder(
                        eq(ID),
                        eq(RespuestaFija.CUENTA_CON_PENDIENTES),
                        eq(Optional.of("Tiene un grupo activo")),
                        any()))
                .thenReturn(solicitud("RECHAZADA", Optional.empty()));
        when(atender.proponerBorrado(eq(ID), any(), any(), any()))
                .thenReturn(solicitud("EN_PROCESO", propuesto(false)));
        when(pedir.ejecutar(any(), any(), any())).thenReturn(solicitud("RECIBIDA", Optional.empty()));
        enviar(DERECHOS + "/" + ID + "/respuesta", RESPUESTA, atiende(Sesiones.USUARIO))
                .andExpect(status().isOk());
        enviar(DERECHOS + "/" + ID + "/borrado", BORRADO, atiende(Sesiones.USUARIO))
                .andExpect(status().isOk());
        enviar(
                        DERECHOS,
                        PEDIDO.replace("{\"tipo\"", "{\"usuarioId\":\"" + TITULAR + "\",\"tipo\""),
                        atiende(Sesiones.USUARIO))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("RECIBIDA"))
                .andExpect(jsonPath("$.datosRetenidosPorLey").isEmpty());
        enviar(
                        DERECHOS + "/" + ID + "/respuesta",
                        "{\"respuesta\":\"Tranquilo, nadie te esta revisando\"}",
                        atiende(Sesiones.USUARIO))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName(
            "Inválido · 401 sin token, 403 sin el permiso propio (tampoco con DATOS_SENSIBLES_LEER), y nadie llega al caso de uso")
    void sinPermiso() throws Exception {
        for (var sesion : List.of(
                Sesiones.como("PARTICIPANTE", "PARTICIPANTE"),
                Sesiones.como("BACKOFFICE", "DATOS_SENSIBLES_LEER"),
                Sesiones.como("BACKOFFICE", "AUDITORIA_LEER"),
                Sesiones.sinPermisos())) {
            enviar(post(DERECHOS), PEDIDO, sesion).andExpect(status().isForbidden());
            enviar(post(DERECHOS + "/" + ID + "/respuesta"), RESPUESTA, sesion).andExpect(status().isForbidden());
            enviar(post(DERECHOS + "/" + ID + "/borrado"), BORRADO, sesion).andExpect(status().isForbidden());
            enviar(post(DERECHOS + "/" + ID + "/borrado/confirmacion"), null, sesion)
                    .andExpect(status().isForbidden());
            enviar(post(DERECHOS + "/" + ID + "/borrado/descarte"), null, sesion)
                    .andExpect(status().isForbidden());
            mvc.perform(get(DERECHOS).with(sesion)).andExpect(status().isForbidden());
            mvc.perform(get(DERECHOS + "/" + ID).with(sesion)).andExpect(status().isForbidden());
        }
        mvc.perform(get(DERECHOS)).andExpect(status().isUnauthorized());
        mvc.perform(get(MIOS)).andExpect(status().isUnauthorized());
        mvc.perform(get(MIOS).with(Sesiones.como("BACKOFFICE", "DERECHOS_DATOS_ATENDER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(atender, pedir);
    }
}
