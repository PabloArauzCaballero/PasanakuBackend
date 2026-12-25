package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 170: lo avisado vale para esa persona, y los periodos sin nada que avisar no frenan a los demas. */
class CobroSinCuentaOtroTitularRepositorioTest extends BaseDeCobroSinCuenta {

    @Test
    @DisplayName("si el turno pasa a otra persona despues del primer aviso, la nueva empieza de cero")
    void otroTitularDespuesDelPrimero() {
        var c = conPozoListo();
        avisar.avisar(c.e().periodoId());
        pasan(1);
        UUID nueva = pasaAOtra(c, 2);

        assertThat(avisar.avisar(c.e().periodoId())).isTrue();
        assertThat(avisar.avisar(c.e().periodoId())).as("una vez").isFalse();
        assertThat(publicadosA(c, nueva)).containsExactly("RETENIDO FALTA");
        pasan(2);
        assertThat(avisar.avisar(c.e().periodoId()))
                .as("los tres dias cuentan desde su aviso")
                .isFalse();
        pasan(1);
        assertThat(avisar.avisar(c.e().periodoId())).isTrue();
        assertThat(publicadosA(c, nueva)).containsExactly("RETENIDO FALTA", "RECORDATORIO FALTA");
        assertThat(publicadosA(c, c.usuario())).containsExactly("RETENIDO FALTA");
    }

    @Test
    @DisplayName("si pasa a otra despues del recordatorio, la vuelta la encuentra igual, y Tesoreria ya no la cuenta")
    void otroTitularDespuesDelRecordatorio() {
        var c = conPozoListo();
        avisar.avisar(c.e().periodoId());
        pasan(3);
        avisar.avisar(c.e().periodoId());
        assertThat(publicadosA(c, c.usuario())).containsExactly("RETENIDO FALTA", "RECORDATORIO FALTA");
        int esperando = avisar.esperandoCuenta();
        UUID nueva = pasaAOtra(c, 2);

        hora = Instant.now().plus(Duration.ofDays(3)).plusSeconds(5);
        avisar.correr(1000, Duration.ZERO);

        assertThat(publicadosA(c, nueva)).containsExactly("RETENIDO FALTA");
        assertThat(avisar.esperandoCuenta()).isEqualTo(esperando - 1);
    }

    @Test
    @DisplayName("limite: los periodos vencidos sin pozo completo no le quitan el lugar al que si espera")
    void losVencidosNoOcupanLugar() {
        var vencidos = IntStream.range(0, 6).mapToObj(i -> conTurno()).toList();
        vencidos.forEach(v -> avisar.abrir(abierto(v, -60)));
        var c = conPozoListo();
        // Lo que dejaron las otras pruebas del contenedor no compite por el lugar.
        dslFixtura.execute(
                """
                UPDATE entregas.estado_saga SET estado = 'COMPLETADA'
                 WHERE tipo_saga = 'cuenta-de-cobro' AND clave_negocio <> ALL (?::text[])""",
                (Object) Stream.concat(vencidos.stream(), Stream.of(c))
                        .map(v -> v.e().periodoId().toString())
                        .toArray(String[]::new));
        dslFixtura.execute(
                "UPDATE entregas.estado_saga SET actualizado_en = now() WHERE clave_negocio = ?",
                c.e().periodoId().toString());
        hora = hora.plusSeconds(5);

        avisar.correr(1, Duration.ZERO);

        assertThat(publicados(c)).containsExactly("RETENIDO FALTA");
    }
}
