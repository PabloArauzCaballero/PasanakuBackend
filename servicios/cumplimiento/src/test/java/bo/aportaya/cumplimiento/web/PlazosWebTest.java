package bo.aportaya.cumplimiento.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.cumplimiento.aplicacion.ConsultarPlazos;
import bo.aportaya.cumplimiento.aplicacion.ConsultarPlazos.Pagina;
import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento;
import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento.Cursor;
import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento.Situacion;
import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento.Tipo;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-06 · la lectura de plazos: permiso, respuesta minima y paginado. */
@PruebaWeb(UifController.class)
@Import(PlazosWeb.class)
class PlazosWebTest {

    private static final String RUTA = "/uif/plazos";
    private static final UUID ID = UUID.fromString("c9000000-0000-4000-8000-000000000266");
    private static final OffsetDateTime VENCE = OffsetDateTime.parse("2030-06-16T04:00:00Z");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarPlazos consulta;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.RegistrarRevisionDeConocimiento revisiones;

    @MockitoBean
    private OperacionesUifWeb operaciones;

    @MockitoBean
    private TableroDeCumplimientoWeb tablero;

    @MockitoBean
    private AccionesDeCumplimientoWeb acciones;

    @Test
    @DisplayName("200: tipo, dia y situacion; lo sin plazo va sin fecha; los totales son de todo")
    void lista() throws Exception {
        var vencido = new PlazoDeCumplimiento(
                Tipo.RECLAMO,
                ID,
                Optional.of("REC-1"),
                Optional.of(VENCE),
                Optional.of(LocalDate.of(2030, 6, 15)),
                Situacion.VENCIDO);
        var sinPlazo = new PlazoDeCumplimiento(
                Tipo.ALERTA_SIN_ANALISTA,
                ID,
                Optional.of("ALTA"),
                Optional.empty(),
                Optional.empty(),
                Situacion.SIN_PLAZO);
        when(consulta.pagina(eq(Optional.of(new Cursor(VENCE, ID))), eq(2), any()))
                .thenReturn(new Pagina(
                        List.of(vencido, sinPlazo),
                        Map.of(Situacion.VENCIDO, 7, Situacion.POR_VENCER, 3, Situacion.SIN_PLAZO, 1),
                        Optional.of(Cursor.despuesDe(sinPlazo))));
        mvc.perform(get(RUTA)
                        .param("limite", "2")
                        .param("despuesDe", VENCE.toString())
                        .param("despuesDeId", ID.toString())
                        .with(Sesiones.como("BACKOFFICE", "CUMPLIMIENTO_REPORTAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].venceEl").value("2030-06-15"))
                .andExpect(jsonPath("$.items[0].situacion").value("VENCIDO"))
                .andExpect(jsonPath("$.items[1].venceEl").isEmpty())
                .andExpect(jsonPath("$.vencidos").value(7))
                .andExpect(jsonPath("$.porVencer").value(3))
                .andExpect(jsonPath("$.sinPlazo").value(1))
                .andExpect(jsonPath("$.proximoDespuesDe").value("9999-12-31T00:00:00Z"))
                .andExpect(jsonPath("$.proximoDespuesDeId").value(ID.toString()));
    }

    @Test
    @DisplayName("rechaza: 401 sin token, 403 sin el permiso, 400 con un limite fuera de rango")
    void sinPermiso() throws Exception {
        mvc.perform(get(RUTA)).andExpect(status().isUnauthorized());
        for (var sesion : List.of(
                Sesiones.como("PARTICIPANTE", "PARTICIPANTE"),
                Sesiones.como("BACKOFFICE", "AUDITORIA_LEER"),
                Sesiones.como("BACKOFFICE", "CUMPLIMIENTO_ALERTAS"),
                Sesiones.sinPermisos())) {
            mvc.perform(get(RUTA).with(sesion)).andExpect(status().isForbidden());
        }
        mvc.perform(get(RUTA).param("limite", "101").with(Sesiones.como("BACKOFFICE", "CUMPLIMIENTO_REPORTAR")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(consulta);
    }
}
