package bo.aportaya.notificaciones.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.notificaciones.aplicacion.ConsultarMensajeria;
import bo.aportaya.notificaciones.dominio.PlataformaDeMensajeria;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Sistemas › Proveedores y Webhooks de notificaciones en HTTP: forma, lo que no sale, 400 y 403. */
@PruebaWeb(NotificacionesController.class)
class PlataformaDeMensajeriaWebTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.RevisarPlantillas revisarPlantillas;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.ConsultarEstadoDeLaMensajeria estadoDeLaMensajeria;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.DarDeAltaProveedorDeMensajeria altaDeProveedor;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.ConsultarOperacionDeProveedores operacionDeProveedores;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.GobernarProveedores gobernarProveedores;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.VigilarAlarmas vigilarAlarmas;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.GestionarCanalPush gestionarCanalPush;

    @MockitoBean
    private ConsultarMensajeria mensajeria;

    // Comparten controlador; no se llaman aca.
    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.SolicitarAviso avisos;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.ConsultarSupresion supresiones;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.CU82ProcesarRespuesta cu82;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.GestionarAvisosInternos gestionarAvisosInternos;

    private static final UUID ID = UUID.fromString("00000000-0000-4000-8000-000000000001");

    @Test
    @DisplayName("correcto · proveedores con salud en texto exacto, sin credenciales ni costo")
    void proveedores() throws Exception {
        when(mensajeria.proveedores(any()))
                .thenReturn(List.of(new PlataformaDeMensajeria.Proveedor(
                        ID, "SMSB", "SMS Bolivia", "SMS", true, 1, new BigDecimal("97.50"))));
        mvc.perform(get("/notificaciones/proveedores").with(Sesiones.como("ADMIN_PLATAFORMA", "TABLERO_SISTEMAS_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].saludPorcentaje").value("97.50"))
                .andExpect(jsonPath("$[0].costoPorMensaje").doesNotExist())
                .andExpect(jsonPath("$[0].referenciaCredenciales").doesNotExist());
    }

    @Test
    @DisplayName("correcto · acuses sin payload; sin error no trae codigoError; limite por omision 50")
    void acuses() throws Exception {
        var t = OffsetDateTime.parse("2026-10-29T10:00:00Z");
        when(mensajeria.eventosDeEntrega(eq(50), any()))
                .thenReturn(List.of(new PlataformaDeMensajeria.EventoDeEntrega(
                        ID, "SMSB", "SMS", "ENTREGADO", t, t, Optional.empty())));
        mvc.perform(get("/notificaciones/webhooks-recibidos")
                        .with(Sesiones.como("AUDITOR_INTERNO", "TABLERO_SISTEMAS_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].tipoEvento").value("ENTREGADO"))
                .andExpect(jsonPath("$[0].codigoError").doesNotExist())
                .andExpect(jsonPath("$[0].payloadCrudo").doesNotExist());
    }

    @Test
    @DisplayName("invalido y autorizacion · limite 0 es 400; con un permiso de grupos es 403; nunca se consulta")
    void rechazos() throws Exception {
        mvc.perform(get("/notificaciones/proveedores").with(Sesiones.como("CONTABILIDAD", "AUDITORIA_LEER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/notificaciones/webhooks-recibidos").with(Sesiones.como("CONTABILIDAD", "AUDITORIA_LEER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/notificaciones/webhooks-recibidos?limite=0")
                        .with(Sesiones.como("ADMIN_PLATAFORMA", "TABLERO_SISTEMAS_VER")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/notificaciones/proveedores").with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(mensajeria);
    }

    private static final String CAMBIO = "/notificaciones/proveedores/" + ID + "/cambios";
    private static final String CUERPO =
            "{\"accion\":\"APAGAR\",\"motivo\":\"Mantenimiento programado\",\"evidenciaMfa\":\"x.y.z\"}";

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder con(
            String ruta, String cuerpo) {
        return org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(ruta)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    @Test
    @DisplayName("proveedores · el cargo sin el permiso de proponer no propone un cambio: 403")
    void proponerSinElPermisoEsProhibido() throws Exception {
        mvc.perform(con(CAMBIO, "{}").with(Sesiones.como("ADMIN_PLATAFORMA"))).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("operacion · lo que no se midio no viene en la respuesta: ni cero ni null")
    void operacionSinMedicion() throws Exception {
        when(operacionDeProveedores.consultar(any()))
                .thenReturn(new bo.aportaya.notificaciones.aplicacion.ConsultarOperacionDeProveedores.Operacion(
                        false,
                        OffsetDateTime.parse("2026-12-01T00:00:00Z"),
                        Optional.empty(),
                        List.of(new bo.aportaya.notificaciones.aplicacion.ConsultarOperacionDeProveedores.Fila(
                                ID,
                                bo.aportaya.notificaciones.dominio.AdaptadorEnUso.SIMULADO,
                                true,
                                bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.EncendidoPor.OPERADORES,
                                true,
                                bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Medicion.NINGUNA,
                                bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Consumo.NADA))));
        mvc.perform(get("/notificaciones/proveedores/operacion")
                        .with(Sesiones.como("ADMIN_PLATAFORMA", "TABLERO_SISTEMAS_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.metricasDisponibles").value(false))
                .andExpect(jsonPath("$.proveedores[0].adaptadorReal").value(false))
                .andExpect(jsonPath("$.proveedores[0].latenciaP95Ms").doesNotExist())
                .andExpect(jsonPath("$.proveedores[0].errorPorcentaje").doesNotExist());
    }

    @Test
    @DisplayName("rechaza: sin sesion es 401; quien solo mira tableros no propone, aprueba ni rechaza (403)")
    void soloAdminCambiaProveedores() throws Exception {
        String uno = "/notificaciones/proveedores/cambios/" + ID;
        for (var ruta : List.of(
                List.of(CAMBIO, CUERPO),
                List.of(uno + "/aprobacion", "{\"evidenciaMfa\":\"x.y.z\"}"),
                List.of(uno + "/rechazo", "{\"motivo\":\"no va\"}"))) {
            mvc.perform(con(ruta.get(0), ruta.get(1))).andExpect(status().isUnauthorized());
            mvc.perform(con(ruta.get(0), ruta.get(1))
                            .with(Sesiones.como("AUDITOR_INTERNO", "AUDITORIA_LEER", "TABLERO_SISTEMAS_VER")))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get("/notificaciones/proveedores/operacion")
                        .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/notificaciones/proveedores/cambios").with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(gobernarProveedores, operacionDeProveedores);
    }

    @Test
    @DisplayName("rechaza: motivo vacio o corto, prioridad fuera de rango, accion ajena o un campo de mas es 400")
    void cuerposInvalidos() throws Exception {
        for (String malo : List.of(
                CUERPO.replace("Mantenimiento programado", "          "),
                CUERPO.replace("Mantenimiento programado", "corto"),
                CUERPO.replace("APAGAR", "BORRAR"),
                CUERPO.replace("\"motivo\"", "\"prioridad\":101,\"motivo\""),
                CUERPO.replace("\"motivo\"", "\"aprobadoPor\":\"" + ID + "\",\"motivo\""))) {
            mvc.perform(con(CAMBIO, malo).with(Sesiones.como("ADMIN_PLATAFORMA", "PROVEEDOR_MENSAJERIA_PROPONER")))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(gobernarProveedores);
    }
}
