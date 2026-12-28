package bo.aportaya.identidad.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.ProgresoDeTutoriales;
import bo.aportaya.identidad.aplicacion.ProgresoDeTutoriales.Avance;
import bo.aportaya.identidad.dominio.ProgresoDeTutorialFila;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * ADR-045 · el contrato del progreso de tutoriales en HTTP: quien puede llamarlo (participante y backoffice), que el dueño
 * sale de la sesion, que la ruta manda sobre el cuerpo y que lo mal formado es 400 y no 500. Matriz negativa: sin sesion,
 * sin permiso y sesion restringida.
 */
@PruebaWeb(IdentidadController.class)
@MockitoBean(
        types = {
            bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante.class,
            bo.aportaya.identidad.aplicacion.CU134GestionarMedida.class,
            bo.aportaya.identidad.aplicacion.CU134ExportarPadron.class,
            bo.aportaya.identidad.aplicacion.CU134LiberarEntrega.class,
            bo.aportaya.identidad.aplicacion.CU134ExplicarMedida.class,
            bo.aportaya.identidad.aplicacion.CU134ResolverApelacion.class,
            bo.aportaya.identidad.aplicacion.ConsultarContactoEnGrupo.class,
            bo.aportaya.identidad.aplicacion.CU134AvisarMedida.class,
            bo.aportaya.identidad.aplicacion.CU181PermitirAvisosComerciales.class,
            bo.aportaya.identidad.aplicacion.ComprobarPermisoVigente.class
        })
class TutorialesWebTest {

    private static final String BASE = "/identidad/tutoriales/progreso";
    private static final OffsetDateTime T0 = OffsetDateTime.parse("2026-12-10T10:00:00Z");
    private static final String CUERPO =
            """
            {"tutorialId":"bienvenida","version":"1","estado":"en-progreso","pasoId":"paso-2","indice":2,
             "iniciadoEn":"2026-12-10T10:00:00Z","ultimaInteraccion":"2026-12-10T10:05:00Z","repeticiones":1}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.AvisarASuperusuarios avisosASuperusuarios;

    @MockitoBean
    private ProgresoDeTutoriales progreso;

    /** El tutorial de la ruta, como metodo para que la matriz negativa lo lea como un parametro de ruta. */
    private static String tutorial() {
        return "bienvenida";
    }

    private static ProgresoDeTutorialFila fila() {
        return new ProgresoDeTutorialFila(
                "bienvenida", "1", "en-progreso", "paso-2", 2, T0, null, T0.plusMinutes(5), 1);
    }

    @Test
    @DisplayName(
            "listar · 200: devuelve el avance propio con la forma del contrato, y nunca un identificador de usuario")
    void listaElAvancePropio() throws Exception {
        when(progreso.listar(any())).thenReturn(List.of(fila()));

        mvc.perform(get(BASE).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].tutorialId").value("bienvenida"))
                .andExpect(jsonPath("$[0].estado").value("en-progreso"))
                .andExpect(jsonPath("$[0].indice").value(2))
                .andExpect(jsonPath("$[0].usuarioId").doesNotExist());
    }

    @Test
    @DisplayName("listar · 200: tambien el personal sin datos ajenos (sesion OPERADOR), y solo su propio avance")
    void elPersonalComercialTambien() throws Exception {
        when(progreso.listar(any())).thenReturn(List.of(fila()));
        mvc.perform(get(BASE).with(Sesiones.como("OPERADOR"))).andExpect(status().isOk());
    }

    @Test
    @DisplayName("guardar · 200: el backoffice tambien puede, y el caso de uso recibe lo del cuerpo sin ningun dueño")
    void guardaYDevuelveLaFila() throws Exception {
        when(progreso.guardar(any(), any())).thenReturn(fila());

        mvc.perform(put(BASE + "/" + tutorial())
                        .with(Sesiones.como("BACKOFFICE"))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tutorialId").value("bienvenida"))
                .andExpect(jsonPath("$.repeticiones").value(1));

        ArgumentCaptor<Avance> avance = ArgumentCaptor.forClass(Avance.class);
        verify(progreso).guardar(avance.capture(), any());
        assertThat(avance.getValue().tutorialId()).isEqualTo("bienvenida");
        assertThat(avance.getValue().indice()).isEqualTo(2);
    }

    @Test
    @DisplayName("guardar · 400: la ruta manda sobre el cuerpo; un tutorialId distinto, un estado desconocido o sin"
            + " Idempotency-Key no llegan al caso de uso")
    void entradaMalFormada() throws Exception {
        String clave = UUID.randomUUID().toString();
        mvc.perform(put(BASE + "/otro-tutorial")
                        .with(Sesiones.como("PARTICIPANTE"))
                        .header("Idempotency-Key", clave)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isBadRequest());
        mvc.perform(put(BASE + "/" + tutorial())
                        .with(Sesiones.como("PARTICIPANTE"))
                        .header("Idempotency-Key", clave)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO.replace("en-progreso", "terminado")))
                .andExpect(status().isBadRequest());
        mvc.perform(put(BASE + "/" + tutorial())
                        .with(Sesiones.como("PARTICIPANTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isBadRequest());
        mvc.perform(put(BASE + "/Bienvenida Mal")
                        .with(Sesiones.como("PARTICIPANTE"))
                        .header("Idempotency-Key", clave)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(progreso);
    }

    @Test
    @DisplayName(
            "guardar · 400: un campo que el contrato no declara (por ejemplo un usuarioId) se rechaza, no se ignora")
    void noAceptaUnDuenoEnElCuerpo() throws Exception {
        mvc.perform(put(BASE + "/" + tutorial())
                        .with(Sesiones.como("PARTICIPANTE"))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO.replace("{", "{\"usuarioId\":\"" + UUID.randomUUID() + "\",")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(progreso);
    }

    @Test
    @DisplayName(
            "los cargos del personal sin datos personales (rol de sesion OPERADOR) tambien guardan su propio avance")
    void elPersonalSinDatosPersonales() throws Exception {
        when(progreso.guardar(any(), any())).thenReturn(fila());

        mvc.perform(get(BASE).with(Sesiones.como("OPERADOR"))).andExpect(status().isOk());
        mvc.perform(put(BASE + "/" + tutorial())
                        .with(Sesiones.como("OPERADOR"))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isOk());
        mvc.perform(delete(BASE + "/" + tutorial()).with(Sesiones.como("OPERADOR")))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("reiniciar · 204 con sesion, y el tutorial sale de la ruta")
    void reiniciaElPropio() throws Exception {
        mvc.perform(delete(BASE + "/" + tutorial()).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isNoContent());
        verify(progreso).reiniciar(eq("bienvenida"), any());
    }

    @Test
    @DisplayName(
            "matriz negativa · 401 sin sesion, 403 sin el permiso, 403 con sesion restringida; el caso de uso no se toca")
    void sinSesionSinPermisoORestringida() throws Exception {
        String clave = UUID.randomUUID().toString();
        mvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        mvc.perform(put(BASE + "/" + tutorial())
                        .header("Idempotency-Key", clave)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete(BASE + "/" + tutorial())).andExpect(status().isUnauthorized());

        mvc.perform(get(BASE).with(Sesiones.como("OTRO_PERMISO"))).andExpect(status().isForbidden());
        mvc.perform(put(BASE + "/" + tutorial())
                        .with(Sesiones.como("OTRO_PERMISO"))
                        .header("Idempotency-Key", clave)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isForbidden());
        mvc.perform(delete(BASE + "/" + tutorial()).with(Sesiones.como("OTRO_PERMISO")))
                .andExpect(status().isForbidden());

        mvc.perform(get(BASE).with(Sesiones.restringida("PARTICIPANTE"))).andExpect(status().isForbidden());
        verifyNoInteractions(progreso);
    }
}
