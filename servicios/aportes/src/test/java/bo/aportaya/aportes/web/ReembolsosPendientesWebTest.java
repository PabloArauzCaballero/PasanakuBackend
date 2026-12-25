package bo.aportaya.aportes.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago;
import bo.aportaya.aportes.aplicacion.CU99ActivarProveedor;
import bo.aportaya.aportes.aplicacion.CU99EnrutarProveedor;
import bo.aportaya.aportes.aplicacion.ConsultarPlataformaDePagos;
import bo.aportaya.aportes.aplicacion.ReembolsosPendientes;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-19 · los reembolsos que esperan a la segunda persona. */
@PruebaWeb(PagosController.class)
class ReembolsosPendientesWebTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU19ReembolsarPago cu19;

    @MockitoBean
    private ConsultarPlataformaDePagos consultarPlataforma;

    @MockitoBean
    private CU99EnrutarProveedor cu99;

    @MockitoBean
    private CU99ActivarProveedor activacion;

    @MockitoBean
    private CU100RecibirWebhookPasarela cu100;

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
}
