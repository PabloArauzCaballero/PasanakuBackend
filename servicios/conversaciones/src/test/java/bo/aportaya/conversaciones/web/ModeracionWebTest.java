package bo.aportaya.conversaciones.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.conversaciones.aplicacion.chat.CU158Denuncias;
import bo.aportaya.conversaciones.aplicacion.chat.Vistas;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-158 por HTTP: denunciar (201, 409, 422, 404), listar y resolver solo con CONVERSACIONES_MODERAR (403 sin el),
 * 409 AP-CU158-03 y 400 sin motivo. El caso de uso es un doble; la base la prueba CU158DenunciasTest.
 */
@PruebaWeb(ConversacionesController.class)
class ModeracionWebTest {

    static final UUID C = UUID.fromString("c1580000-0000-4000-8000-0000000000a1");
    static final UUID M = UUID.fromString("c1580000-0000-4000-8000-0000000000b1");
    static final UUID D = UUID.fromString("c1580000-0000-4000-8000-0000000000c1");
    static final OffsetDateTime EN = OffsetDateTime.of(2026, 12, 5, 12, 0, 0, 0, ZoneOffset.UTC);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU158Denuncias cu158;

    static Vistas.VistaDenuncia denuncia(String estado) {
        return new Vistas.VistaDenuncia(D, M, "ACOSO", estado, EN, "ABIERTA".equals(estado) ? null : EN);
    }

    @Test
    @DisplayName("denunciar: 201 ABIERTA; 409 AP-CU158-02; 422 AP-CU158-01; 404 ajena; 400 con un motivo invalido")
    void denunciar() throws Exception {
        when(cu158.denunciar(eq(C), eq(M), eq("ACOSO"), eq(null), any()))
                .thenReturn(denuncia("ABIERTA"))
                .thenThrow(ErroresDelChat.yaDenunciado())
                .thenThrow(ErroresDelChat.noSeDenunciaElPropio())
                .thenThrow(ErroresDelChat.noEncontrado());
        var pedido = post("/conversaciones/" + C + "/mensajes/" + M + "/denuncia")
                .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\"ACOSO\"}");
        mvc.perform(pedido)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("ABIERTA"));
        mvc.perform(pedido)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU158-02"));
        mvc.perform(pedido)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU158-01"));
        mvc.perform(pedido).andExpect(status().isNotFound());
        mvc.perform(post("/conversaciones/" + C + "/mensajes/" + M + "/denuncia")
                        .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"NO_ME_GUSTO\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName(
            "moderar: 200 la pagina y la resolucion con permiso; 409 AP-CU158-03; 400 sin motivo o estado invalido")
    void moderar() throws Exception {
        var mensaje = new Vistas.VistaMensaje(
                M,
                C,
                3,
                4,
                null,
                bo.aportaya.conversaciones.dominio.Lado.SOCIO,
                false,
                "TEXTO",
                "texto",
                null,
                null,
                null,
                null,
                "EN_REVISION",
                null,
                null,
                List.of(),
                EN,
                false);
        when(cu158.listar(eq("ABIERTA"), eq(20), eq(null), any(), any()))
                .thenReturn(new Vistas.PaginaDeDenuncias(
                        List.of(new Vistas.VistaDenunciaParaModerar(
                                denuncia("ABIERTA"), "detalle", mensaje, List.of())),
                        null));
        when(cu158.listar(eq("CERRADA"), eq(20), eq(null), any(), any()))
                .thenThrow(new ErroresDelChat.ConsultaInvalida("estado"));
        when(cu158.resolver(eq(D), eq("PROCEDENTE"), eq("acoso comprobado"), any()))
                .thenReturn(denuncia("PROCEDENTE"))
                .thenThrow(ErroresDelChat.denunciaYaResuelta());
        var moderador = Sesiones.como("MODERADOR", "CONVERSACIONES_MODERAR");
        mvc.perform(get("/conversaciones/denuncias").with(moderador))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.elementos[0].denuncia.denunciaId").value(D.toString()))
                .andExpect(jsonPath("$.elementos[0].mensaje.estado").value("EN_REVISION"));
        mvc.perform(get("/conversaciones/denuncias?estado=CERRADA").with(moderador))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-02"));
        var resolver = post("/conversaciones/denuncias/" + D + "/resolucion")
                .with(moderador)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"PROCEDENTE\",\"motivo\":\"acoso comprobado\"}");
        mvc.perform(resolver)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PROCEDENTE"));
        mvc.perform(resolver)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU158-03"));
        mvc.perform(post("/conversaciones/denuncias/" + D + "/resolucion")
                        .with(moderador)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"PROCEDENTE\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("401 sin token y 403 sin CONVERSACIONES_MODERAR; no llegan al caso de uso")
    void matrizNegativa() throws Exception {
        mvc.perform(get("/conversaciones/denuncias")).andExpect(status().isUnauthorized());
        mvc.perform(get("/conversaciones/denuncias").with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/conversaciones/" + C + "/mensajes/" + M + "/denuncia")
                        .with(Sesiones.como("SOPORTE", "SOPORTE_VER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"ACOSO\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu158);
    }
}
