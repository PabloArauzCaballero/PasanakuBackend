package bo.aportaya.identidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.CU04Autenticar;
import bo.aportaya.identidad.aplicacion.CU04StepUp;
import bo.aportaya.identidad.aplicacion.EmitirAcceso;
import bo.aportaya.identidad.aplicacion.RenovarSesion;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-04 · todo el personal abre su segundo factor: tambien el de un departamento sin acceso a datos ajenos (OPERADOR). */
@PruebaWeb(
        value = SesionesController.class,
        properties = {
            "aportaya.acceso.intentos-maximos=5",
            "aportaya.acceso.duracion-bloqueo=PT15M",
            "aportaya.acceso.vigencia-sesion=PT15M",
        })
@org.springframework.context.annotation.Import({CookieDeRefresco.class, ModuloDeMontoEstricto.class})
class SegundoFactorDelPersonalWebTest {

    private static final String DESAFIO = "cccccccc-0000-4000-8000-000000000013";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU04Autenticar cu04;

    @MockitoBean
    private EmitirAcceso emitirAcceso;

    @MockitoBean
    private RenovarSesion renovarSesion;

    @MockitoBean
    private CU04StepUp cu04StepUp;

    private org.springframework.test.web.servlet.ResultActions abrir(String rol) throws Exception {
        return mvc.perform(post("/sesiones/desafios")
                .with(Sesiones.como(rol))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"proposito\":\"ADMIN\"}"));
    }

    @Test
    @DisplayName("201 para BACKOFFICE y para OPERADOR; 403 para un participante, un socio y un servicio")
    void abre() throws Exception {
        when(cu04StepUp.abrir(eq("ADMIN"), any()))
                .thenReturn(new CU04StepUp.Desafio(UUID.fromString(DESAFIO), Instant.parse("2026-12-02T12:05:00Z")));
        for (String rol : List.of("BACKOFFICE", "OPERADOR")) {
            abrir(rol)
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.desafioId").value(DESAFIO));
        }
        for (String rol : List.of("PARTICIPANTE", "PORTAL_SOCIO", "SERVICIO_APORTES")) {
            abrir(rol)
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo").value("AP-SEG-01"));
        }
        verify(cu04StepUp, times(2)).abrir(eq("ADMIN"), any());
    }
}
