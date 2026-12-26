package bo.aportaya.aportes.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.PagarCuotaConfirmada;
import bo.aportaya.aportes.aplicacion.ConsultarEstadoDelParticipante;
import bo.aportaya.aportes.aplicacion.ConsultarMisCompromisos;
import bo.aportaya.aportes.aplicacion.ConsultarPrimeraCuota;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDelPeriodo;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDiario;
import bo.aportaya.aportes.aplicacion.GenerarObligacionesDelPeriodo;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.dominio.Compromiso;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

/**
 * La mitad PRODUCTORA de {@code contratos/pactos/nucleo-financiero-aportes-mis-compromisos.json}: el controlador real, con el caso de
 * uso doblado, responde exactamente los ejemplos. La lectura contra PostgreSQL la prueba {@code CU21MisCompromisosTest}.
 */
@PruebaWeb(AportesController.class)
@MockitoBean(
        types = {
            CU21CobrarAporte.class,
            PagarCuotaConfirmada.class,
            ConsultarEstadoDelParticipante.class,
            ConsultarPrimeraCuota.class,
            ConsultarRecaudoDelPeriodo.class,
            ConsultarRecaudoDiario.class,
            GenerarObligacionesDelPeriodo.class,
            HechosDeGrupos.class
        })
class MisCompromisosWebTest {

    private static final String PACTO = "contratos/pactos/nucleo-financiero-aportes-mis-compromisos.json";
    private static final String RUTA = "/aportes/mis-compromisos";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarMisCompromisos compromisos;

    private static String ejemplo(String id) throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(raiz.resolve(PACTO))) {
            raiz = raiz.getParent();
        }
        for (JsonNode i : new ObjectMapper()
                .readTree(Files.readString(raiz.resolve(PACTO)))
                .path("interacciones")) {
            if (id.equals(i.path("id").asText())) {
                return i.at("/respuesta/ejemplo").toString();
            }
        }
        throw new IllegalStateException("el pacto no tiene " + id);
    }

    @Test
    @DisplayName("200 con los ejemplos del pacto: con cuotas, y sin ningun grupo")
    void respondeElPacto() throws Exception {
        when(compromisos.ejecutar(any()))
                .thenReturn(List.of(new Compromiso("BOB", new BigDecimal("300.00"), new BigDecimal("1200.00"), 3)))
                .thenReturn(List.of());
        for (String caso : List.of("con-cuotas", "sin-grupos")) {
            mvc.perform(get(RUTA).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                    .andExpect(status().isOk())
                    .andExpect(content().json(ejemplo(caso), JsonCompareMode.STRICT));
        }
    }

    @Test
    @DisplayName("503 con Retry-After si grupos no contesta: no se informa cero")
    void gruposNoContesta() throws Exception {
        when(compromisos.ejecutar(any())).thenThrow(new ServicioNoDisponible(CodigoError.de(21, 7), "no se sabe", 5));
        mvc.perform(get(RUTA).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "5"))
                .andExpect(jsonPath("$.codigo").value("AP-CU21-07"));
    }

    @Test
    @DisplayName("rechaza · sin BILLETERA_VER es 403 y sin token es 401: ninguno llega a preguntar")
    void sinPermisoNiToken() throws Exception {
        mvc.perform(get(RUTA).with(Sesiones.sinPermisos())).andExpect(status().isForbidden());
        mvc.perform(get(RUTA)).andExpect(status().isUnauthorized());
        verifyNoInteractions(compromisos);
    }
}
