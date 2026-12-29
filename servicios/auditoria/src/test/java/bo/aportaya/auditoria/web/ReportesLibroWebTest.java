package bo.aportaya.auditoria.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.auditoria.aplicacion.CU58DescargarExportacion;
import bo.aportaya.auditoria.aplicacion.CU58EjecutarReporte;
import bo.aportaya.auditoria.aplicacion.CU58EntregarArchivo;
import bo.aportaya.auditoria.aplicacion.ConsultarHistorialDeReportes;
import bo.aportaya.auditoria.aplicacion.EscribirArchivo;
import bo.aportaya.auditoria.dominio.Publico;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-58 · que publico se le pide al archivo, con el token real: el cargo viaja entre los permisos. */
@PruebaWeb(ReportesController.class)
class ReportesLibroWebTest {

    private static final UUID EXPORTACION = UUID.fromString("a1000000-0000-4000-8000-000000000003");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU58EjecutarReporte cu58;

    @MockitoBean
    private CU58DescargarExportacion descargas;

    @MockitoBean
    private CU58EntregarArchivo entrega;

    @MockitoBean
    private ConsultarHistorialDeReportes historial;

    @ParameterizedTest(name = "cargo {0}: {1}")
    @CsvSource({"TESORERIA, LIBRO", "RISK_ANALYST, AREAS"})
    @DisplayName("el archivo abre las cifras del libro solo a los cargos de la lista")
    void publicoDelArchivo(String cargo, Publico esperado) throws Exception {
        when(entrega.ejecutar(any(), any()))
                .thenReturn(new CU58EntregarArchivo.Entrega(new byte[] {1}, EscribirArchivo.Formato.CSV));

        mvc.perform(post("/reportes/exportaciones/{id}/archivo", EXPORTACION)
                        .with(Sesiones.como("BACKOFFICE", "AUDITORIA_LEER", cargo))
                        .header("Idempotency-Key", "a1000000-0000-4000-8000-0000000000ff"))
                .andExpect(status().isOk());

        var quien = ArgumentCaptor.forClass(CU58EntregarArchivo.Quien.class);
        verify(entrega).ejecutar(any(), quien.capture());
        assertThat(quien.getValue().publico()).isEqualTo(esperado);
    }
}
