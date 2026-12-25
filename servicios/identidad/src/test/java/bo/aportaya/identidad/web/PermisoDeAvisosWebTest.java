package bo.aportaya.identidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.CU181PermitirAvisosComerciales;
import bo.aportaya.identidad.aplicacion.CU181PermitirAvisosComerciales.Permiso;
import bo.aportaya.identidad.dominio.TextoDePermisoDeAvisos;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** CU-181 · el contrato del permiso propio de avisos comerciales y su matriz negativa. */
@PruebaWeb(IdentidadController.class)
@ConDoblesDeIdentidadApi
class PermisoDeAvisosWebTest {

    private static final String RUTA = "/identidad/permiso-de-avisos";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private CU181PermitirAvisosComerciales avisos;

    private static MockHttpServletRequestBuilder permitir(String cuerpo) {
        return put(RUTA)
                .header("Idempotency-Key", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    @Test
    @DisplayName("200: apagado por omision, con el texto y su version; `desde` no viaja")
    void apagado() throws Exception {
        when(avisos.ver(any())).thenReturn(new Permiso(Optional.empty()));
        mvc.perform(get(RUTA).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.otorgado").value(false))
                .andExpect(jsonPath("$.texto").value(TextoDePermisoDeAvisos.TEXTO))
                .andExpect(jsonPath("$.versionTexto").value("1"))
                .andExpect(jsonPath("$.desde").doesNotExist());
    }

    @Test
    @DisplayName("200: permitir y retirar; retirar no pide cuerpo ni clave")
    void decidir() throws Exception {
        when(avisos.permitir(eq("1"), any(), any(), any()))
                .thenReturn(new Permiso(Optional.of(OffsetDateTime.parse("2026-12-25T15:00:00Z"))));
        when(avisos.retirar(any())).thenReturn(new Permiso(Optional.empty()));
        mvc.perform(permitir("{\"versionTexto\":\"1\"}").with(Sesiones.como("PARTICIPANTE")))
                .andExpect(jsonPath("$.otorgado").value(true));
        mvc.perform(delete(RUTA).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.otorgado").value(false));
    }

    @Test
    @DisplayName("400: sin la version, o queriendo decidir por otra persona")
    void invalido() throws Exception {
        for (String cuerpo : List.of("{}", "{\"versionTexto\":\"1\",\"usuarioId\":\"" + UUID.randomUUID() + "\"}")) {
            mvc.perform(permitir(cuerpo).with(Sesiones.como("PARTICIPANTE"))).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(avisos);
    }

    @Test
    @DisplayName("401 sin sesion y 403 sin ser participante, en las tres")
    void negativa() throws Exception {
        for (var pedido : List.of(get(RUTA), permitir("{\"versionTexto\":\"1\"}"), delete(RUTA))) {
            mvc.perform(pedido).andExpect(status().isUnauthorized());
        }
        for (var pedido : List.of(get(RUTA), permitir("{\"versionTexto\":\"1\"}"), delete(RUTA))) {
            mvc.perform(pedido.with(Sesiones.como("OPERADOR", "PUSH_CAMPANA_GESTIONAR")))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(avisos);
    }
}
