package bo.aportaya.tarifas.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.tarifas.aplicacion.CU132RegistroDeParametros;
import bo.aportaya.tarifas.aplicacion.CU34PublicarTarifario;
import bo.aportaya.tarifas.aplicacion.CU35CerrarLiquidacion;
import bo.aportaya.tarifas.aplicacion.CU36ResolverPrecio;
import bo.aportaya.tarifas.aplicacion.ConsultarCostosDeProveedor;
import bo.aportaya.tarifas.aplicacion.ConsultarTarifarioVigente;
import bo.aportaya.tarifas.aplicacion.ConsultarTarifarios;
import bo.aportaya.tarifas.dominio.VersionDelParametro;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * L10 · {@code POST /tarifas/parametros/versiones/{id}/rechazo} en el borde. Quien rechaza sale de su token y es otra
 * persona que quien propuso; el motivo se valida en el contrato. Matriz negativa: misma persona, rol insuficiente, sin
 * token, motivo corto, campo no declarado. Datos sintéticos.
 */
@PruebaWeb(TarifasController.class)
@Import(ParametrosWeb.class)
@MockitoBean(
        types = {
            CotizacionesDelDolarWeb.class,
            ConsultarCostosDeProveedor.class,
            ConsultarTarifarioVigente.class,
            ConsultarTarifarios.class,
            CU34PublicarTarifario.class,
            CU35CerrarLiquidacion.class,
            CU36ResolverPrecio.class,
        })
class RechazoDeParametroWebTest {

    private static final UUID VERSION = UUID.fromString("c1320000-0000-4000-8000-000000000007");
    private static final String CLAVE = "c1320000-0000-4000-8000-0000000000fe";
    private static final String PERMISO = "TARIFARIO_PARAMETRO_DECIDIR";
    private static final String MOTIVO = "La referencia del acta no coincide con el valor.";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PropuestasWeb propuestasWeb;

    @MockitoBean
    private CU132RegistroDeParametros cu132;

    private static VersionDelParametro rechazada() {
        return new VersionDelParametro(
                VERSION,
                UUID.randomUUID(),
                "DIAS_DE_GRACIA",
                Optional.empty(),
                new BigDecimal("5.000000"),
                Optional.empty(),
                OffsetDateTime.parse("2026-12-01T00:00:00Z"),
                "Acta sintética",
                "REF-PRUEBA-1",
                LocalDate.parse("2026-11-20"),
                Sesiones.USUARIO,
                Optional.empty(),
                "RECHAZADA",
                Optional.of(Sesiones.OTRO_USUARIO),
                Optional.of(MOTIVO));
    }

    private ResultActions rechazar(RequestPostProcessor quien, String cuerpo) throws Exception {
        return mvc.perform(post("/tarifas/parametros/versiones/{v}/rechazo", VERSION)
                .with(quien)
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    private static String cuerpo(String motivo) {
        return "{\"motivo\":\"" + motivo + "\"}";
    }

    @Test
    @DisplayName("Correcto · otra persona rechaza con motivo (200): la respuesta nombra quién rechazó y por qué")
    void otraPersonaRechaza() throws Exception {
        when(cu132.propuestaPor(eq(VERSION), any())).thenReturn(Sesiones.USUARIO);
        when(cu132.rechazar(eq(VERSION), eq(MOTIVO), any())).thenReturn(rechazada());

        rechazar(
                        Sesiones.enSesion(Sesiones.OTRO_USUARIO, UUID.randomUUID(), "ADMIN_PLATAFORMA", PERMISO),
                        cuerpo(MOTIVO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("RECHAZADA"))
                .andExpect(jsonPath("$.aprobadoPor").isEmpty())
                .andExpect(jsonPath("$.rechazadoPor").value(Sesiones.OTRO_USUARIO.toString()))
                .andExpect(jsonPath("$.motivoRechazo").value(MOTIVO));
    }

    @Test
    @DisplayName("Inválido · quien propuso no rechaza lo suyo, ni desde otra sesión (422 AP-CU132-03)")
    void mismaPersonaNoRechaza() throws Exception {
        when(cu132.propuestaPor(eq(VERSION), any())).thenReturn(Sesiones.USUARIO);

        rechazar(Sesiones.enSesion(Sesiones.USUARIO, UUID.randomUUID(), "ADMIN_PLATAFORMA", PERMISO), cuerpo(MOTIVO))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU132-03"));
        verify(cu132, never()).rechazar(any(), any(), any());
    }

    @Test
    @DisplayName("Límite · un motivo de 9 caracteres, ausente o con un campo no declarado es 400 y no se rechaza nada")
    void motivoFueraDelContrato() throws Exception {
        var quien = Sesiones.enSesion(Sesiones.OTRO_USUARIO, UUID.randomUUID(), "ADMIN_PLATAFORMA", PERMISO);
        rechazar(quien, cuerpo("123456789")).andExpect(status().isBadRequest());
        rechazar(quien, "{}").andExpect(status().isBadRequest());
        rechazar(quien, "{\"motivo\":\"" + MOTIVO + "\",\"rechazadoPor\":\"" + Sesiones.OTRO_USUARIO + "\"}")
                .andExpect(status().isBadRequest());
        verify(cu132, never()).rechazar(any(), any(), any());
    }

    @Test
    @DisplayName("Inválido · rol insuficiente recibe 403 y sin token 401; no se llama al caso de uso")
    void sinPermisoNiToken() throws Exception {
        rechazar(Sesiones.comoOtro("ADMIN_PLATAFORMA", "TARIFARIO_PUBLICAR"), cuerpo(MOTIVO))
                .andExpect(status().isForbidden());
        mvc.perform(post("/tarifas/parametros/versiones/{v}/rechazo", VERSION)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo(MOTIVO)))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(cu132);
    }
}
