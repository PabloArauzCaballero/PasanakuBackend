package bo.aportaya.nucleofinanciero.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado;
import bo.aportaya.nucleofinanciero.aplicacion.CU192ControlarElLibro;
import bo.aportaya.nucleofinanciero.aplicacion.CU193ExportarElLibro;
import bo.aportaya.nucleofinanciero.aplicacion.CierreDiarioDesdeContabilidad;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDeAsientos;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarTesoreria;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-192 y CU-193 · quien no puede leer el libro no llega ni a preguntarle. Contra la base: {@code CU192*Test}. */
@PruebaWeb(ContabilidadController.class)
@MockitoBean(
        types = {ConsultarTesoreria.class, CierreDiarioDesdeContabilidad.class, CU13LiberarRetencionDelMercado.class})
class ControlContableWebTest {

    private static final String ID = "eeeeeeee-0000-4000-8000-000000000081";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU192ControlarElLibro control;

    @MockitoBean
    private CU193ExportarElLibro exportador;

    @MockitoBean
    private ConsultarLibroDeAsientos libro;

    @ParameterizedTest(name = "{0}")
    @DisplayName(
            "libro y control · sin sesion 401; una persona, un socio y un operador sin el permiso 403; nadie lee nada")
    @ValueSource(
            strings = {
                "/contabilidad/operaciones/RECARGA/" + ID,
                "/contabilidad/operaciones/ENTREGA?ids=" + ID,
                "/contabilidad/control",
                "/contabilidad/control/movimientos-por-revisar",
                "/contabilidad/control/asientos-que-no-cuadran",
                "/contabilidad/asientos",
                "/contabilidad/asientos/exportacion"
            })
    void matrizNegativa(String ruta) throws Exception {
        mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        mvc.perform(get(ruta).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER", "BILLETERA_OPERAR")))
                .andExpect(status().isForbidden());
        mvc.perform(get(ruta).with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO"))).andExpect(status().isForbidden());
        mvc.perform(get(ruta).with(Sesiones.como("BACKOFFICE", "RECLAMO_VER", "BILLETERA_VER_TERCEROS")))
                .andExpect(status().isForbidden());
        // La bitacora no es el libro: estos roles tienen AUDITORIA_LEER y su codigo viaja en el token.
        for (String rol : new String[] {
            "SYSTEMS_ADMIN", "INTERNAL_IDENTITY_ADMIN", "FRAUD_ANALYST", "RESPONSABLE_SEGURIDAD", "ADMIN_PLATAFORMA"
        }) {
            mvc.perform(get(ruta).with(Sesiones.como("BACKOFFICE", rol, "AUDITORIA_LEER")))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(control, exportador, libro);
    }

    @Test
    @DisplayName("operaciones · pedir la de otra persona sin el permiso del libro es 403, tenga o no asiento")
    void operacionAjena() throws Exception {
        var persona = Sesiones.como("PARTICIPANTE", "BILLETERA_VER");
        mvc.perform(get("/contabilidad/operaciones/{clase}/{operacionId}", "RETIRO", ID)
                        .with(persona))
                .andExpect(status().isForbidden());
        mvc.perform(get("/contabilidad/operaciones/{clase}", "RETIRO")
                        .param("ids", ID)
                        .with(persona))
                .andExpect(status().isForbidden());
        verifyNoInteractions(control);
    }

    @Test
    @DisplayName("operaciones · una clase que no existe, ninguna o mas de cien: 400 sin leer")
    void entradaInvalida() throws Exception {
        var auditor = Sesiones.como("BACKOFFICE", "CONTABILIDAD_LIBRO_LEER");
        mvc.perform(get("/contabilidad/operaciones/INVENTADA/" + ID).with(auditor))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/contabilidad/operaciones/ENTREGA").with(auditor)).andExpect(status().isBadRequest());
        String[] muchas = new String[101];
        java.util.Arrays.setAll(muchas, i -> java.util.UUID.randomUUID().toString());
        mvc.perform(get("/contabilidad/operaciones/ENTREGA")
                        .param("ids", muchas)
                        .with(auditor))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/contabilidad/control/movimientos-por-revisar")
                        .param("limite", "101")
                        .with(auditor))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(control, exportador, libro);
    }
}
