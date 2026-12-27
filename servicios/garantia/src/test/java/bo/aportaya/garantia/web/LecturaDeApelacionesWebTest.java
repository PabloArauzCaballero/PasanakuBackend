package bo.aportaya.garantia.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento;
import bo.aportaya.garantia.aplicacion.CU27RestringirDeudor;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente;
import bo.aportaya.garantia.aplicacion.ReclamosEnCurso;
import bo.aportaya.garantia.aplicacion.UnaApelacion;
import bo.aportaya.garantia.aplicacion.UnaApelacion.Impedimento;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** H3.S6.M2 · la cola de apelaciones y el motivo obligatorio (garantia 5.3.0). La base real: CU25LecturaDeApelacionesTest. */
@PruebaWeb(IncumplimientosController.class)
class LecturaDeApelacionesWebTest {

    private static final UUID EXPEDIENTE = UUID.fromString("b3000000-0000-4000-8000-000000000011");
    private static final OffsetDateTime T = OffsetDateTime.parse("2026-12-01T10:00:00Z");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.garantia.aplicacion.AvisarDeNuevo avisarDeNuevo;

    @MockitoBean
    private bo.aportaya.garantia.aplicacion.ConsultarMisExpedientes misExpedientes;

    @MockitoBean
    private CU25DeclararIncumplimiento cu25;

    @MockitoBean
    private bo.aportaya.garantia.aplicacion.AdministradorDelGrupo administradorDelGrupo;

    @MockitoBean
    private bo.aportaya.garantia.aplicacion.DeclararConLaObligacionDeSuDueno declarador;

    @MockitoBean
    private ApelacionDelDescargo apelacionDelDescargo;

    @MockitoBean
    private CU27RestringirDeudor cu27;

    @MockitoBean
    private CU66ReemplazarParticipante cu66;

    @MockitoBean
    private ReclamosEnCurso reclamosEnCurso;

    @MockitoBean
    private ConsultarExpediente lectura;

    private static UnaApelacion apelacion(Optional<Impedimento> impedimento) {
        return new UnaApelacion(
                EXPEDIENTE,
                "EXP-TEST-0001",
                "APORTE_IMPAGO",
                "GRAVE",
                Dinero.de("500.00", Moneda.BOB),
                "PRESENTADA",
                "El banco demoro el abono",
                T,
                T.plusDays(5),
                null,
                null,
                impedimento);
    }

    private ResultActions lista(RequestPostProcessor sesion, String consulta) throws Exception {
        var peticion = get("/incumplimientos/apelaciones" + consulta);
        return mvc.perform(sesion == null ? peticion : peticion.with(sesion));
    }

    private static RequestPostProcessor cumplimiento() {
        return Sesiones.como("BACKOFFICE", "INCUMPLIMIENTO_RESOLVER");
    }

    @Test
    @DisplayName("la cola viaja paginada, con el plazo y el impedimento de quien pregunta, sin alegato ni personas")
    void colaPaginada() throws Exception {
        when(lectura.apelaciones(eq(1), eq(25), any(), any()))
                .thenReturn(new ConsultarExpediente.PaginaDeApelaciones(
                        List.of(apelacion(Optional.of(Impedimento.RESOLVIO_EL_DESCARGO)), apelacion(Optional.empty())),
                        41));

        lista(cumplimiento(), "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pagina").value(1))
                .andExpect(jsonPath("$.limite").value(25))
                .andExpect(jsonPath("$.total").value(41))
                .andExpect(jsonPath("$.items[0].expedienteId").value(EXPEDIENTE.toString()))
                .andExpect(jsonPath("$.items[0].resolverAntesDe").isNotEmpty())
                .andExpect(jsonPath("$.items[0].impedimento").value("RESOLVIO_EL_DESCARGO"))
                .andExpect(jsonPath("$.items[1].impedimento").value((Object) null))
                .andExpect(jsonPath("$.items[0].argumento").doesNotExist())
                .andExpect(jsonPath("$.items[0].usuarioId").doesNotExist());
    }

    @Test
    @DisplayName("el expediente trae la apelacion con lo que alego la persona")
    void expedienteConApelacion() throws Exception {
        when(lectura.expediente(eq(EXPEDIENTE), any(), any()))
                .thenReturn(new ConsultarExpediente.Vista(
                        EXPEDIENTE,
                        "EXP-TEST-0001",
                        "APORTE_IMPAGO",
                        "GRAVE",
                        "EN_GESTION_COBRANZA",
                        Dinero.de("500.00", Moneda.BOB),
                        30,
                        0,
                        T,
                        T.plusDays(5),
                        Optional.empty(),
                        Optional.of(apelacion(Optional.empty())),
                        List.of(),
                        Optional.empty()));

        mvc.perform(get("/incumplimientos/{id}", EXPEDIENTE).with(cumplimiento()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.apelacion.estado").value("PRESENTADA"))
                .andExpect(jsonPath("$.apelacion.argumento").value("El banco demoro el abono"))
                .andExpect(jsonPath("$.apelacion.impedimento").value((Object) null));
    }

    @Test
    @DisplayName("rechaza · 403 sin el permiso y 401 sin sesion: no se lee nada")
    void sinElPermiso() throws Exception {
        for (var sesion : List.of(
                Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR"),
                Sesiones.como("BACKOFFICE", "CUMPLIMIENTO_CASOS", "COBRANZA_GESTIONAR"),
                Sesiones.como("PARTICIPANTE"),
                Sesiones.sinPermisos())) {
            lista(sesion, "").andExpect(status().isForbidden());
        }
        lista(null, "").andExpect(status().isUnauthorized());
        verifyNoInteractions(lectura);
    }

    @Test
    @DisplayName("rechaza · 400: pagina y limite fuera de dominio no llegan al caso de uso")
    void paginacionFueraDeDominio() throws Exception {
        for (String consulta : List.of("?limite=0", "?limite=101", "?pagina=0")) {
            lista(cumplimiento(), consulta).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(lectura);
    }

    @ParameterizedTest(name = "[{index}]")
    @ValueSource(strings = {"", "   ", "\\n \\t"})
    @DisplayName("rechaza · 400: resolver sin motivo, o con solo espacios, no llega al caso de uso")
    void sinMotivo(String motivo) throws Exception {
        resolver(motivo).andExpect(status().isBadRequest());
        verifyNoInteractions(apelacionDelDescargo);
    }

    @Test
    @DisplayName("un motivo de varias lineas es valido")
    void motivoDeVariasLineas() throws Exception {
        when(apelacionDelDescargo.resolver(any(), any()))
                .thenReturn(new ApelacionDelDescargo.SalidaResolucionDeApelacion(EXPEDIENTE, "ACEPTADA", "SUBSANADO"));
        resolver("El extracto\\n\\nlo confirma").andExpect(status().isOk());
        verify(apelacionDelDescargo).resolver(any(), any());
    }

    private ResultActions resolver(String motivo) throws Exception {
        return mvc.perform(post("/incumplimientos/{id}/descargo/apelacion/resolucion", EXPEDIENTE)
                .with(cumplimiento())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"aceptada\":true,\"resolucion\":\"" + motivo + "\"}"));
    }
}
