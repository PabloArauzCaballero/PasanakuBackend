package bo.aportaya.tarifas.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.tarifas.aplicacion.CU30CotizarComision;
import bo.aportaya.tarifas.aplicacion.CU31DevengarComision;
import bo.aportaya.tarifas.aplicacion.CU33DevolverComision;
import bo.aportaya.tarifas.aplicacion.CU33RechazarDevolucion;
import bo.aportaya.tarifas.aplicacion.DevolucionesPendientes;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-33 · lo que espera la segunda firma y su otra salida: quien entra y con que cuerpo. */
@PruebaWeb(ComisionesController.class)
class DevolucionesPorAutorizarWebTest {

    @Autowired
    private MockMvc mvc;

    // Los demas del controlador: aca no se usan.
    @MockitoBean
    private CU30CotizarComision cU30CotizarComision;

    @MockitoBean
    private CU31DevengarComision cU31DevengarComision;

    @MockitoBean
    private CU33DevolverComision cU33DevolverComision;

    @MockitoBean
    private DevolucionesPendientes pendientes;

    @Test
    @DisplayName("pendientes: con REVERSO_AUTORIZAR 200; sin el 403, sin token 401; limite o cursor malos 400")
    void pendientes() throws Exception {
        var ruta = "/comisiones/devoluciones/pendientes";
        var conPermiso = Sesiones.como("RESPONSABLE_RIESGOS", "REVERSO_AUTORIZAR");
        mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        mvc.perform(get(ruta).with(Sesiones.como("AUDITOR", "AUDITORIA_LEER"))).andExpect(status().isForbidden());
        for (String malo : new String[] {"?limite=101", "?limite=0", "?despuesDe=2026-12-25T10:00:00Z"}) {
            mvc.perform(get(ruta + malo).with(conPermiso)).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(pendientes);

        when(pendientes.listar(isNull(), isNull(), eq(25), any()))
                .thenReturn(new DevolucionesPendientes.Pagina(List.of(), false));
        mvc.perform(get(ruta).with(conPermiso))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @MockitoBean
    private CU33RechazarDevolucion rechazar;

    @Test
    @DisplayName("rechazo: 204 con el permiso; sin token 401, sin permiso 403, motivo corto o campo de mas 400")
    void rechazo() throws Exception {
        var id = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
        var bien = "{\"motivo\":\"No corresponde: estaba bien cobrado.\"}";
        var conPermiso =
                Sesiones.enSesion(Sesiones.USUARIO, UUID.randomUUID(), "RESPONSABLE_RIESGOS", "REVERSO_AUTORIZAR");
        mvc.perform(post("/comisiones/devoluciones/{id}/rechazo", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bien))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/comisiones/devoluciones/{id}/rechazo", id)
                        .with(Sesiones.como("AUDITOR", "AUDITORIA_LEER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bien))
                .andExpect(status().isForbidden());
        for (String mal : new String[] {"{\"motivo\":\"no va\"}", bien.replace("}", ",\"autorizadaPor\":\"x\"}")}) {
            mvc.perform(post("/comisiones/devoluciones/{id}/rechazo", id)
                            .with(conPermiso)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(mal))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(rechazar);
        mvc.perform(post("/comisiones/devoluciones/{id}/rechazo", id)
                        .with(conPermiso)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bien))
                .andExpect(status().isNoContent());
    }
}
