package bo.aportaya.publicidad.socios;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.socios.aplicacion.CU146PerfilDelSocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.PerfilDelSocio;
import bo.aportaya.publicidad.web.SociosController;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * H2.S4.M1 · el contrato HTTP del perfil: un campo protegido es 422 AP-CU146-01 con el campo ANTES de la validacion
 * generica; uno desconocido 400 AP-VAL-01; VENTAS 403; el operador sin PORTAL_SOCIO 403; sin sesion 401. Datos SINTETICOS.
 */
@PruebaWeb(SociosController.class)
class PerfilDelSocioWebTest {

    static final UUID SOCIO = UUID.fromString("5a000000-0000-4000-8000-0000000000c9");
    static final String RUTA = "/socios/" + SOCIO + "/perfil";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU146PerfilDelSocio cu146;

    static PerfilDelSocio perfil() {
        return new PerfilDelSocio(
                SOCIO,
                "Comercio de prueba",
                "1234567",
                "SEPREC-1",
                "Calle de prueba",
                true,
                null,
                "Tazas",
                "Comercio",
                "HOGAR",
                "contacto@ejemplo.bo",
                null,
                "ACTIVO");
    }

    @Test
    @DisplayName("ver: 200 con los campos protegidos listados y el representante sin nombre real")
    void ver() throws Exception {
        when(cu146.ver(eq(SOCIO), any())).thenReturn(perfil());
        mvc.perform(get(RUTA).with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.camposProtegidos[1]").value("razonSocial"))
                .andExpect(jsonPath("$.categoriaPrincipal").value("HOGAR"));
        mvc.perform(get(RUTA).with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
        mvc.perform(get(RUTA)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("editar con razonSocial: 422 AP-CU146-01 con el campo; con un campo desconocido: 400 AP-VAL-01")
    void protegidoYDesconocido() throws Exception {
        mvc.perform(patch(RUTA)
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"descripcion\":\"x\",\"razonSocial\":\"Otra\"}")
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU146-01"))
                .andExpect(jsonPath("$.detalle.campo").value("razonSocial"));
        mvc.perform(patch(RUTA)
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estado\":\"ACTIVO\"}")
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-01"))
                .andExpect(jsonPath("$.detalle.campo").value("estado"));
        verifyNoInteractions(cu146);
    }

    @Test
    @DisplayName("editar: 200 para el ADMIN; VENTAS 403 AP-CU145-03; teléfono mal formado o logo de más de 500 400")
    void editar() throws Exception {
        when(cu146.editar(eq(SOCIO), any(), any()))
                .thenReturn(perfil())
                .thenThrow(ErrorDeSocio.rolInsuficiente("AP-CU145-03"));
        for (int esperado : new int[] {200, 403}) {
            mvc.perform(patch(RUTA)
                            .header("Idempotency-Key", UUID.randomUUID())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"descripcion\":\"Tazas\"}")
                            .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                    .andExpect(status().is(esperado));
        }
        mvc.perform(patch(RUTA)
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"telefonoContacto\":\"abc\"}")
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isBadRequest());
        // L1-B12: @Size sobre la URI del logo valida el largo (501 caracteres → 400, nunca 500).
        mvc.perform(patch(RUTA)
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"logoUrl\":\"https://ejemplo.bo/" + "a".repeat(482) + "\"}")
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName(
            "editar con logoUrl javascript:, data:, http: o sin host: 400 AP-VAL-01 con campo logoUrl y el caso de "
                    + "uso no se llama; https con host pasa (R0-641 #8)")
    void logoSoloHttps() throws Exception {
        for (String malo : new String[] {
            "javascript:alert(1)", "data:image/png;base64,AAAA", "http://169.254.169.254/latest", "https:///sin-host"
        }) {
            mvc.perform(patch(RUTA)
                            .header("Idempotency-Key", UUID.randomUUID())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"logoUrl\":\"" + malo + "\"}")
                            .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.codigo").value("AP-VAL-01"))
                    .andExpect(jsonPath("$.detalle.campo").value("logoUrl"));
        }
        verifyNoInteractions(cu146);
        when(cu146.editar(eq(SOCIO), any(), any())).thenReturn(perfil());
        mvc.perform(patch(RUTA)
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"logoUrl\":\"https://ejemplo.bo/logo.png\"}")
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("editar con un campo desconocido ANTES de uno protegido: 422 AP-CU146-01 con el protegido "
            + "(los protegidos se revisan primero, R0-641 BAJA-1)")
    void protegidoAntesQueDesconocido() throws Exception {
        mvc.perform(patch(RUTA)
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"otro\":1,\"razonSocial\":\"Otra\"}")
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU146-01"))
                .andExpect(jsonPath("$.detalle.campo").value("razonSocial"));
        verifyNoInteractions(cu146);
    }
}
