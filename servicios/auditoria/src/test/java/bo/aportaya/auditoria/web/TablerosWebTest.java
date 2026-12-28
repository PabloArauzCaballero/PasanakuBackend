package bo.aportaya.auditoria.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.auditoria.aplicacion.CU130GobernarFichaDeTabla;
import bo.aportaya.auditoria.aplicacion.CU131RevisarColumna;
import bo.aportaya.auditoria.aplicacion.CU240ArmarTablero;
import bo.aportaya.auditoria.aplicacion.CU240ArmarTablero.Vista;
import bo.aportaya.auditoria.aplicacion.CU241CompartirTablero;
import bo.aportaya.auditoria.aplicacion.CatalogoDeDatosVigente;
import bo.aportaya.auditoria.dominio.AreaDeTablero;
import bo.aportaya.auditoria.dominio.Tablero;
import bo.aportaya.auditoria.dominio.Tablero.Armado;
import bo.aportaya.auditoria.dominio.Tablero.Tarjeta;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** CU-240 y CU-241 · lo que solo se ve en HTTP: quien entra, el cuerpo estricto y que puede ver lo dice la sesion. */
@PruebaWeb(IndicadoresController.class)
class TablerosWebTest {

    private static final UUID ID = UUID.fromString("00000000-0000-4000-8000-000000000240");
    private static final String BASE = "/indicadores/tableros";
    private static final String UNO = BASE + "/" + ID;
    private static final String CUERPO =
            "{\"nombre\":\"Caja\",\"granularidad\":\"MES\",\"tarjetas\":[{\"codigo\":\"SALDO_CARGADO\",\"forma\":\"LINEA\"}]}";

    private static final String CAMBIO = CUERPO.replace("}]}", "}],\"version\":1}");
    private static final String AREAS = "{\"areas\":[\"FINANCIERO\"],\"version\":2}";

    @Autowired
    private MockMvc mvc;

    // Catalogo de datos · H2: comparte controlador; no se llama aca.

    // Sistemas › Incidentes: comparte controlador; no se llama aca.

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.ConsultarIncidentesOperativos consultarIncidentes;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.OutboxPorServicio outboxPorServicio;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.ConsultarCatalogoDeDatos consultarCatalogo;

    @MockitoBean
    private CatalogoDeDatosVigente vigente;

    @MockitoBean
    private CU130GobernarFichaDeTabla cu130;

    @MockitoBean
    private CU131RevisarColumna cu131;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.CU98PublicarTablero cu98;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.EndpointsDelDia endpointsDelDia;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.SaludDeServicios saludDeServicios;

    @MockitoBean
    private CU240ArmarTablero cu240;

    @MockitoBean
    private CU241CompartirTablero cu241;

    private static Vista vista(boolean propio, Set<String> sinPermiso) {
        return new Vista(
                new Tablero(
                        ID,
                        UUID.randomUUID(),
                        new Armado("Caja", "MES", List.of(new Tarjeta("SALDO_CARGADO", "LINEA"))),
                        Set.of(AreaDeTablero.FINANCIERO),
                        3,
                        OffsetDateTime.parse("2026-12-25T12:00:00Z")),
                propio,
                sinPermiso);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder pedido, String cuerpo) {
        return pedido.contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    private static MockHttpServletRequestBuilder crear(String cuerpo) {
        return json(post(BASE).header("Idempotency-Key", UUID.randomUUID()), cuerpo);
    }

    @Test
    @DisplayName("tableros: guarda con las familias y las áreas de la sesión, no con algo del pedido")
    void crea() throws Exception {
        when(cu240.crear(any(), any(), any())).thenReturn(vista(true, Set.of()));

        mvc.perform(crear(CUERPO).with(Sesiones.como("TESORERIA", "TABLERO_FINANCIERO_VER")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(ID.toString()))
                .andExpect(jsonPath("$.propio").value(true))
                .andExpect(jsonPath("$.tarjetas[0].forma").value("LINEA"))
                .andExpect(jsonPath("$.areas[0]").value("FINANCIERO"))
                .andExpect(jsonPath("$.duenoId").doesNotExist());
        verify(cu240)
                .crear(
                        any(),
                        eq(new Armado("Caja", "MES", List.of(new Tarjeta("SALDO_CARGADO", "LINEA")))),
                        argThat(l -> l.duenos().equals(Set.of("Tesorería", "Contabilidad", "Riesgos"))
                                && l.areas().equals(Set.of(AreaDeTablero.FINANCIERO))));
    }

    @Test
    @DisplayName("tableros: la tarjeta que no puede ver viene marcada")
    void marcaLoQueNoPuedeVer() throws Exception {
        when(cu240.ver(eq(ID), any())).thenReturn(vista(false, Set.of("SALDO_CARGADO")));
        mvc.perform(get(UNO).with(Sesiones.como("COMERCIAL", "TABLERO_COMERCIAL_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.propio").value(false))
                .andExpect(jsonPath("$.tarjetas[0].sinPermiso").value(true));
    }

    @Test
    @DisplayName("rechaza a quien no tiene ningún tablero en todas las rutas, y sin sesión, 401")
    void sinPermiso() throws Exception {
        for (var pedido : List.of(
                get("/indicadores/disponibles"),
                get("/indicadores/tableros"),
                crear(CUERPO),
                get("/indicadores/tableros/{tableroId}", ID),
                json(put("/indicadores/tableros/{tableroId}", ID), CAMBIO),
                delete("/indicadores/tableros/{tableroId}", ID).param("version", "1"),
                post("/indicadores/tableros/{tableroId}/copias", ID).header("Idempotency-Key", UUID.randomUUID()),
                put("/indicadores/tableros/{tableroId}/dueno", ID).param("version", "1"),
                json(put("/indicadores/tableros/{tableroId}/areas", ID), AREAS))) {
            mvc.perform(pedido.with(Sesiones.como("SOPORTE", "BILLETERA_OPERAR")))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get("/indicadores/tableros")).andExpect(status().isUnauthorized());
        verifyNoInteractions(cu240, cu241);
    }

    @Test
    @DisplayName("tableros: de cada indicador dice qué áreas lo ven, y tomar uno pide TABLERO_COMPARTIR")
    void areasYTomar() throws Exception {
        when(cu240.disponibles(any()))
                .thenReturn(List.of(
                        new bo.aportaya.auditoria.dominio.IndicadorDisponible("TASA_MORA", "RIESGO", "Riesgos", "x"),
                        new bo.aportaya.auditoria.dominio.IndicadorDisponible(
                                "REPORTES", "CUMPLIMIENTO", "Sin área", "x")));
        mvc.perform(get("/indicadores/disponibles").with(Sesiones.como("AUDITOR_INTERNO", "AUDITORIA_LEER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].areas[0]").value("FINANCIERO"))
                .andExpect(jsonPath("$.items[1].areas").isEmpty());

        mvc.perform(put(UNO + "/dueno")
                        .param("version", "2")
                        .with(Sesiones.como("TESORERIA", "TABLERO_FINANCIERO_VER")))
                .andExpect(status().isForbidden());
        when(cu241.tomar(eq(ID), eq(2), any())).thenReturn(vista(true, Set.of()));
        mvc.perform(put(UNO + "/dueno")
                        .param("version", "2")
                        .with(Sesiones.como("TESORERIA", "TABLERO_FINANCIERO_VER", "TABLERO_COMPARTIR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.propio").value(true));
    }

    @Test
    @DisplayName("rechaza compartir con solo el permiso de ver; con TABLERO_COMPARTIR, sí")
    void compartirPideSuPermiso() throws Exception {
        mvc.perform(json(put(UNO + "/areas"), AREAS).with(Sesiones.como("TESORERIA", "TABLERO_FINANCIERO_VER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu241);

        when(cu241.compartir(eq(ID), eq(2), eq(Set.of(AreaDeTablero.FINANCIERO)), any()))
                .thenReturn(vista(true, Set.of()));
        mvc.perform(json(put(UNO + "/areas"), AREAS)
                        .with(Sesiones.como("TESORERIA", "TABLERO_FINANCIERO_VER", "TABLERO_COMPARTIR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(3));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"nombre\":\"a\\u0000b\",\"granularidad\":\"MES\",\"tarjetas\":[{\"codigo\":\"A\",\"forma\":\"LINEA\"}]}",
                "{\"nombre\":\"  \",\"granularidad\":\"MES\",\"tarjetas\":[{\"codigo\":\"A\",\"forma\":\"LINEA\"}]}",
                "{\"nombre\":\"x\",\"granularidad\":\"SIGLO\",\"tarjetas\":[{\"codigo\":\"A\",\"forma\":\"LINEA\"}]}",
                "{\"nombre\":\"x\",\"granularidad\":\"MES\",\"tarjetas\":[]}",
                "{\"nombre\":\"x\",\"granularidad\":\"MES\",\"tarjetas\":[{\"codigo\":\"a; DROP\",\"forma\":\"LINEA\"}]}",
                "{\"nombre\":\"x\",\"granularidad\":\"MES\",\"tarjetas\":[{\"codigo\":\"A\",\"forma\":\"LINEA\"}],\"duenoId\":\"otro\"}"
            })
    @DisplayName("rechaza un cuerpo inválido o con campos que no se declararon")
    void cuerpoEstricto(String cuerpo) throws Exception {
        mvc.perform(crear(cuerpo).with(Sesiones.como("TESORERIA", "TABLERO_FINANCIERO_VER")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu240);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"?pagina=0", "?pagina=x", "?limite=0", "?limite=51", "/no-es-un-id"})
    @DisplayName("tableros: rechaza con 400 AP-VAL-02 la pagina, el limite y el id fuera del contrato")
    void parametrosInvalidos(String resto) throws Exception {
        mvc.perform(get(BASE + resto).with(Sesiones.como("TESORERIA", "TABLERO_FINANCIERO_VER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-02"));
        verifyNoInteractions(cu240);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "{\"nombre\":\"Caja\",\"granularidad\":\"SIGLO\",\"tarjetas\":[{\"codigo\":\"SALDO_CARGADO\",\"forma\":\"LINEA\"}]}",
                "{\"nombre\":\"Caja\",\"granularidad\":\"MES\",\"tarjetas\":[null]}",
                "{\"nombre\":\"Caja\",\"granularidad\":\"MES\",\"tarjetas\":[]}",
                "{\"nombre\":\"   \",\"granularidad\":\"MES\",\"tarjetas\":[{\"codigo\":\"SALDO_CARGADO\",\"forma\":\"LINEA\"}]}"
            })
    @DisplayName("tableros: rechaza con 400 el armado con un periodo que no existe, una tarjeta nula o sin nombre")
    void armadoInvalido(String cuerpo) throws Exception {
        mvc.perform(crear(cuerpo).with(Sesiones.como("TESORERIA", "TABLERO_FINANCIERO_VER")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu240);
    }
}
