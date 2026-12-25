package bo.aportaya.nucleofinanciero.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto;
import bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto.Archivo;
import bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto.Comprobado;
import bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto.Formato;
import bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto.Motivo;
import bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto.Pedido;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** CU-15 · {@code /extractos}: quien pasa, que sale y que se le dice a quien no tiene cuenta. */
@PruebaWeb(value = ExtractosController.class)
class ExtractosControllerWebTest {

    private static final String CUENTA = "eeeeeeee-0000-4000-8000-000000000001";
    private static final String PEDIDO =
            """
            {"cuentaBilleteraId":"%s","desde":"2026-11-01","hasta":"2026-11-30","formato":"%s"%s}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU15DescargarExtracto cu15;

    private org.springframework.test.web.servlet.ResultActions pedir(RequestPostProcessor sesion, String cuerpo)
            throws Exception {
        return mvc.perform(post("/extractos")
                .with(sesion)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    private Pedido pedidoRecibido() {
        var pedido = ArgumentCaptor.forClass(Pedido.class);
        verify(cu15).descargar(pedido.capture(), any());
        return pedido.getValue();
    }

    @Test
    @DisplayName("sin token 401; con un permiso de otro modulo 403; nada llega al caso de uso")
    void negativos() throws Exception {
        mvc.perform(post("/extractos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PEDIDO.formatted(CUENTA, "PDF", "")))
                .andExpect(status().isUnauthorized());
        pedir(Sesiones.como("PARTICIPANTE", "GRUPO_VER"), PEDIDO.formatted(CUENTA, "PDF", ""))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu15);
    }

    @Test
    @DisplayName("el PDF se baja con su nombre, no queda en ninguna cache y no va marcado como delegado")
    void pdf() throws Exception {
        when(cu15.descargar(any(), any())).thenReturn(new Archivo("extracto.pdf", Formato.PDF, new byte[] {1, 2}));

        pedir(Sesiones.como("PARTICIPANTE", "BILLETERA_VER"), PEDIDO.formatted(CUENTA, "PDF", ""))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(content().bytes(new byte[] {1, 2}))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"extracto.pdf\""))
                .andExpect(header().string("Cache-Control", "no-store"));

        assertThat(pedidoRecibido().delegado()).isFalse();
    }

    @Test
    @DisplayName("CU-134 · rechaza a una cuenta suspendida: que lo pida a Soporte, sin decir por que, y nada se genera")
    void suspendida() throws Exception {
        String texto = pedir(Sesiones.restringida("PARTICIPANTE", "BILLETERA_VER"), PEDIDO.formatted(CUENTA, "PDF", ""))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU15-09"))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        assertThat(texto).contains("Soporte").doesNotContainIgnoringCase("suspen", "medida", "bloque", "restring");
        verifyNoInteractions(cu15);
    }

    @Test
    @DisplayName("el permiso de terceros sale del token y el motivo, del cuerpo")
    void operador() throws Exception {
        when(cu15.descargar(any(), any())).thenReturn(new Archivo("extracto.csv", Formato.CSV, new byte[] {1}));

        pedir(
                        Sesiones.como("SOPORTE", "BILLETERA_VER_TERCEROS"),
                        PEDIDO.formatted(CUENTA, "CSV", ",\"motivo\":\"RECLAMO\""))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"));

        assertThat(pedidoRecibido().delegado()).isTrue();
        assertThat(pedidoRecibido().motivo()).hasValue(Motivo.RECLAMO);
    }

    @Test
    @DisplayName("400: un motivo fuera de la lista, un formato que no existe o un campo de mas")
    void entradaInvalida() throws Exception {
        for (String cuerpo : new String[] {
            PEDIDO.formatted(CUENTA, "PDF", ",\"motivo\":\"curiosidad\""),
            PEDIDO.formatted(CUENTA, "XLS", ""),
            PEDIDO.formatted(CUENTA, "PDF", ",\"delegado\":true")
        }) {
            pedir(Sesiones.como("PARTICIPANTE", "BILLETERA_VER"), cuerpo).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(cu15);
    }

    @Test
    @DisplayName("la comprobacion no pide sesion, y no dice nada mas que si es autentico, cuando y de que periodo")
    void comprobacion() throws Exception {
        when(cu15.comprobar(eq("BUENO"), any()))
                .thenReturn(Optional.of(new Comprobado(
                        OffsetDateTime.parse("2026-12-01T10:00:00Z"),
                        LocalDate.parse("2026-11-01"),
                        LocalDate.parse("2026-11-30"),
                        "ab".repeat(32))));
        when(cu15.comprobar(eq("MALO"), any())).thenReturn(Optional.empty());

        mvc.perform(post("/extractos/comprobacion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":\"BUENO\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.autentico").value(true))
                .andExpect(jsonPath("$.desde").value("2026-11-01"))
                .andExpect(jsonPath("$.huellaDelArchivo").value("ab".repeat(32)))
                .andExpect(jsonPath("$.length()").value(5));
        mvc.perform(post("/extractos/comprobacion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":\"MALO\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.autentico").value(false))
                .andExpect(jsonPath("$.huellaDelArchivo").doesNotExist());
    }
}
