package bo.aportaya.aportes.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela;
import bo.aportaya.aportes.aplicacion.CU19RechazarReembolso;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago;
import bo.aportaya.aportes.aplicacion.CU99EnrutarProveedor;
import bo.aportaya.aportes.aplicacion.ConsultarPlataformaDePagos;
import bo.aportaya.aportes.aplicacion.ListarReembolsos;
import bo.aportaya.aportes.aplicacion.ReembolsosPendientes;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-19 · lo que espera la segunda firma y su otra salida: quien entra y con que cuerpo. */
@PruebaWeb(PagosController.class)
class ReembolsosPorAutorizarWebTest {

    @Autowired
    private MockMvc mvc;

    // Los demas del controlador: aca no se usan.
    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU99ActivarProveedor activarProveedor;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU173ResolverPagoSinAplicar resolverPagoSinAplicar;

    @MockitoBean
    private CU19ReembolsarPago cU19ReembolsarPago;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU19AprobarReembolso aprobacion;

    @MockitoBean
    private CU99EnrutarProveedor cU99EnrutarProveedor;

    @MockitoBean
    private CU100RecibirWebhookPasarela cU100RecibirWebhookPasarela;

    @MockitoBean
    private ConsultarPlataformaDePagos consultarPlataformaDePagos;

    @MockitoBean
    private ReembolsosPendientes pendientes;

    @Test
    @DisplayName("pendientes: con REVERSO_AUTORIZAR 200; sin el 403, sin token 401; limite o cursor malos 400")
    void pendientes() throws Exception {
        var ruta = "/pagos/reembolsos/pendientes";
        var conPermiso = Sesiones.como("RESPONSABLE_RIESGOS", "REVERSO_AUTORIZAR");
        mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        mvc.perform(get(ruta).with(Sesiones.como("AUDITOR", "AUDITORIA_LEER"))).andExpect(status().isForbidden());
        for (String malo : new String[] {"?limite=101", "?limite=0", "?despuesDe=2026-12-25T10:00:00Z"}) {
            mvc.perform(get(ruta + malo).with(conPermiso)).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(pendientes);

        when(pendientes.listar(isNull(), isNull(), eq(25), any()))
                .thenReturn(new ReembolsosPendientes.Pagina(List.of(), false));
        mvc.perform(get(ruta).with(conPermiso))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @MockitoBean
    private CU19RechazarReembolso rechazar;

    @Test
    @DisplayName("rechazo: 204 con el permiso; sin token 401, sin permiso 403, motivo corto o campo de mas 400")
    void rechazo() throws Exception {
        var id = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
        var bien = "{\"motivo\":\"No corresponde: estaba bien cobrado.\"}";
        var conPermiso =
                Sesiones.enSesion(Sesiones.USUARIO, UUID.randomUUID(), "RESPONSABLE_RIESGOS", "REVERSO_AUTORIZAR");
        mvc.perform(post("/pagos/reembolsos/{id}/rechazo", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bien))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/pagos/reembolsos/{id}/rechazo", id)
                        .with(Sesiones.como("AUDITOR", "AUDITORIA_LEER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bien))
                .andExpect(status().isForbidden());
        for (String mal : new String[] {"{\"motivo\":\"no va\"}", bien.replace("}", ",\"autorizadaPor\":\"x\"}")}) {
            mvc.perform(post("/pagos/reembolsos/{id}/rechazo", id)
                            .with(conPermiso)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(mal))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(rechazar);
        mvc.perform(post("/pagos/reembolsos/{id}/rechazo", id)
                        .with(conPermiso)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bien))
                .andExpect(status().isNoContent());
        verify(rechazar).rechazar(any(), any(), eq(true), any());
        // Un participante entra a retirar el suyo, y el caso de uso se entera de que no es del cargo.
        mvc.perform(post("/pagos/reembolsos/{id}/rechazo", id)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bien))
                .andExpect(status().isNoContent());
        verify(rechazar).rechazar(any(), any(), eq(false), any());
    }

    @Test
    @DisplayName("aprobar: a quien paga o es titular de la cuota se le contesta 422 AP-CU19-09")
    void tieneParte() throws Exception {
        when(aprobacion.aprobar(any(), any()))
                .thenThrow(new bo.aportaya.plataforma.dominio.ErrorDeNegocio(
                        bo.aportaya.plataforma.dominio.CodigoError.de(19, 9), "Esa cuota es tuya."));
        mvc.perform(post("/pagos/reembolsos/{id}/aprobacion", UUID.randomUUID())
                        .with(Sesiones.como("RESPONSABLE_RIESGOS", "REVERSO_AUTORIZAR"))
                        .header("Idempotency-Key", UUID.randomUUID()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU19-09"));
    }

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.ReembolsosPorDevolver porDevolver;

    @Test
    @DisplayName(
            "por devolver: Tesoreria y Auditoria ven importe y cursor; participante 403, sin token 401, cursor a medias 400")
    void porDevolver() throws Exception {
        var ruta = "/pagos/reembolsos/por-devolver";
        var id = UUID.fromString("00000000-0000-4000-8000-0000000000bb");
        var tesoreria = Sesiones.como("TESORERIA", "TESORERIA_OPERAR");
        mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        mvc.perform(get(ruta).with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isForbidden());
        for (String malo : new String[] {"?limite=101", "?despuesDeId=" + id}) {
            mvc.perform(get(ruta + malo).with(tesoreria)).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(porDevolver);

        var hora = java.time.OffsetDateTime.parse("2026-12-25T10:00:00Z");
        var fila = new bo.aportaya.aportes.dominio.PorDevolver(
                id, id, "QR_INTEROPERABLE", new java.math.BigDecimal("200.00"), "BOB", "DUPLICADO", hora);
        when(porDevolver.listar(isNull(), isNull(), eq(25), any()))
                .thenReturn(new bo.aportaya.aportes.aplicacion.ReembolsosPorDevolver.Pagina(List.of(fila), true));
        for (var quien : List.of(tesoreria, Sesiones.como("AUDITOR", "AUDITORIA_LEER"))) {
            mvc.perform(get(ruta).with(quien))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[0].monto.monto").value("200.00"))
                    .andExpect(jsonPath("$.proximoDespuesDeId").value(id.toString()));
        }
    }

    @MockitoBean
    private ListarReembolsos reembolsos;

    @Test
    @DisplayName("listado: con el permiso del libro 200; sin el 403, sin token 401; limite, estado o cursor malos 400")
    void listado() throws Exception {
        var ruta = "/pagos/reembolsos";
        var contador = Sesiones.como("BACKOFFICE", "CONTABILIDAD_LIBRO_LEER");
        mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        for (String permiso : new String[] {"REVERSO_AUTORIZAR", "AUDITORIA_LEER"}) {
            mvc.perform(get(ruta).with(Sesiones.como("BACKOFFICE", permiso))).andExpect(status().isForbidden());
        }
        mvc.perform(get(ruta).with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isForbidden());
        for (String malo :
                new String[] {"?limite=101", "?limite=0", "?estado=INVENTADO", "?antesDe=2026-12-25T10:00:00Z"}) {
            mvc.perform(get(ruta + malo).with(contador)).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(reembolsos);

        when(reembolsos.listar(eq("RECHAZADO"), isNull(), isNull(), eq(25), any(), any()))
                .thenReturn(new ListarReembolsos.Pagina(List.of(), false));
        mvc.perform(get(ruta + "?estado=RECHAZADO").with(contador))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }
}
