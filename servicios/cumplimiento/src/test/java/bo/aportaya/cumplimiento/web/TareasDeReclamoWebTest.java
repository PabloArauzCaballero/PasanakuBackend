package bo.aportaya.cumplimiento.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.cumplimiento.aplicacion.AtenderTareasDeReclamo;
import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo;
import bo.aportaya.cumplimiento.aplicacion.CU52ResponderReclamo;
import bo.aportaya.cumplimiento.aplicacion.ConsultarBandejaDeReclamos;
import bo.aportaya.cumplimiento.aplicacion.ConsultarEfectoDelReclamo;
import bo.aportaya.cumplimiento.dominio.TareaAbierta;
import bo.aportaya.cumplimiento.dominio.TareaAbierta.Limite;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-52 · las tareas de reclamos por HTTP: quien entra, con que cuerpo y que no se cuenta. */
@PruebaWeb(ReclamosController.class)
class TareasDeReclamoWebTest {

    private static final UUID ID = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
    private static final OffsetDateTime DIA = OffsetDateTime.parse("2026-12-28T15:00:00Z");
    private static final String BIEN = "{\"decision\":\"NO_CORRESPONDE\",\"nota\":\"El cobro estaba bien hecho.\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.TitularDelReclamo titulares;

    @MockitoBean
    private AtenderTareasDeReclamo tareas;

    // Los demas del controlador: aca no se usan.
    @MockitoBean
    private ConsultarEfectoDelReclamo efecto;

    @MockitoBean
    private ConsultarBandejaDeReclamos bandeja;

    @MockitoBean
    private CU52AtenderReclamo cu52;

    @MockitoBean
    private CU52ResponderReclamo respuestas;

    private static TareaAbierta tarea(UUID rechazo) {
        return new TareaAbierta(
                ID,
                ID,
                "REC-1",
                "COMISION",
                ID,
                "ERROR_DE_TARIFA",
                false,
                rechazo,
                DIA,
                DIA,
                "PENDIENTE",
                null,
                null,
                null,
                null,
                true);
    }

    @Test
    @DisplayName(
            "rechaza las tres operaciones sin token (401) o sin RECLAMO_ATENDER (403), y el caso de uso no se entera")
    void quienNoEntra() throws Exception {
        for (var pedido : List.of(
                get("/reclamos/tareas"),
                post("/reclamos/tareas/{id}/toma", ID),
                post("/reclamos/tareas/{id}/resolucion", ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BIEN))) {
            mvc.perform(pedido).andExpect(status().isUnauthorized());
            mvc.perform(pedido.with(Sesiones.como("OFICIAL_CUMPLIMIENTO", "RECLAMO_VER")))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(tareas);
    }

    @Test
    @DisplayName("la lista dice si quien mira la rechazó, y no nombra a nadie")
    void lista() throws Exception {
        when(tareas.abiertas(isNull(), isNull(), eq(25), any(), anyString()))
                .thenReturn(new AtenderTareasDeReclamo.Pagina(
                        List.of(tarea(Sesiones.USUARIO), tarea(UUID.randomUUID())), false));
        mvc.perform(get("/reclamos/tareas").with(Sesiones.como("SOPORTE", "RECLAMO_ATENDER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].laRechazaste").value(true))
                .andExpect(jsonPath("$.items[1].laRechazaste").value(false))
                .andExpect(jsonPath("$.items[0].urgente").value(true))
                .andExpect(jsonPath("$.items[0].rechazadaPor").doesNotExist());
    }

    @Test
    @DisplayName("rechaza un cursor a medias, una decisión que no existe, la nota corta y campos de más")
    void entradasMalas() throws Exception {
        var sesion = Sesiones.como("SOPORTE", "RECLAMO_ATENDER");
        mvc.perform(get("/reclamos/tareas?despuesDeUrgente=true").with(sesion))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU52-07"));
        mvc.perform(get("/reclamos/tareas?limite=101").with(sesion)).andExpect(status().isBadRequest());
        for (String mal : new String[] {
            BIEN.replace("NO_CORRESPONDE", "OTRA"),
            BIEN.replace("El cobro estaba bien hecho.", "corta"),
            BIEN.replace("}", ",\"resueltaPor\":\"x\"}")
        }) {
            mvc.perform(post("/reclamos/tareas/{id}/resolucion", ID)
                            .with(sesion)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(mal))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(tareas);
    }

    @Test
    @DisplayName("la fecha límite la lee quien autoriza reversos o ve reclamos; rechaza al resto y una lista vacía")
    void limites() throws Exception {
        when(tareas.limites(any(), any())).thenReturn(List.of(new Limite(ID, DIA, true, false)));
        for (String permiso : new String[] {"REVERSO_AUTORIZAR", "RECLAMO_VER"}) {
            mvc.perform(get("/reclamos/limites?reclamos=" + ID + "," + ID).with(Sesiones.como("BACKOFFICE", permiso)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].reclamoId").value(ID.toString()))
                    .andExpect(jsonPath("$[0].usuarioId").doesNotExist());
        }
        mvc.perform(get("/reclamos/limites?reclamos=" + ID)).andExpect(status().isUnauthorized());
        mvc.perform(get("/reclamos/limites?reclamos=" + ID).with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/reclamos/limites").with(Sesiones.como("BACKOFFICE", "RECLAMO_VER")))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("R-BIL-58 · de quien es un reclamo solo lo pregunta el servicio de aportes")
    void titularSoloElServicio() throws Exception {
        var persona = UUID.randomUUID();
        when(titulares.esDe(eq(persona), eq(persona), any())).thenReturn(true);
        var ruta = get("/reclamos/{id}/titular/{u}", persona, persona);
        mvc.perform(ruta).andExpect(status().isUnauthorized());
        mvc.perform(get("/reclamos/{id}/titular/{u}", persona, persona)
                        .with(bo.aportaya.plataforma.pruebas.web.Sesiones.como("PARTICIPANTE", "RECLAMO_ATENDER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/reclamos/{id}/titular/{u}", persona, persona)
                        .with(bo.aportaya.plataforma.pruebas.web.Sesiones.como("SERVICIO_APORTES", "SERVICIO_APORTES")))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.propio")
                        .value(true));
    }
}
