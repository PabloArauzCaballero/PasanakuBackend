package bo.aportaya.nucleofinanciero.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/**
 * F1.L1.M03 · CU-14 con cuatro ojos reales (P-13, R-BIL-27): la persona A pide el reverso y solo otra
 * persona, con su propio token, lo autoriza. Ningun autorizador viaja en el cuerpo.
 */
@PruebaWeb(value = BilleteraController.class)
@org.springframework.context.annotation.Import(FondeoDeLaBilletera.class)
@org.springframework.test.context.bean.override.mockito.MockitoBean(
        types = bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado.class)
class ReversoCuatroOjosWebTest extends BaseDeOperacionesWeb {

    private static final UUID SOLICITUD = UUID.fromString("eeeeeeee-0000-4000-8000-0000000000a1");
    private static final UUID PIDE = Sesiones.USUARIO;
    private static final UUID AUTORIZA = Sesiones.OTRO_USUARIO;
    private static final String CUERPO =
            """
            {"transaccionOriginalId":"eeeeeeee-0000-4000-8000-000000000002",
             "tipo":"ERROR_OPERATIVO",
             "motivo":"El proveedor cobro dos veces la misma orden"}
            """;

    private void pendienteDe(UUID solicitante) {
        when(cu14.verSolicitud(eq(SOLICITUD), any()))
                .thenReturn(new CU14ReversarTransaccion.PorAutorizar(solicitante, UUID.randomUUID()));
    }

    private org.springframework.test.web.servlet.ResultActions autorizar(
            org.springframework.test.web.servlet.request.RequestPostProcessor quien) throws Exception {
        return mvc.perform(
                post("/billetera/reversos/{id}/autorizacion", SOLICITUD).with(quien));
    }

    @Test
    @DisplayName("un autorizador en el cuerpo se rechaza como campo no declarado (400) y no se registra nada")
    void autorizadorEnElCuerpo() throws Exception {
        mvc.perform(post("/billetera/reversos")
                        .with(Sesiones.enSesion(PIDE, UUID.randomUUID(), "SOPORTE", "REVERSO_SOLICITAR"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO.replace("\"tipo\"", "\"autorizadaPor\":\"" + AUTORIZA + "\",\n \"tipo\"")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu14);
    }

    @Test
    @DisplayName("correcto: otra persona, con su token, autoriza la solicitud y el reverso se ejecuta (201)")
    void otraPersonaAutoriza() throws Exception {
        pendienteDe(PIDE);
        when(cu14.autorizar(eq(SOLICITUD), any(), any()))
                .thenReturn(new CU14ReversarTransaccion.SalidaReverso(UUID.randomUUID(), UUID.randomUUID(), false));

        autorizar(Sesiones.enSesion(AUTORIZA, UUID.randomUUID(), "RESPONSABLE_RIESGOS", "REVERSO_AUTORIZAR"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.generaObligacionDeRestitucion").value(false));
        verify(cu14).autorizar(eq(SOLICITUD), any(), any());
    }

    @Test
    @DisplayName("invalido: quien pidio no autoriza su propia solicitud, ni desde otra sesion (422 AP-CU14-02)")
    void mismaPersonaNoAutoriza() throws Exception {
        pendienteDe(PIDE);
        autorizar(Sesiones.enSesion(PIDE, UUID.randomUUID(), "RESPONSABLE_RIESGOS", "REVERSO_AUTORIZAR"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU14-02"));
        verify(cu14, never()).autorizar(any(), any(), any());
    }

    @Test
    @DisplayName("invalido: sin REVERSO_AUTORIZAR no se autoriza (403)")
    void sinPermiso() throws Exception {
        autorizar(Sesiones.enSesion(AUTORIZA, UUID.randomUUID(), "PARTICIPANTE", "BILLETERA_OPERAR"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu14);
    }

    @Test
    @DisplayName("invalido: sin token no se autoriza (401)")
    void sinToken() throws Exception {
        mvc.perform(post("/billetera/reversos/{id}/autorizacion", SOLICITUD)).andExpect(status().isUnauthorized());
        verifyNoInteractions(cu14);
    }

    @Test
    @DisplayName("invalido: un token sin sesion (servicio o step-up) no firma (401)")
    void tokenSinSesion() throws Exception {
        pendienteDe(PIDE);
        autorizar(Sesiones.de(AUTORIZA, "RESPONSABLE_RIESGOS", "REVERSO_AUTORIZAR"))
                .andExpect(status().isUnauthorized());
        verify(cu14, never()).autorizar(any(), any(), any());
    }

    @Test
    @DisplayName("limite: autorizar de nuevo una solicitud ya ejecutada responde 422 y no ejecuta otra vez")
    void segundaAutorizacion() throws Exception {
        pendienteDe(PIDE);
        when(cu14.autorizar(eq(SOLICITUD), any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(14, 5), "Esa solicitud de reverso ya fue resuelta."));
        autorizar(Sesiones.enSesion(AUTORIZA, UUID.randomUUID(), "RESPONSABLE_RIESGOS", "REVERSO_AUTORIZAR"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU14-05"));
    }

    @Test
    @DisplayName("rechazar: con el permiso 200 y RECHAZADA; sin permiso 403, sin token 401 y sin motivo suficiente 400")
    void rechazar() throws Exception {
        String cuerpo = "{\"motivo\":\"No corresponde: el cobro estaba bien hecho.\"}";
        var conPermiso = Sesiones.enSesion(AUTORIZA, UUID.randomUUID(), "RESPONSABLE_RIESGOS", "REVERSO_AUTORIZAR");
        pendienteDe(PIDE);

        mvc.perform(post("/billetera/reversos/{id}/rechazo", SOLICITUD)
                        .contentType("application/json")
                        .content(cuerpo))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/billetera/reversos/{id}/rechazo", SOLICITUD)
                        .contentType("application/json")
                        .content(cuerpo)
                        .with(Sesiones.enSesion(AUTORIZA, UUID.randomUUID(), "PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/billetera/reversos/{id}/rechazo", SOLICITUD)
                        .contentType("application/json")
                        .content("{\"motivo\":\"no va\"}")
                        .with(conPermiso))
                .andExpect(status().isBadRequest());
        org.mockito.Mockito.verifyNoInteractions(rechazarReverso);

        mvc.perform(post("/billetera/reversos/{id}/rechazo", SOLICITUD)
                        .contentType("application/json")
                        .content(cuerpo)
                        .with(conPermiso))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("RECHAZADA"));
        verify(rechazarReverso).rechazar(eq(SOLICITUD), any(), any(), any());
    }

    @Test
    @DisplayName(
            "rechazar con REVERSO_SOLICITAR: la propia 200; la ajena 403 AP-SEG-01 y no se toca; quien autoriza, la ajena 200")
    void retirarLaPropia() throws Exception {
        var ruta = "/billetera/reversos/{id}/rechazo";
        String cuerpo = "{\"motivo\":\"La pedi por error sobre otro cobro.\"}";
        pendienteDe(PIDE);

        mvc.perform(post(ruta, SOLICITUD)
                        .contentType("application/json")
                        .content(cuerpo)
                        .with(Sesiones.enSesion(AUTORIZA, UUID.randomUUID(), "BACKOFFICE", "REVERSO_SOLICITAR")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-SEG-01"));
        org.mockito.Mockito.verifyNoInteractions(rechazarReverso);

        mvc.perform(post(ruta, SOLICITUD)
                        .contentType("application/json")
                        .content(cuerpo)
                        .with(Sesiones.enSesion(PIDE, UUID.randomUUID(), "BACKOFFICE", "REVERSO_SOLICITAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("RECHAZADA"));
        mvc.perform(post(ruta, SOLICITUD)
                        .contentType("application/json")
                        .content(cuerpo)
                        .with(Sesiones.enSesion(AUTORIZA, UUID.randomUUID(), "BACKOFFICE", "REVERSO_AUTORIZAR")))
                .andExpect(status().isOk());
        verify(rechazarReverso, org.mockito.Mockito.times(2)).rechazar(eq(SOLICITUD), any(), any(), any());
    }

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private bo.aportaya.nucleofinanciero.aplicacion.ReversosPendientes pendientes;

    @Test
    @DisplayName("pendientes: con el permiso 200; sin permiso 403, sin token 401 y con un limite fuera de rango 400")
    void pendientes() throws Exception {
        var ruta = "/billetera/reversos/pendientes";
        var conPermiso = Sesiones.enSesion(AUTORIZA, UUID.randomUUID(), "RESPONSABLE_RIESGOS", "REVERSO_AUTORIZAR");
        mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        mvc.perform(get(ruta).with(Sesiones.enSesion(AUTORIZA, UUID.randomUUID(), "AUDITOR", "AUDITORIA_LEER")))
                .andExpect(status().isForbidden());
        mvc.perform(get(ruta + "?limite=101").with(conPermiso)).andExpect(status().isBadRequest());
        verifyNoInteractions(pendientes);

        when(pendientes.listar(any(), any(), eq(25), any()))
                .thenReturn(new bo.aportaya.nucleofinanciero.aplicacion.ReversosPendientes.Pagina(
                        java.util.List.of(), false));
        mvc.perform(get(ruta).with(conPermiso))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    @DisplayName(
            "pedir: con REVERSO_SOLICITAR 201; ese permiso no autoriza (403), y quien solo autoriza o solo lee no pide (403)")
    void pedirSinPoderAutorizar() throws Exception {
        when(cu14.solicitar(any(), any(), any()))
                .thenReturn(new CU14ReversarTransaccion.SalidaSolicitud(SOLICITUD, "SOLICITADA"));
        var contador = Sesiones.enSesion(PIDE, UUID.randomUUID(), "BACKOFFICE", "REVERSO_SOLICITAR");
        var pedido = post("/billetera/reversos")
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(CUERPO);

        mvc.perform(pedido.with(contador)).andExpect(status().isCreated());

        autorizar(Sesiones.enSesion(AUTORIZA, UUID.randomUUID(), "BACKOFFICE", "REVERSO_SOLICITAR"))
                .andExpect(status().isForbidden());
        for (String ajeno : new String[] {"CONTABILIDAD_LIBRO_LEER", "REVERSO_AUTORIZAR"}) {
            mvc.perform(post("/billetera/reversos")
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(CUERPO)
                            .with(Sesiones.enSesion(PIDE, UUID.randomUUID(), "BACKOFFICE", ajeno)))
                    .andExpect(status().isForbidden());
        }
        verify(cu14, never()).autorizar(any(), any(), any());
        verify(cu14).solicitar(any(), any(), any());
    }

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private bo.aportaya.nucleofinanciero.aplicacion.SolicitudesDeReverso solicitudes;

    @Test
    @DisplayName(
            "solicitudes: con el permiso del libro 200; sin permiso 403, sin token 401 y con un limite fuera de rango 400")
    void solicitudes() throws Exception {
        var ruta = "/billetera/reversos";
        var contador = Sesiones.enSesion(PIDE, UUID.randomUUID(), "BACKOFFICE", "CONTABILIDAD_LIBRO_LEER");
        mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        mvc.perform(get(ruta).with(Sesiones.enSesion(PIDE, UUID.randomUUID(), "BACKOFFICE", "REVERSO_AUTORIZAR")))
                .andExpect(status().isForbidden());
        mvc.perform(get(ruta + "?limite=101").with(contador)).andExpect(status().isBadRequest());
        verifyNoInteractions(solicitudes);

        when(solicitudes.listar(any(), any(), any(), eq(25), any(), any()))
                .thenReturn(new bo.aportaya.nucleofinanciero.aplicacion.SolicitudesDeReverso.Pagina(
                        java.util.List.of(), false));
        mvc.perform(get(ruta).with(contador))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }
}
