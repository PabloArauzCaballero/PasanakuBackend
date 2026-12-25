package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.DesembolsoAutomatico;
import bo.aportaya.entregas.aplicacion.EntregaAutomatica.Resultado;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Quien se retiro no cobra la bolsa: lo suyo vuelve como devolucion, y las dos cosas a la vez es pagarle dos veces. La salida
 * se prueba antes, en el medio y despues de ordenar. PostgreSQL real; {@code grupos} y {@code aportes} son dobles.
 */
class CU133TurnoSinDuenoTest extends BaseDeSagaAutomatica {

    @Test
    @DisplayName(
            "antes · se fue y los demas completan el periodo: ni entrega ni orden, y queda anotado que hay plata retenida")
    void seFueAntes() {
        var c = conTurno();
        aportesConfirma(c, "6000.00");
        cuentaDelBeneficiario(c, true);
        titularesDoble.seFue();
        int antes = automatica.retenidas();

        assertThat(automatica.recibir(aviso(c, "COMPLETO"))).isEqualTo(Resultado.RETENIDA_SIN_TITULAR);
        assertThat(automatica.avanzar(c.e().periodoId())).isEqualTo(Resultado.RETENIDA_SIN_TITULAR);

        assertThat(entregas(c)).isZero();
        assertThat(estadoDeLaSaga(c)).isEqualTo("INICIADA");
        assertThat(automatica.retenidas()).isEqualTo(antes + 1);
    }

    @Test
    @DisplayName("en el medio · la entrega ya estaba autorizada a su nombre esperando la cuenta: se fue y no se ordena")
    void seFueConLaEntregaAutorizada() {
        var c = conTurno();
        aportesConfirma(c, "6000.00");
        proveedorElegido = java.util.Optional.empty();
        assertThat(automatica.recibir(aviso(c, "COMPLETO"))).isEqualTo(Resultado.ESPERA_DESTINO);
        UUID entrega = entregaDe(c);
        cuentaDelBeneficiario(c, true);
        proveedorElegido = java.util.Optional.of(fixtura.proveedor());

        titularesDoble.seFue();

        // Tambien preguntando directo al paso que ordena, sin pasar por el fondeo.
        assertThat(desembolso.avanzar(
                        entrega,
                        c.e().periodoId(),
                        "BILLETERA_MOVIL",
                        UUID.randomUUID().toString()))
                .isEqualTo(DesembolsoAutomatico.Resultado.SIN_TITULAR);
        assertThat(automatica.avanzar(c.e().periodoId())).isEqualTo(Resultado.RETENIDA_SIN_TITULAR);
        assertThat(ordenes(c)).isZero();
    }

    @Test
    @DisplayName("despues · la orden ya salio: que se vaya despues no crea otra ni la cambia")
    void seFueDespues() {
        var c = conTurno();
        aportesConfirma(c, "6000.00");
        cuentaDelBeneficiario(c, true);
        assertThat(automatica.recibir(aviso(c, "COMPLETO"))).isEqualTo(Resultado.ORDENADA);

        titularesDoble.seFue();

        assertThat(automatica.recibir(aviso(c, "COMPLETO"))).isEqualTo(Resultado.SIN_PENDIENTE);
        assertThat(ordenes(c)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "limite · grupos no contesta, o el cupo ya es de otra persona que la copia no conoce: espera sin pagar, y"
                    + " cuando se confirma paga una vez")
    void sinConfirmarNoSePaga() {
        var c = conTurno();
        aportesConfirma(c, "6000.00");
        cuentaDelBeneficiario(c, true);

        titularesDoble.seCae();
        assertThat(automatica.recibir(aviso(c, "COMPLETO"))).isEqualTo(Resultado.ESPERA_APORTES);
        assertThat(entregas(c)).isZero();

        titularesDoble.vuelve();
        titularesDoble.pasoA(UUID.randomUUID());
        assertThat(automatica.avanzar(c.e().periodoId())).isEqualTo(Resultado.ESPERA_APORTES);
        assertThat(entregas(c)).isZero();

        titularesDoble.vuelve();
        assertThat(automatica.avanzar(c.e().periodoId())).isEqualTo(Resultado.ORDENADA);
        assertThat(ordenes(c)).isEqualTo(1);
        // Confirmado, ya no figura como retenida.
        assertThat(estadoDeLaSaga(c)).isEqualTo("COMPLETADA");
    }

    private static int entregas(Caso c) {
        return ((Number) dslFixtura.fetchValue(
                        "SELECT count(*) FROM entregas.entrega_fondo WHERE turno_id = ?", c.e().turnoId()))
                .intValue();
    }
}
