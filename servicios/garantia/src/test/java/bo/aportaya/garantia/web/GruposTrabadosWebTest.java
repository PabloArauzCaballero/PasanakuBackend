package bo.aportaya.garantia.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.garantia.aplicacion.AdministradorDelGrupo;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante;
import bo.aportaya.garantia.aplicacion.CU67DisolverConCifrasDeSusDuenos;
import bo.aportaya.garantia.aplicacion.CU67DisolverGrupo;
import bo.aportaya.garantia.aplicacion.ConsultarGruposTrabados;
import bo.aportaya.garantia.dominio.CuadreDeDisolucion;
import bo.aportaya.garantia.dominio.Firmeza.Situacion;
import bo.aportaya.garantia.dominio.ReemplazoVivo;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** «Grupos en problemas» · el contrato HTTP, quien puede y quien no, y lo apagado. Datos SINTETICOS. */
@PruebaWeb(GarantiaController.class)
class GruposTrabadosWebTest {

    private static final UUID GRUPO = UUID.fromString("b5000000-0000-4000-8000-000000000001");
    private static final UUID REEMPLAZO = UUID.fromString("b5000000-0000-4000-8000-000000000002");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarGruposTrabados trabados;

    @MockitoBean
    private AdministradorDelGrupo administrador;

    @MockitoBean
    private CU66ReemplazarParticipante cu66;

    @MockitoBean
    private CU67DisolverGrupo cu67;

    @MockitoBean
    private CU67DisolverConCifrasDeSusDuenos cu67ConCifras;

    @Test
    @DisplayName("la lista: 200 con situación, días y si las acciones están apagadas; no dice quién es la persona")
    void lista() throws Exception {
        var atraso = new ConsultarGruposTrabados.Atraso(
                UUID.randomUUID(),
                "EXP-1",
                "NOTIFICADO",
                Situacion.FIRME,
                36,
                Dinero.de("300.00", Moneda.BOB),
                true,
                OffsetDateTime.parse("2026-12-01T12:00:00Z"),
                Optional.of(new ReemplazoVivo(REEMPLAZO, "PROPUESTO")));
        when(trabados.listar(eq(1), eq(20), any(), any()))
                .thenReturn(new ConsultarGruposTrabados.Pagina(
                        List.of(new ConsultarGruposTrabados.Grupo(
                                GRUPO, OffsetDateTime.parse("2026-11-01T12:00:00Z"), List.of(atraso))),
                        1,
                        false));
        mvc.perform(get("/garantia/grupos-trabados").with(Sesiones.como("SOPORTE", "PARTICIPANTES_LEER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accionesHabilitadas").value(false))
                .andExpect(jsonPath("$.items[0].atrasos[0].situacion").value("FIRME"))
                .andExpect(jsonPath("$.items[0].atrasos[0].diasDeAtraso").value(36))
                .andExpect(jsonPath("$.items[0].atrasos[0].reemplazo.estado").value("PROPUESTO"))
                .andExpect(jsonPath("$.items[0].atrasos[0].usuarioId").doesNotExist());
    }

    @Test
    @DisplayName("la vista previa: 200 con el detalle; 503 si no se sabe de quién es una cifra")
    void vistaPrevia() throws Exception {
        Dinero cien = Dinero.de("100.00", Moneda.BOB);
        Dinero cero = Dinero.de("0.00", Moneda.BOB);
        when(trabados.vistaPrevia(eq(GRUPO), any(), any()))
                .thenReturn(new CuadreDeDisolucion.Resultado(
                        cien,
                        cien,
                        cero,
                        List.of(new CuadreDeDisolucion.Liquidacion(UUID.randomUUID(), cien, cero, cien, cero))))
                .thenThrow(new ServicioNoDisponible(CodigoError.de(67, 8), "sin titular", 30));
        var riesgos = Sesiones.como("RESPONSABLE_RIESGOS", "BILLETERA_VER_TERCEROS");
        mvc.perform(get("/garantia/grupos/{id}/disolucion/vista-previa", GRUPO).with(riesgos))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alcanzaConLoQueHay").value(true))
                .andExpect(jsonPath("$.diferencia.monto").value("0.00"))
                .andExpect(jsonPath("$.liquidaciones[0].aDevolver.monto").value("100.00"));
        mvc.perform(get("/garantia/grupos/{id}/disolucion/vista-previa", GRUPO).with(riesgos))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("AP-CU67-08"));
    }

    @Test
    @DisplayName("sin sesión 401; un participante o quien organiza 403; un límite fuera de rango 400: no se lee nada")
    void nadieMas() throws Exception {
        var participante = Sesiones.como("PARTICIPANTE");
        var organiza = Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR");
        mvc.perform(get("/garantia/grupos-trabados")).andExpect(status().isUnauthorized());
        mvc.perform(get("/garantia/grupos-trabados").with(participante)).andExpect(status().isForbidden());
        mvc.perform(get("/garantia/grupos-trabados").with(organiza)).andExpect(status().isForbidden());
        mvc.perform(get("/garantia/grupos/{id}/disolucion/vista-previa", GRUPO)).andExpect(status().isUnauthorized());
        mvc.perform(get("/garantia/grupos/{id}/disolucion/vista-previa", GRUPO).with(participante))
                .andExpect(status().isForbidden());
        mvc.perform(get("/garantia/grupos/{id}/disolucion/vista-previa", GRUPO).with(organiza))
                .andExpect(status().isForbidden());
        mvc.perform(get("/garantia/grupos-trabados?limite=51").with(Sesiones.como("SOPORTE", "PARTICIPANTES_LEER")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(trabados);
    }

    @Test
    @DisplayName("apagado: ejecutar un reemplazo y disolver responden 422 con un código claro")
    void apagado() throws Exception {
        when(cu66.ejecutar(eq(REEMPLAZO), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(66, 9), "Todavia no se puede ejecutar un reemplazo."));
        when(cu67ConCifras.iniciar(eq(GRUPO), any(), any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(67, 7), "Todavia no se puede disolver un grupo."));
        var organiza = Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR");
        mvc.perform(post("/garantia/reemplazos/{id}/ejecucion", REEMPLAZO).with(organiza))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU66-09"));
        mvc.perform(post("/garantia/grupos/{id}/disolucion", GRUPO)
                        .with(organiza)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"causal\":\"ACUERDO\",\"motivo\":\"Motivo de prueba\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU67-07"));
    }
}
