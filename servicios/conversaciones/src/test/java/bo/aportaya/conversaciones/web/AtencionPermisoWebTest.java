package bo.aportaya.conversaciones.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.conversaciones.aplicacion.soporte.AdjuntosDelTicket;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar;
import bo.aportaya.conversaciones.aplicacion.soporte.CU161Atender;
import bo.aportaya.conversaciones.aplicacion.soporte.CU161Bandeja;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153EmitirBoleto;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-161 · sin TICKET_ATENDER no se llega a ningun caso de uso, ruta por ruta. */
@PruebaWeb(ConversacionesController.class)
class AtencionPermisoWebTest {

    static final UUID T = UUID.fromString("c1600000-0000-4000-8000-0000000000a1");
    static final UUID A = UUID.fromString("c1600000-0000-4000-8000-0000000000b1");
    static final UUID OP = UUID.fromString("c1600000-0000-4000-8000-0000000000c1");
    static final String MENSAJE = "{\"idCliente\":\"" + A + "\",\"texto\":\"hola\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU160Conversar conversar;

    @MockitoBean
    private AdjuntosDelTicket adjuntos;

    @MockitoBean
    private CU161Bandeja bandeja;

    @MockitoBean
    private CU161Atender atender;

    @MockitoBean
    private bo.aportaya.conversaciones.aplicacion.soporte.CU162ResolverReclamoDeEntrega resolver;

    @MockitoBean
    private CU153EmitirBoleto boletos;

    private static final String REASIGNACION = "{\"operadorId\":\"" + OP + "\",\"motivo\":\"turno\"}";
    private static final String PRIORIDAD = "{\"prioridad\":\"ALTA\",\"motivo\":\"monto\"}";
    private static final String ESTADO = "{\"estado\":\"RESUELTO\",\"mensaje\":\"Listo\"}";
    private static final String NOTA = "{\"idCliente\":\"" + A + "\",\"texto\":\"ojo\"}";

    @Test
    @DisplayName("sin TICKET_ATENDER, 403 en cada ruta: ni la persona, ni otro permiso de soporte, ni un moderador")
    void sinPermiso() throws Exception {
        for (var quien : List.of(
                Sesiones.como("PARTICIPANTE", "PARTICIPANTE"),
                Sesiones.como("OPERADOR", "RECLAMO_ATENDER"),
                Sesiones.como("OPERADOR", "CONVERSACIONES_MODERAR"))) {
            mvc.perform(get("/conversaciones/soporte/atencion/tickets").with(quien))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/conversaciones/soporte/atencion/operadores").with(quien))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/conversaciones/soporte/atencion/tiempo-real/boletos")
                            .with(quien))
                    .andExpect(status().isForbidden());
            mvc.perform(put("/conversaciones/soporte/atencion/operadores/yo")
                            .with(quien)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"alias\":\"Ana\"}"))
                    .andExpect(status().isForbidden());
            mvc.perform(multipart("/conversaciones/soporte/atencion/tickets/" + T + "/adjuntos")
                            .file(new MockMultipartFile("archivo", new byte[] {1}))
                            .with(quien))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/conversaciones/soporte/atencion/tickets/" + T).with(quien))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/conversaciones/soporte/atencion/tickets/" + T + "/mensajes")
                            .with(quien))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/conversaciones/soporte/atencion/tickets/" + T + "/mensajes")
                            .with(quien)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(MENSAJE))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/conversaciones/soporte/atencion/tickets/" + T + "/adjuntos/" + A)
                            .with(quien))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/conversaciones/soporte/atencion/tickets/" + T + "/lectura")
                            .with(quien)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"hastaSecuencia\":1}"))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/conversaciones/soporte/atencion/tickets/" + T + "/toma")
                            .with(quien))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/conversaciones/soporte/atencion/tickets/" + T + "/reasignacion")
                            .with(quien)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(REASIGNACION))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/conversaciones/soporte/atencion/tickets/" + T + "/prioridad")
                            .with(quien)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(PRIORIDAD))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/conversaciones/soporte/atencion/tickets/" + T + "/estado")
                            .with(quien)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(ESTADO))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/conversaciones/soporte/atencion/tickets/" + T + "/reclamo-de-entrega/resolucion")
                            .with(quien)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"resolucion\":\"CLIENTE\",\"motivo\":\"un motivo largo\"}"))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/conversaciones/soporte/atencion/tickets/" + T + "/notas")
                            .with(quien))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/conversaciones/soporte/atencion/tickets/" + T + "/notas")
                            .with(quien)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(NOTA))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/conversaciones/soporte/atencion/tickets/" + T + "/historial")
                            .with(quien))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(bandeja, atender, conversar, adjuntos, boletos);
    }
}
