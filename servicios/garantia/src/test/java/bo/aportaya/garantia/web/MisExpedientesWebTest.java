package bo.aportaya.garantia.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.garantia.aplicacion.AdministradorDelGrupo;
import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento;
import bo.aportaya.garantia.aplicacion.CU27RestringirDeudor;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente;
import bo.aportaya.garantia.aplicacion.ConsultarMisExpedientes;
import bo.aportaya.garantia.aplicacion.ConsultarMisExpedientes.MiCaso;
import bo.aportaya.garantia.aplicacion.ConsultarMisExpedientes.MiEvidencia;
import bo.aportaya.garantia.aplicacion.ConsultarMisExpedientes.Pagina;
import bo.aportaya.garantia.aplicacion.DeclararConLaObligacionDeSuDueno;
import bo.aportaya.garantia.aplicacion.ReclamosEnCurso;
import bo.aportaya.garantia.dominio.Firmeza.Situacion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.plataforma.web.seguridad.PermitidoEnRestriccion;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Condicion 66 · la persona lee y contesta sus expedientes, tambien con la cuenta suspendida (CU-134). El caso de uso va
 * mockeado: que solo vea los suyos lo prueba {@code CU25MisExpedientesTest} contra la base con el rol real.
 */
@PruebaWeb(IncumplimientosController.class)
class MisExpedientesWebTest {

    private static final UUID ID = UUID.fromString("e4000000-0000-4000-8000-000000000001");
    private static final OffsetDateTime T = OffsetDateTime.parse("2026-12-28T14:00:00Z");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private RequestMappingHandlerMapping rutas;

    @MockitoBean
    private bo.aportaya.garantia.aplicacion.AvisarDeNuevo avisarDeNuevo;

    @MockitoBean
    private ConsultarMisExpedientes mios;

    @MockitoBean
    private CU25DeclararIncumplimiento cu25;

    @MockitoBean
    private AdministradorDelGrupo administrador;

    @MockitoBean
    private DeclararConLaObligacionDeSuDueno declarador;

    @MockitoBean
    private ApelacionDelDescargo apelacion;

    @MockitoBean
    private CU27RestringirDeudor cu27;

    @MockitoBean
    private CU66ReemplazarParticipante cu66;

    @MockitoBean
    private ReclamosEnCurso reclamos;

    @MockitoBean
    private ConsultarExpediente lectura;

    private static MiCaso caso(OffsetDateTime hasta) {
        return new MiCaso(
                ID,
                "EXP-TEST-0001",
                "APORTE_IMPAGO",
                Dinero.de("200.00", Moneda.BOB),
                T,
                UUID.randomUUID(),
                Situacion.EN_PLAZO_DE_DESCARGO,
                hasta,
                null,
                List.of(new MiEvidencia("LOG_SISTEMA", "Cuota vencida", T)),
                Optional.empty(),
                Optional.empty());
    }

    @Test
    @DisplayName("correcto · con la sesion restringida ve su caso y su fecha, sin severidad ni referencias internas")
    void veSuCaso() throws Exception {
        when(mios.uno(eq(ID), any())).thenReturn(caso(T.plusDays(7)));
        mvc.perform(get("/incumplimientos/mios/{id}", ID).with(Sesiones.restringida("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacion").value("EN_PLAZO_DE_DESCARGO"))
                .andExpect(jsonPath("$.montoInvolucrado.monto").value("200.00"))
                .andExpect(jsonPath("$.descargoHasta").exists())
                .andExpect(jsonPath("$.evidencias[0].descripcion").value("Cuota vencida"))
                .andExpect(jsonPath("$.evidencias[0].urlArchivo").doesNotExist())
                .andExpect(jsonPath("$.severidad").doesNotExist())
                .andExpect(jsonPath("$.usuarioId").doesNotExist());
    }

    @Test
    @DisplayName("limite · «mios» es la lista, no un expediente llamado asi; sin aviso guardado la fecha es null")
    void lista() throws Exception {
        when(mios.listar(eq(1), eq(25), any())).thenReturn(new Pagina(List.of(caso(null)), 1));
        mvc.perform(get("/incumplimientos/mios").with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].descargoHasta").value(org.hamcrest.Matchers.nullValue()));
        verifyNoInteractions(lectura);
    }

    @Test
    @DisplayName("invalido · el ajeno y el inexistente son el mismo 404 AP-CU25-02")
    void ajeno() throws Exception {
        when(mios.uno(any(), any())).thenThrow(new ConsultarExpediente.ExpedienteNoEncontrado());
        mvc.perform(get("/incumplimientos/mios/{id}", ID).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU25-02"));
    }

    @Test
    @DisplayName("invalido · sin sesion 401, sin el rol 403 y paginas fuera de dominio 400, sin leer nada")
    void rechazos() throws Exception {
        for (String ruta : new String[] {"/incumplimientos/mios", "/incumplimientos/mios/" + ID}) {
            mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
            mvc.perform(get(ruta).with(Sesiones.restringida(Sesiones.ROL_SIN_NADA)))
                    .andExpect(status().isForbidden());
        }
        for (String consulta : new String[] {"?pagina=0", "?limite=0", "?limite=51"}) {
            mvc.perform(get("/incumplimientos/mios" + consulta).with(Sesiones.como("PARTICIPANTE")))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(mios);
    }

    @Test
    @DisplayName("invalido · un descargo vacio o de mas de 2000 letras es 400 y no llega al caso de uso")
    void descargoFueraDeDominio() throws Exception {
        for (String argumento : new String[] {"", "a".repeat(2001)}) {
            mvc.perform(post("/incumplimientos/{id}/descargo", ID)
                            .with(Sesiones.restringida("PARTICIPANTE"))
                            .contentType(APPLICATION_JSON)
                            .content("{\"argumento\":\"" + argumento + "\",\"evidenciasJson\":\"[]\"}"))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(cu25);
    }

    @Test
    @DisplayName("CU-134 · son las unicas rutas de este controlador abiertas a una cuenta suspendida")
    void lasUnicasAbiertas() {
        assertThat(rutas.getHandlerMethods().values().stream()
                        .filter(m -> m.hasMethodAnnotation(PermitidoEnRestriccion.class)
                                || m.getBeanType().isAnnotationPresent(PermitidoEnRestriccion.class))
                        .map(HandlerMethod::getMethod)
                        .map(java.lang.reflect.Method::getName))
                .containsExactlyInAnyOrder(
                        "listarMisExpedientes", "consultarMiExpediente", "presentarDescargo", "apelarDescargo");
    }

    @Test
    @DisplayName("CU-134 · con la sesion restringida las otras lecturas del controlador siguen cerradas")
    void lasDemasCerradas() throws Exception {
        mvc.perform(get("/incumplimientos/{id}", ID)
                        .with(Sesiones.restringida("BACKOFFICE", "INCUMPLIMIENTO_RESOLVER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(lectura);
    }
}
