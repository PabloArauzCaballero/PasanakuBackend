package bo.aportaya.tarifas.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.tarifas.aplicacion.CU32AnularFactura;
import bo.aportaya.tarifas.aplicacion.CU32EmitirFactura;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-32 · quien puede pedir, ver y resolver la anulacion de una factura. */
@PruebaWeb(FacturasController.class)
@Import(AnulacionesWeb.class)
class AnulacionDeFacturaWebTest {

    private static final UUID ID = UUID.fromString("b6000000-0000-4000-8000-000000000009");
    private static final String PEDIDO =
            "{\"numeroFactura\":1,\"sucursal\":0,\"puntoVenta\":1,\"motivo\":\"motivo sintetico de prueba\"}";
    private static final String RECHAZO = "{\"motivo\":\"motivo sintetico de prueba\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU32AnularFactura anular;

    @MockitoBean
    private CU32EmitirFactura emitir;

    @MockitoBean
    private bo.aportaya.tarifas.aplicacion.ConsultarImpuestos impuestos;

    /** Ningun otro permiso abre nada; pedir no alcanza para resolver ni resolver para pedir. */
    @ParameterizedTest
    @CsvSource({
        "'',                               FACTURA_EMITIR",
        "'',                               FACTURA_ANULACION_APROBAR",
        "/{id}/aprobacion,                 FACTURA_ANULACION_PEDIR",
        "/{id}/aprobacion,                 FACTURA_EMITIR",
        "/{id}/rechazo,                    FACTURA_ANULACION_PEDIR",
        "/{id}/rechazo,                    FACTURA_EMITIR"
    })
    @DisplayName("sin el permiso de ese acto es 403 y no llega al caso de uso")
    void sinPermiso(String sufijo, String permiso) throws Exception {
        String cuerpo = sufijo.isEmpty() ? PEDIDO : RECHAZO;
        mvc.perform(post("/facturas/anulaciones" + sufijo, ID)
                        .with(Sesiones.como("CONTABILIDAD", permiso))
                        .header("Idempotency-Key", ID.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isForbidden());
        verifyNoInteractions(anular);
    }

    @Test
    @DisplayName("quien pide no resuelve el pedido, ni el propio ni uno ajeno: 403 al aprobar y al rechazar")
    void quienPideNoResuelve() throws Exception {
        mvc.perform(post("/facturas/anulaciones/{id}/aprobacion", ID)
                        .with(Sesiones.como("CONTABILIDAD", "FACTURA_ANULACION_PEDIR"))
                        .header("Idempotency-Key", ID.toString()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/facturas/anulaciones/{id}/rechazo", ID)
                        .with(Sesiones.como("CONTABILIDAD", "FACTURA_ANULACION_PEDIR"))
                        .header("Idempotency-Key", ID.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(RECHAZO))
                .andExpect(status().isForbidden());
        verifyNoInteractions(anular);
    }

    @Test
    @DisplayName("la lista la ve quien pide o quien aprueba; otro permiso es 403 y sin sesion 401")
    void verLaLista() throws Exception {
        when(anular.panorama(any())).thenReturn(new CU32AnularFactura.Panorama(false, List.of()));
        for (String permiso : List.of("FACTURA_ANULACION_PEDIR", "FACTURA_ANULACION_APROBAR")) {
            mvc.perform(get("/facturas/anulaciones").with(Sesiones.como("CONTABILIDAD", permiso)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.habilitada").value(false));
        }
        mvc.perform(get("/facturas/anulaciones").with(Sesiones.como("CONTABILIDAD", "FACTURA_EMITIR")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/facturas/anulaciones")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("un motivo corto, de puros espacios, o un campo de mas es 400")
    void entradaInvalida() throws Exception {
        for (String cuerpo : List.of(
                PEDIDO.replace("motivo sintetico de prueba", "corto"),
                PEDIDO.replace("motivo sintetico de prueba", "            "),
                PEDIDO.replace("}", ",\"estado\":\"APROBADA\"}"))) {
            mvc.perform(post("/facturas/anulaciones")
                            .with(Sesiones.como("CONTABILIDAD", "FACTURA_ANULACION_PEDIR"))
                            .header("Idempotency-Key", ID.toString())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(cuerpo))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(anular);
    }

    @Test
    @DisplayName("en la siembra, solo Contabilidad pide y solo Direccion aprueba: ningun cargo tiene los dos permisos")
    void quienPideNoAprueba() throws Exception {
        var semilla = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(java.nio.file.Path.of("..", "..", "infra", "seeders", "minimos", "10-roles-y-permisos.json")
                        .toFile());
        assertThat(rolesCon(semilla, "FACTURA_ANULACION_PEDIR")).containsExactly("CONTABILIDAD");
        assertThat(rolesCon(semilla, "FACTURA_ANULACION_APROBAR")).containsExactly("DIRECCION");
    }

    private static List<String> rolesCon(com.fasterxml.jackson.databind.JsonNode semilla, String permiso) {
        return semilla.findParents("rol_id").stream()
                .filter(f -> f.path("permiso_id").path("codigo").asText().equals(permiso))
                .map(f -> f.path("rol_id").path("codigo").asText())
                .toList();
    }
}
