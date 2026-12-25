package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaRespuesta;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El rechazo del banco dice de quien era la entrega, con exactamente los campos del pacto con notificaciones. */
class DesembolsoRechazadoRepositorioTest extends EscenarioDeDesembolso {

    @Test
    @DisplayName("una cuenta cerrada deja un evento con la persona, el importe y su moneda")
    void diceDeQuien() throws Exception {
        Caso c = caso(true, true);
        var orden = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "des-dice-quien"), tesoreria));

        transaccion.execute(t -> desembolsoCU.anotarRespuesta(
                new EntradaRespuesta(orden.ordenId(), arranco(), false, null, "CUENTA_CERRADA", "Cuenta cerrada"),
                c.ctx()));

        var json = new ObjectMapper();
        var carga = json.readTree((String) dsl.fetchValue(
                "SELECT payload::text FROM entregas.evento_dominio WHERE tipo = 'entregas.desembolso_rechazado' AND agregado_id = ?",
                orden.ordenId()));
        var campos = json.readTree(Files.readString(Path.of("")
                        .toAbsolutePath()
                        .resolve("../../contratos/pactos/entregas-notificaciones-desembolso-rechazado.json")
                        .normalize()))
                .path("campos");
        assertThat(carga.fieldNames()).toIterable().containsExactlyInAnyOrderElementsOf(campos::fieldNames);
        assertThat(carga.path("usuarioId").asText())
                .isEqualTo(c.ctx().usuarioId().toString());
        assertThat(carga.path("moneda").asText()).isEqualTo("BOB");
    }
}
