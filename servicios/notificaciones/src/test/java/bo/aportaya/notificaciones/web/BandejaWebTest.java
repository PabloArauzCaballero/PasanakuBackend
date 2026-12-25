package bo.aportaya.notificaciones.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.notificaciones.aplicacion.CU184LeerMisAvisos;
import bo.aportaya.notificaciones.dominio.AvisoRecibido;
import bo.aportaya.notificaciones.dominio.AvisosSinLeer;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-184 · el contrato de {@code /bandeja} y quien entra. */
@PruebaWeb(BandejaController.class)
class BandejaWebTest {

    private static final UUID ID = UUID.fromString("e8400000-0000-4000-8000-000000000001");
    private static final String HASTA = "{\"hasta\":\"2026-12-25T12:00:00Z\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU184LeerMisAvisos avisos;

    @ParameterizedTest
    @CsvSource({"GET, /bandeja", "POST, /bandeja/leidos", "POST, /bandeja/e8400000-0000-4000-8000-000000000001/leido"})
    @DisplayName("401 sin sesion y 403 sin el permiso de participante")
    void quienEntra(String metodo, String ruta) throws Exception {
        var pedido = request(HttpMethod.valueOf(metodo), ruta)
                .contentType(MediaType.APPLICATION_JSON)
                .content(HASTA);
        mvc.perform(pedido).andExpect(status().isUnauthorized());
        mvc.perform(request(HttpMethod.valueOf(metodo), ruta)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(HASTA)
                        .with(Sesiones.como("OTRO", "SOPORTE")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(avisos);
    }

    @Test
    @DisplayName("200: la pagina trae el cursor solo si hay mas, y la persona sale de la sesion aunque pidan otra")
    void listar() throws Exception {
        when(avisos.listar(eq(true), eq(1), any(), any(), any()))
                .thenReturn(new CU184LeerMisAvisos.Pagina(
                        List.of(new AvisoRecibido(
                                ID,
                                true,
                                "Hay ofertas",
                                "Miralas.",
                                Optional.empty(),
                                false,
                                OffsetDateTime.parse("2026-12-25T12:00:00Z"))),
                        true,
                        new AvisosSinLeer(3, 1)));
        mvc.perform(get("/bandeja")
                        .param("grupo", "PUBLICIDAD")
                        .param("limite", "1")
                        .param("usuarioId", UUID.randomUUID().toString())
                        .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].grupo").value("PUBLICIDAD"))
                .andExpect(jsonPath("$.items[0].ruta").doesNotExist())
                .andExpect(jsonPath("$.sinLeerDeCuenta").value(3))
                .andExpect(jsonPath("$.sinLeerDePublicidad").value(1))
                .andExpect(jsonPath("$.proximoAntesDeId").value(ID.toString()));
        verify(avisos).listar(any(), anyInt(), any(), any(), argThat(ctx -> Sesiones.USUARIO.equals(ctx.usuarioId())));
    }

    @Test
    @DisplayName("400: un limite sin tope, un grupo inventado o una lectura sin `hasta` no llegan al caso de uso")
    void entradaInvalida() throws Exception {
        var sesion = Sesiones.como("PARTICIPANTE", "PARTICIPANTE");
        mvc.perform(get("/bandeja").param("limite", "1000").with(sesion)).andExpect(status().isBadRequest());
        mvc.perform(get("/bandeja").param("grupo", "TODO").with(sesion)).andExpect(status().isBadRequest());
        for (String cuerpo : List.of("{}", "{\"hasta\":\"2026-12-25T12:00:00Z\",\"usuarioId\":\"" + ID + "\"}")) {
            mvc.perform(post("/bandeja/leidos")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(cuerpo)
                            .with(sesion))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(avisos);
    }

    @Test
    @DisplayName("404 si el aviso no es suyo")
    void ajeno() throws Exception {
        doThrow(new CU184LeerMisAvisos.AvisoNoEncontrado()).when(avisos).marcarLeido(eq(ID), any());
        mvc.perform(post("/bandeja/{id}/leido", ID).with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU184-01"));
    }
}
