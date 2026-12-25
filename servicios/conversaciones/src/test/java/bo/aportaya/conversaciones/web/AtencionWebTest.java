package bo.aportaya.conversaciones.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.conversaciones.aplicacion.soporte.AdjuntosDelTicket;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar.Lado;
import bo.aportaya.conversaciones.aplicacion.soporte.CU161Atender;
import bo.aportaya.conversaciones.aplicacion.soporte.CU161Bandeja;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.FotoDelTicket;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.Pagina;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaEnAtencion;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaEvento;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaNota;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaOperador;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaTicket;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153EmitirBoleto;
import bo.aportaya.conversaciones.dominio.soporte.ErroresDeSoporte;
import bo.aportaya.conversaciones.dominio.tiempo_real.AmbitoDeBoleto;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.io.ByteArrayInputStream;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** CU-161 por HTTP: permiso propio, contrato y la matriz negativa. La base la prueba CU161AtenderTest. */
@PruebaWeb(ConversacionesController.class)
class AtencionWebTest {

    static final UUID T = UUID.fromString("c1600000-0000-4000-8000-0000000000a1");
    static final UUID A = UUID.fromString("c1600000-0000-4000-8000-0000000000b1");
    static final UUID OP = UUID.fromString("c1600000-0000-4000-8000-0000000000c1");
    static final OffsetDateTime EN = OffsetDateTime.of(2026, 12, 21, 12, 0, 0, 0, ZoneOffset.UTC);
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

    static VistaTicket ticket(boolean repetido) {
        return new VistaTicket(
                T,
                "SOP-ABCDEFGH",
                "PAGOS",
                "No veo mi pago",
                "ABIERTO",
                null,
                1,
                0,
                EN,
                EN,
                null,
                null,
                repetido,
                null);
    }

    private static final String REASIGNACION = "{\"operadorId\":\"" + OP + "\",\"motivo\":\"turno\"}";
    private static final String PRIORIDAD = "{\"prioridad\":\"ALTA\",\"motivo\":\"monto\"}";
    private static final String ESTADO = "{\"estado\":\"RESUELTO\",\"mensaje\":\"Listo\"}";
    private static final String NOTA = "{\"idCliente\":\"" + A + "\",\"texto\":\"ojo\"}";

    static RequestPostProcessor operador() {
        return Sesiones.enSesion(Sesiones.USUARIO, A, "OPERADOR", "TICKET_ATENDER");
    }

    static VistaEnAtencion ficha() {
        return new VistaEnAtencion(
                ticket(false), OP, "ALTA", new VistaOperador(OP, "Ana", true), 3, EN, null, EN, EN, true, true, false);
    }

    @Test
    @DisplayName("la foto la sirve este servicio: bytes, tipo de imagen y sin cache; nunca un enlace al almacen")
    void foto() throws Exception {
        byte[] bytes = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1};
        when(adjuntos.ver(eq(T), eq(A), eq(Lado.SOPORTE), any(), any()))
                .thenReturn(new FotoDelTicket(new ByteArrayInputStream(bytes), bytes.length, "image/jpeg"))
                .thenThrow(ErroresDeSoporte.noEncontrado());
        var pedido = get("/conversaciones/soporte/atencion/tickets/" + T + "/adjuntos/" + A)
                .with(operador())
                .accept(MediaType.APPLICATION_OCTET_STREAM, MediaType.APPLICATION_JSON);
        mvc.perform(pedido)
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"))
                .andExpect(content().bytes(bytes))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        mvc.perform(pedido).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("un ticket inexistente o del propio operador responde 404 en cada operacion")
    void propioOInexistente() throws Exception {
        var no = ErroresDeSoporte.noEncontrado();
        when(bandeja.ver(any(), any(), any())).thenThrow(no);
        when(bandeja.notas(any(), anyInt(), any(), any(), any())).thenThrow(no);
        when(bandeja.historial(any(), anyInt(), any(), any(), any())).thenThrow(no);
        when(conversar.listar(any(), eq(Lado.SOPORTE), any(), any(), anyInt(), any(), any()))
                .thenThrow(no);
        when(conversar.escribir(any(), eq(Lado.SOPORTE), any(), any(), any(), any()))
                .thenThrow(no);
        doThrow(no).when(conversar).leer(any(), eq(Lado.SOPORTE), anyLong(), any());
        when(adjuntos.ver(any(), any(), eq(Lado.SOPORTE), any(), any())).thenThrow(no);
        when(adjuntos.subir(any(), eq(Lado.SOPORTE), any(), any())).thenThrow(no);
        when(atender.tomar(any(), any())).thenThrow(no);
        when(atender.reasignar(any(), any(), anyString(), any())).thenThrow(no);
        when(atender.priorizar(any(), anyString(), anyString(), any())).thenThrow(no);
        when(atender.cambiarEstado(any(), anyString(), any(), any())).thenThrow(no);
        when(atender.anotar(any(), any(), anyString(), any())).thenThrow(no);
        mvc.perform(multipart("/conversaciones/soporte/atencion/tickets/" + T + "/adjuntos")
                        .file(new MockMultipartFile("archivo", new byte[] {1}))
                        .with(operador()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/conversaciones/soporte/atencion/tickets/" + T).with(operador()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/conversaciones/soporte/atencion/tickets/" + T + "/mensajes")
                        .with(operador()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/conversaciones/soporte/atencion/tickets/" + T + "/mensajes")
                        .with(operador())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(MENSAJE))
                .andExpect(status().isNotFound());
        mvc.perform(get("/conversaciones/soporte/atencion/tickets/" + T + "/adjuntos/" + A)
                        .with(operador()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/conversaciones/soporte/atencion/tickets/" + T + "/lectura")
                        .with(operador())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hastaSecuencia\":1}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/conversaciones/soporte/atencion/tickets/" + T + "/toma")
                        .with(operador()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/conversaciones/soporte/atencion/tickets/" + T + "/reasignacion")
                        .with(operador())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REASIGNACION))
                .andExpect(status().isNotFound());
        mvc.perform(post("/conversaciones/soporte/atencion/tickets/" + T + "/prioridad")
                        .with(operador())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PRIORIDAD))
                .andExpect(status().isNotFound());
        mvc.perform(post("/conversaciones/soporte/atencion/tickets/" + T + "/estado")
                        .with(operador())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ESTADO))
                .andExpect(status().isNotFound());
        mvc.perform(get("/conversaciones/soporte/atencion/tickets/" + T + "/notas")
                        .with(operador()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/conversaciones/soporte/atencion/tickets/" + T + "/notas")
                        .with(operador())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(NOTA))
                .andExpect(status().isNotFound());
        mvc.perform(get("/conversaciones/soporte/atencion/tickets/" + T + "/historial")
                        .with(operador()))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("reclamo de entrega: resuelve con sesion, valida la entrada y traduce el reclamo; sin sesion, 401")
    void reclamoDeEntrega() throws Exception {
        String ruta = "/conversaciones/soporte/atencion/tickets/" + T + "/reclamo-de-entrega/resolucion";
        var c = ticket(false);
        var reclamo = new bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaReclamo(
                A, OP, "Ya entregue", "150.00", "BOB", "RESUELTO", EN, EN, "CLIENTE", EN);
        var comun = new VistaTicket(
                c.id(),
                c.codigo(),
                c.categoria(),
                c.asunto(),
                c.estado(),
                null,
                1,
                0,
                EN,
                EN,
                null,
                null,
                false,
                reclamo);
        when(resolver.resolver(any(), any(), any(), any()))
                .thenReturn(new VistaEnAtencion(comun, OP, "ALTA", null, 3, EN, null, EN, EN, false, null));
        mvc.perform(post(ruta)
                        .with(operador())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resolucion\":\"CLIENTE\",\"motivo\":\"Nunca se entrego\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reclamoDeEntrega.monto").value("150.00"))
                .andExpect(jsonPath("$.reclamoDeEntrega.resolucion").value("CLIENTE"));
        for (String malo : List.of(
                "{\"resolucion\":\"MITAD\",\"motivo\":\"Nunca se entrego\"}",
                "{\"resolucion\":\"CLIENTE\",\"motivo\":\"corto\"}",
                "{\"resolucion\":\"CLIENTE\"}",
                "{\"resolucion\":\"CLIENTE\",\"motivo\":\"Nunca se entrego\",\"monto\":\"1.00\"}")) {
            mvc.perform(post(ruta)
                            .with(operador())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(malo))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post(ruta)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resolucion\":\"CLIENTE\",\"motivo\":\"Nunca se entrego\"}"))
                .andExpect(status().isUnauthorized());
        verify(resolver, org.mockito.Mockito.times(1)).resolver(eq(T), any(), eq("Nunca se entrego"), any());
    }

    @Test
    @DisplayName("bandeja: filtros por lista blanca; un estado o una asignacion inventados son 400")
    void filtros() throws Exception {
        when(bandeja.listar(any(), anyInt(), any(), any())).thenReturn(new Pagina<>(List.of(ficha()), "sigue"));
        mvc.perform(get("/conversaciones/soporte/atencion/tickets?estados=ABIERTO,EN_ATENCION&asignacion=MIOS")
                        .with(operador()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.elementos[0].vencido").value(true))
                .andExpect(jsonPath("$.elementos[0].operador.alias").value("Ana"))
                .andExpect(jsonPath("$.proximoCursor").value("sigue"));
        var filtro =
                org.mockito.ArgumentCaptor.forClass(bo.aportaya.conversaciones.dominio.soporte.FiltroDeBandeja.class);
        verify(bandeja).listar(filtro.capture(), eq(20), any(), any());
        org.assertj.core.api.Assertions.assertThat(filtro.getValue().estados())
                .containsExactly("ABIERTO", "EN_ATENCION");
        for (String malo : List.of("estados=OTRO", "asignacion=DE_PEPE", "prioridad=YA", "limite=500")) {
            mvc.perform(get("/conversaciones/soporte/atencion/tickets?" + malo).with(operador()))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    @DisplayName("tomar 200 y 409; nota 201 y 200; historial 200; motivo corto 400; boleto con ambito de operador")
    void actos() throws Exception {
        when(atender.tomar(any(), any())).thenReturn(ficha()).thenThrow(ErroresDeSoporte.yaTomado());
        mvc.perform(post("/conversaciones/soporte/atencion/tickets/" + T + "/toma")
                        .with(operador()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.asignadoAMi").value(true));
        mvc.perform(post("/conversaciones/soporte/atencion/tickets/" + T + "/toma")
                        .with(operador()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU161-01"));
        var autor = new VistaOperador(OP, "Ana", true);
        when(atender.anotar(any(), any(), anyString(), any()))
                .thenReturn(new VistaNota(A, "ojo", autor, EN, false))
                .thenReturn(new VistaNota(A, "ojo", autor, EN, true));
        var nota = post("/conversaciones/soporte/atencion/tickets/" + T + "/notas")
                .with(operador())
                .contentType(MediaType.APPLICATION_JSON)
                .content(NOTA);
        mvc.perform(nota).andExpect(status().isCreated());
        mvc.perform(nota).andExpect(status().isOk());
        when(bandeja.historial(any(), anyInt(), any(), any(), any()))
                .thenReturn(new Pagina<>(
                        List.of(new VistaEvento(3, "PRIORIDAD", autor, false, "ALTA", "BAJA", "error", EN)), null));
        mvc.perform(get("/conversaciones/soporte/atencion/tickets/" + T + "/historial")
                        .with(operador()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.elementos[0].de").value("ALTA"));
        mvc.perform(post("/conversaciones/soporte/atencion/tickets/" + T + "/prioridad")
                        .with(operador())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PRIORIDAD.replace("monto", "x")))
                .andExpect(status().isBadRequest());
        when(boletos.emitir(any(), any(), eq(AmbitoDeBoleto.SOPORTE_OPERADOR)))
                .thenReturn(new CU153EmitirBoleto.BoletoEmitido("b".repeat(43), EN));
        mvc.perform(post("/conversaciones/soporte/atencion/tiempo-real/boletos").with(operador()))
                .andExpect(status().isCreated());
        when(bandeja.companeros(any())).thenReturn(List.of(autor));
        mvc.perform(get("/conversaciones/soporte/atencion/operadores").with(operador()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.elementos[0].soyYo").value(true));
        when(atender.presentarse(eq("Ana"), any())).thenReturn(autor);
        mvc.perform(put("/conversaciones/soporte/atencion/operadores/yo")
                        .with(operador())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"alias\":\"Ana\"}"))
                .andExpect(status().isOk());
    }
}
