package bo.aportaya.publicidad.socios;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.socios.aplicacion.VentasDelSocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.VentaDelSocio;
import bo.aportaya.publicidad.web.SociosController;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** H2.S5.M4 · el contrato HTTP de las ventas: sin totales, monto en cadena, sin datos del comprador; 401/403/404. */
@PruebaWeb(SociosController.class)
class VentasDelSocioWebTest {

    static final UUID SOCIO = UUID.fromString("5a000000-0000-4000-8000-0000000000e9");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private VentasDelSocio ventas;

    @Test
    @DisplayName("ventas: 200 una fila por compra, sin totales ni datos del comprador")
    void listar() throws Exception {
        var v = new VentaDelSocio(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Taza",
                new BigDecimal("100.00"),
                "BOB",
                "PAGADA",
                OffsetDateTime.of(2026, 12, 5, 12, 0, 0, 0, ZoneOffset.UTC),
                null,
                null,
                null,
                OffsetDateTime.parse("2026-12-20T10:00:00Z"));
        when(ventas.listar(eq(SOCIO), isNull(), eq(20), isNull(), any()))
                .thenReturn(new VentasDelSocio.Pagina(List.of(v), Optional.empty()));
        mvc.perform(get("/socios/" + SOCIO + "/ventas").with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].monto.monto").value("100.00"))
                .andExpect(jsonPath("$.items[0].comprador").value("Cliente de AportaYa"))
                .andExpect(jsonPath("$.total").doesNotExist());
    }

    @Test
    @DisplayName("ventas: ATENCION 403 AP-CU150-02, otro socio 404, operador sin PORTAL_SOCIO 403, sin sesión 401")
    void negativos() throws Exception {
        when(ventas.listar(eq(SOCIO), isNull(), eq(20), isNull(), any()))
                .thenThrow(ErrorDeSocio.rolInsuficiente("AP-CU150-02"))
                .thenThrow(ErrorDeSocio.noEncontrado());
        mvc.perform(get("/socios/" + SOCIO + "/ventas").with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-CU150-02"));
        mvc.perform(get("/socios/" + SOCIO + "/ventas").with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/socios/" + SOCIO + "/ventas")
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/socios/" + SOCIO + "/ventas")).andExpect(status().isUnauthorized());
    }
}
