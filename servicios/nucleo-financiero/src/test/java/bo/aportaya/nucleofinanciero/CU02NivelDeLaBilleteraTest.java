package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.AplicarNivelDeDiligencia.Resultado;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 106 · la diligencia que aprueba Cumplimiento cambia el nivel de la billetera, y con el los topes. Rol real. */
class CU02NivelDeLaBilleteraTest extends BaseDeNivelDeDiligencia {

    @Test
    @DisplayName(
            "rechaza: lo que su tope viejo no permite; despues de aprobada la diligencia se acepta; queda el rastro")
    void operaPorEncimaDelTopeViejo() {
        assertThat(recargar("400.00")).isEqualTo(422);

        assertThat(aplicar("ESTANDAR", LUNES)).isEqualTo(Resultado.CAMBIADO);

        assertThat(recargar("400.00")).isEqualTo(201);
        assertThat(saldos(deAna)).isEqualTo("400.00/0.00");
        assertThat(rastro(deAna)).containsExactly("SIMPLIFICADA>ESTANDAR");
    }

    @Test
    @DisplayName(
            "reintento: el mismo aviso dos veces cambia una; publicado de nuevo con otro id y la misma fecha, ninguna")
    void repetido() {
        var aviso = aprobada(ana, "ESTANDAR", LUNES);

        assertThat(niveles.aplicar(aviso)).isEqualTo(Resultado.CAMBIADO);
        assertThat(niveles.aplicar(aviso)).isEqualTo(Resultado.DUPLICADO);
        assertThat(aplicar("ESTANDAR", LUNES)).isEqualTo(Resultado.SIN_CAMBIO);

        assertThat(rastro(deAna)).hasSize(1);
    }

    @Test
    @DisplayName("concurrencia: dos decisiones que llegan cruzadas dejan la ultima decidida, no la ultima recibida")
    void cruzadas() {
        assertThat(aplicar("REFORZADA", MARTES)).isEqualTo(Resultado.CAMBIADO);
        assertThat(aplicar("ESTANDAR", LUNES)).isEqualTo(Resultado.SIN_CAMBIO);

        assertThat(nivelDe(deAna)).isEqualTo("REFORZADA");
        assertThat(rastro(deAna)).containsExactly("SIMPLIFICADA>REFORZADA");
    }

    @Test
    @DisplayName("rechaza: REFORZADA no es «mas que» ESTANDAR: rigen sus propios topes, aunque sean menores")
    void reforzadaUsaSusTopes() {
        aplicar("ESTANDAR", LUNES);
        aplicar("REFORZADA", MARTES);

        assertThat(recargar("400.00")).isEqualTo(422);
        assertThat(recargar("200.00")).isEqualTo(201);
    }

    @Test
    @DisplayName("cuadre: lo usado en el mes sigue contando al subir y al volver: un cambio de nivel no regala cupo")
    void loConsumidoSigueContando() {
        IntStream.range(0, 3).forEach(i -> assertThat(recargar("100.00")).isEqualTo(201));
        assertThat(recargar("1.00")).as("300 de 300").isEqualTo(422);

        aplicar("ESTANDAR", LUNES);
        assertThat(consumidoEnElMes(deAna, "ESTANDAR")).isEqualTo("300.00 en 3");
        assertThat(recargar("500.00")).isEqualTo(201);
        assertThat(recargar("201.00")).as("quedan 200 de 1000").isEqualTo(422);

        aplicar("REFORZADA", MARTES);
        assertThat(consumidoEnElMes(deAna, "REFORZADA")).isEqualTo("800.00 en 4");
        assertThat(recargar("1.00")).as("ya paso los 600 de su nivel nuevo").isEqualTo(422);

        aplicar("SIMPLIFICADA", MARTES.plusDays(1));
        assertThat(consumidoEnElMes(deAna, "SIMPLIFICADA"))
                .as("reemplaza los 300 de antes, no los suma")
                .isEqualTo("800.00 en 4");
    }

    @Test
    @DisplayName(
            "concurrencia: el mismo aviso y otros dos a la vez dejan un nivel, el ultimo decidido, y ninguno falla")
    void aLaVez() {
        var estandar = aprobada(ana, "ESTANDAR", LUNES);
        var avisos = java.util.List.of(estandar, estandar, aprobada(ana, "REFORZADA", MARTES), estandar);

        var todos = avisos.stream()
                .map(a -> CompletableFuture.supplyAsync(() -> niveles.aplicar(a)))
                .toList();
        todos.forEach(CompletableFuture::join);

        assertThat(nivelDe(deAna)).isEqualTo("REFORZADA");
        assertThat(rastro(deAna)).last().asString().endsWith(">REFORZADA");
    }

    @Test
    @DisplayName(
            "rechaza: un nivel que no es de billetera se rechaza, y sin billetera todavia se reintenta sin marcarlo")
    void invalidos() {
        for (String malo : new String[] {"CONTINUA", "BASICO", "estandar", ""}) {
            assertThatThrownBy(() -> aplicar(malo, LUNES)).as(malo).isInstanceOf(IllegalArgumentException.class);
        }
        var temprano = aprobada(fixtura.usuario(), "ESTANDAR", LUNES);
        assertThatThrownBy(() -> niveles.aplicar(temprano)).isInstanceOf(IllegalStateException.class);

        UUID tardia = fixtura.billetera(temprano.usuarioId(), "SIMPLIFICADA", BigDecimal.ZERO);
        assertThat(niveles.aplicar(temprano)).isEqualTo(Resultado.CAMBIADO);
        assertThat(nivelDe(tardia)).isEqualTo("ESTANDAR");
    }

    @Test
    @DisplayName("rls: solo cambia la billetera de esa persona; la de otra, la puente y una cerrada quedan igual")
    void soloLaSuya() {
        UUID deBaja = fixtura.usuario();
        UUID cerrada = fixtura.billetera(deBaja, "SIMPLIFICADA", BigDecimal.ZERO);
        dslFixtura.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET estado = 'CERRADA', fecha_cierre = now() WHERE id = ?",
                cerrada);

        aplicar("REFORZADA", LUNES);
        assertThat(niveles.aplicar(aprobada(deBaja, "REFORZADA", LUNES))).isEqualTo(Resultado.SIN_CAMBIO);

        assertThat(nivelDe(deAna)).isEqualTo("REFORZADA");
        assertThat(nivelDe(cerrada)).isEqualTo("SIMPLIFICADA");
        assertThat(nivelDe(billetera)).isEqualTo("ESTANDAR");
        assertThat(nivelDe(puente)).isEqualTo("SIMPLIFICADA");
    }
}
