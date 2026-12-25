package bo.aportaya.notificaciones.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.notificaciones.aplicacion.CU180GestionarCampanaPush;
import bo.aportaya.notificaciones.aplicacion.CU182MedirCampanaPush;
import bo.aportaya.notificaciones.aplicacion.CU182MedirCampanaPush.Medida;
import bo.aportaya.notificaciones.aplicacion.CambiarPoliticaDeAvisos;
import bo.aportaya.notificaciones.aplicacion.CampanaNoEncontrada;
import bo.aportaya.notificaciones.dominio.campanas.Campana;
import bo.aportaya.notificaciones.dominio.campanas.TextoDeCampana;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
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

/** CU-180 a CU-182 · el contrato de {@code /campanas-push} y su matriz de permisos. */
@PruebaWeb(CampanasPushController.class)
class CampanasPushWebTest {

    private static final UUID ID = UUID.fromString("e8000000-0000-4000-8000-000000000001");
    private static final String GESTIONAR = "PUSH_CAMPANA_GESTIONAR";
    private static final String APROBAR = "PUSH_CAMPANA_APROBAR";
    private static final String CAMPANA =
            """
            {"nombre":"Novedades","titulo":"Hay ofertas","cuerpo":"Miralas en la app.","ruta":"/pasanaku",
             "publico":"TODOS","objetivo":"INFORMAR"}""";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU180GestionarCampanaPush gestion;

    @MockitoBean
    private CU182MedirCampanaPush medicion;

    @MockitoBean
    private CambiarPoliticaDeAvisos politica;

    private static Campana campana(UUID autora) {
        return new Campana(
                ID,
                "Novedades",
                new TextoDeCampana("Hay ofertas", "Miralas en la app.", "/pasanaku"),
                "TODOS",
                "INFORMAR",
                "BORRADOR",
                Optional.empty(),
                autora,
                OffsetDateTime.parse("2026-12-25T12:00:00Z"),
                1,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }

    @ParameterizedTest(name = "{0} {1} con {2}: 403")
    @DisplayName("403: armar no es aprobar, aprobar no es armar, y nadie mas entra")
    @CsvSource({
        "POST, '', PUSH_CAMPANA_APROBAR",
        "PUT, /{id}, PUSH_CAMPANA_APROBAR",
        "POST, /{id}/revision, PUSH_CAMPANA_APROBAR",
        "POST, /{id}/prueba, PUSH_CAMPANA_APROBAR",
        "POST, /{id}/aprobacion, PUSH_CAMPANA_GESTIONAR",
        "POST, /{id}/rechazo, PUSH_CAMPANA_GESTIONAR",
        "POST, /politica/propuestas, PARTICIPANTE",
        "POST, /politica/propuestas/{id}/aprobar, PUSH_CAMPANA_GESTIONAR",
        "POST, /politica/propuestas/{id}/rechazar, PARTICIPANTE",
        "GET, '', PARTICIPANTE",
        "POST, '', PUBLICIDAD_ADMINISTRAR",
        "GET, /publicos, PARTICIPANTE",
        "GET, /politica, PARTICIPANTE",
        "GET, /{id}, PARTICIPANTE",
        "GET, /{id}/resultados, PARTICIPANTE",
        "POST, /{id}/pausa, PARTICIPANTE",
        "POST, /{id}/reanudacion, PARTICIPANTE",
        "POST, /{id}/cancelacion, PARTICIPANTE",
        "POST, /toques/{id}, PUSH_CAMPANA_GESTIONAR"
    })
    void prohibido(String metodo, String ruta, String permiso) throws Exception {
        var pedido = request(HttpMethod.valueOf(metodo), "/campanas-push" + ruta.replace("{id}", ID.toString()))
                .header("Idempotency-Key", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}");
        mvc.perform(pedido.with(Sesiones.como("OTRO", permiso))).andExpect(status().isForbidden());
        verifyNoInteractions(gestion, medicion, politica);
    }

    @Test
    @DisplayName("401 sin sesion")
    void sinSesion() throws Exception {
        mvc.perform(get("/campanas-push")).andExpect(status().isUnauthorized());
        mvc.perform(post("/campanas-push/toques/{id}", ID)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("201: la campana creada dice que es mia, sin mostrar quien la creo")
    void crear() throws Exception {
        when(gestion.crear(any(), any(), any())).thenReturn(campana(Sesiones.USUARIO));
        mvc.perform(post("/campanas-push")
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", GESTIONAR))
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CAMPANA))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("BORRADOR"))
                .andExpect(jsonPath("$.creadaPorMi").value(true))
                .andExpect(jsonPath("$.creadaPor").doesNotExist());
    }

    @Test
    @DisplayName("400: un campo de mas, un titulo largo o un publico inventado no llegan al caso de uso")
    void entradaInvalida() throws Exception {
        for (String cuerpo : List.of(
                CAMPANA.replace("{\"nombre\"", "{\"estado\":\"APROBADA\",\"nombre\""),
                CAMPANA.replace("Hay ofertas", "a".repeat(51)),
                CAMPANA.replace("TODOS", "MOROSOS"))) {
            mvc.perform(post("/campanas-push")
                            .with(Sesiones.como("OPERADOR_PUBLICIDAD", GESTIONAR))
                            .header("Idempotency-Key", UUID.randomUUID())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(cuerpo))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(gestion);
    }

    @Test
    @DisplayName("409 si la aprueba quien la creo; 404 si no existe")
    void errores() throws Exception {
        when(gestion.aprobar(eq(ID), anyInt(), any()))
                .thenThrow(new ConflictoDeEstado(CodigoError.de(180, 3), "La tiene que revisar otra persona."));
        mvc.perform(post("/campanas-push/{id}/aprobacion", ID)
                        .with(Sesiones.como("APROBADOR_PUBLICIDAD", APROBAR))
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"edicion\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU180-03"));
        when(gestion.ver(eq(ID), any())).thenThrow(new CampanaNoEncontrada());
        mvc.perform(get("/campanas-push/{id}", ID).with(Sesiones.como("APROBADOR_PUBLICIDAD", APROBAR)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Resultados: lo que no se mide viaja sin valor, nunca como cero")
    void sinMedicion() throws Exception {
        when(medicion.resultados(eq(ID), any()))
                .thenReturn(List.of(
                        new Medida("TOCADOS", "Tocados", Optional.of(0), "d"),
                        new Medida("RECIBIDOS", "Recibidos", Optional.empty(), "d")));
        mvc.perform(get("/campanas-push/{id}/resultados", ID).with(Sesiones.como("OPERADOR_PUBLICIDAD", GESTIONAR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.medidas[0].valor").value(0))
                .andExpect(jsonPath("$.medidas[1].valor").doesNotExist());
    }

    @Test
    @DisplayName("204: la persona informa el toque sin mandar nada mas que el aviso")
    void toque() throws Exception {
        mvc.perform(post("/campanas-push/toques/{id}", ID).with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("Paginas: con una fila de mas informa el cursor; sin ella, no")
    void cursor() throws Exception {
        when(gestion.listar(eq(2), any(), any(), any())).thenReturn(List.of(campana(ID), campana(ID)));
        mvc.perform(get("/campanas-push").param("limite", "1").with(Sesiones.como("OPERADOR_PUBLICIDAD", GESTIONAR)))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.proximoAntesDeId").value(ID.toString()));
    }

    @Test
    @DisplayName("404: ningun paso ni los resultados de una campana que no existe dicen otra cosa")
    void campanaInexistente() throws Exception {
        var gestiona = Sesiones.como("OPERADOR_PUBLICIDAD", GESTIONAR);
        var aprueba = Sesiones.como("APROBADOR_PUBLICIDAD", APROBAR);
        when(gestion.editar(any(), anyInt(), any(), any())).thenThrow(new CampanaNoEncontrada());
        when(gestion.pedirAprobacion(any(), any())).thenThrow(new CampanaNoEncontrada());
        when(gestion.pausar(any(), any())).thenThrow(new CampanaNoEncontrada());
        when(gestion.reanudar(any(), any())).thenThrow(new CampanaNoEncontrada());
        when(gestion.cancelar(any(), any())).thenThrow(new CampanaNoEncontrada());
        when(gestion.rechazar(any(), anyInt(), any(), any())).thenThrow(new CampanaNoEncontrada());
        when(medicion.resultados(any(), any())).thenThrow(new CampanaNoEncontrada());
        mvc.perform(put("/campanas-push/{campanaId}", ID)
                        .with(gestiona)
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CAMPANA.replace("{\"nombre\"", "{\"edicion\":1,\"nombre\"")))
                .andExpect(status().isNotFound());
        mvc.perform(post("/campanas-push/{campanaId}/revision", ID)
                        .with(gestiona)
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/campanas-push/{campanaId}/pausa", ID)
                        .with(gestiona)
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/campanas-push/{campanaId}/reanudacion", ID)
                        .with(gestiona)
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/campanas-push/{campanaId}/cancelacion", ID)
                        .with(gestiona)
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/campanas-push/{campanaId}/rechazo", ID)
                        .with(aprueba)
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"edicion\":1,\"motivo\":\"No\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/campanas-push/{campanaId}/resultados", ID).with(gestiona))
                .andExpect(status().isNotFound());
    }
}
