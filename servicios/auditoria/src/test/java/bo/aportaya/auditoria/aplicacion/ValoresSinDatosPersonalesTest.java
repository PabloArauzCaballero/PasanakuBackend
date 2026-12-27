package bo.aportaya.auditoria.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Datos inventados. */
class ValoresSinDatosPersonalesTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static String limpio(String json) throws Exception {
        return ValoresSinDatosPersonales.de(JSON.readTree(json)).toString();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"documento\":{\"numero\":1234567}}",
                "{\"documento\":{\"tipo\":\"CI\",\"partes\":[12,345,67]}}",
                "{\"telefonos\":[71234567]}",
                "{\"cuenta\":10002345678}",
                "{\"numero\":1234567}",
                "{\"identificacion\":1234567}",
                "{\"montoCuenta\":\"71234567\"}",
                "{\"montoCuenta\":71234567}",
                "{\"documentoId\":1234567}",
                "{\"montoDocumento\":1234567}",
                "{\"tel\":71234567}",
                "{\"telefono\":{\"antes\":71234567,\"despues\":\"71234567\"}}",
                "{\"fechaNacimiento\":\"1990-03-04\",\"nombres\":\"Ana\"}",
                "{\"numero\":1234567.0}",
                "[1234567, [\"71234567\"]]",
                "1234567"
            })
    @DisplayName("rechaza dejar pasar un documento, telefono o cuenta, venga como numero, texto, lista u objeto")
    void tapa(String json) throws Exception {
        assertThat(limpio(json)).contains("•••").doesNotContain("234567", "2345678", "345", "1990", "Ana");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"montoPendiente\":\"15000\",\"moneda\":\"BOB\"}",
                "{\"montoPendiente\":15000}",
                "{\"clave\":\"entregas.plazo\",\"version\":12,\"activo\":true,\"nada\":null}",
                "{\"cuentaId\":\"0f6199ea-0000-4000-8000-000000000001\",\"roles\":[\"SOPORTE\"]}"
            })
    @DisplayName("limite: importes, identificadores, versiones y nombres de ajuste quedan como estaban")
    void conserva(String json) throws Exception {
        assertThat(limpio(json)).isEqualTo(json);
    }
}
