package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.EntregaAutomatica.Resultado;
import bo.aportaya.entregas.trabajos.BarridoDeEntregaAutomatica;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Condicion 181 · un error pasajero no da por perdida la entrega: se reintenta cada vez mas espaciado, queda a la vista
 * si no se arregla, y repetir no paga dos veces. Base REAL; {@code aportes} es un doble declarado.
 */
class CU133ReintentoDeLaEntregaTest extends BaseDeSagaAutomatica {

    private static final Duration YA = Duration.ofMinutes(-1);

    /** Se cuentan sagas de toda la tabla: lo que dejo otra prueba no entra en la cuenta. */
    @BeforeEach
    void sinSagasDeOtrasPruebas() {
        dslFixtura.execute("DELETE FROM entregas.estado_saga");
    }

    @Test
    @DisplayName(
            "correcto: el aviso llega antes que las obligaciones (AP-CU22-12); cuando se generan, el barrido paga una vez")
    void lasObligacionesLleganDespues() {
        var c = conTurno();
        cuentaDelBeneficiario(c, true);
        aportesDoble.sinObligaciones();

        assertThat(automatica.recibir(aviso(c, "COMPLETO"))).isEqualTo(Resultado.REINTENTO);
        assertThat(estadoDeLaSaga(c)).isEqualTo("INICIADA");
        assertThat(datoDeLaSaga(c, "espera")).isEqualTo("AP-CU22-12");

        aportesConfirma(c, "6000.00");
        pasaLaEspera(c);
        assertThat(automatica.barrer(YA, 10)).isEqualTo(1);
        assertThat(ordenes(c)).isEqualTo(1);
        assertThat(estadoDeLaSaga(c)).isEqualTo("COMPLETADA");
    }

    @Test
    @DisplayName("limite: no se vuelve a probar antes de tiempo, y cada espera es el doble de la anterior")
    void esperaCreciente() {
        var c = conTurno();
        aportesDoble.seCae();
        automatica.recibir(aviso(c, "COMPLETO"));
        int preguntas = aportesDoble.consultas.get();

        automatica.barrer(YA, 10);
        assertThat(aportesDoble.consultas).hasValue(preguntas);
        assertThat(minutosDeEspera(c)).isEqualTo(5);

        for (int minutos : new int[] {10, 20, 40, 60, 60}) {
            pasaLaEspera(c);
            automatica.barrer(YA, 10);
            assertThat(minutosDeEspera(c)).isEqualTo(minutos);
        }
    }

    @Test
    @DisplayName(
            "limite: al sexto intento queda a la vista y sigue abierta; cuando el servicio vuelve, paga y se resuelve")
    void quedaALaVistaYSeRecupera() {
        var c = conTurno();
        cuentaDelBeneficiario(c, true);
        aportesDoble.seCae();
        automatica.recibir(aviso(c, "COMPLETO"));
        for (int intento = 2; intento <= 5; intento++) {
            pasaLaEspera(c);
            automatica.barrer(YA, 10);
        }
        assertThat(automatica.atascadas()).isZero();

        pasaLaEspera(c);
        automatica.barrer(YA, 10);
        assertThat(automatica.atascadas()).isEqualTo(1);
        var metricas = new SimpleMeterRegistry();
        new BarridoDeEntregaAutomatica(automatica, YA, 10, metricas).medir();
        assertThat(metricas.get("aportaya.entregas.periodos_atascados").gauge().value())
                .isEqualTo(1);
        assertThat(metricas.get("aportaya.entregas.periodos_fallidos").gauge().value())
                .isZero();
        String desde = datoDeLaSaga(c, "atascadaDesde");
        pasaLaEspera(c);
        automatica.barrer(YA, 10);
        assertThat(datoDeLaSaga(c, "atascadaDesde")).isEqualTo(desde);
        assertThat(estadoDeLaSaga(c)).isEqualTo("INICIADA");
        assertThat(automatica.fallidas()).isZero();

        aportesConfirma(c, "6000.00");
        pasaLaEspera(c);
        assertThat(automatica.barrer(YA, 10)).isEqualTo(1);
        assertThat(automatica.atascadas()).isZero();
        assertThat(ordenes(c)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "limite: la orden salio y se perdio el cierre de la saga; el reintento encuentra la misma orden y no paga otra")
    void repetirNoPagaDosVeces() {
        var c = conTurno();
        cuentaDelBeneficiario(c, true);
        aportesConfirma(c, "6000.00");
        automatica.recibir(aviso(c, "COMPLETO"));
        var orden = ordenDe(c);
        dslFixtura.execute(
                "UPDATE entregas.estado_saga SET estado = 'INICIADA' WHERE clave_negocio = ?",
                c.e().periodoId().toString());

        automatica.barrer(YA, 10);

        assertThat(ordenes(c)).isEqualTo(1);
        assertThat(ordenDe(c)).isEqualTo(orden);
        assertThat(eventos("entregas.desembolso_ordenado", orden)).isEqualTo(1);
        assertThat(estadoDeLaSaga(c)).isEqualTo("COMPLETADA");
    }

    @Test
    @DisplayName("limite: esperar algo que se sabe que falta (la cuenta de cobro) borra los intentos fallidos")
    void unaEsperaConocidaNoCuenta() {
        var c = conTurno();
        aportesDoble.seCae();
        automatica.recibir(aviso(c, "COMPLETO"));
        aportesConfirma(c, "6000.00");
        pasaLaEspera(c);

        automatica.barrer(YA, 10);

        assertThat(datoDeLaSaga(c, "intentos")).isNull();
        cuentaDelBeneficiario(c, true);
        assertThat(automatica.barrer(YA, 10)).isEqualTo(1);
    }

    @Test
    @DisplayName("invalido: un recaudo de otro grupo es definitivo: FALLIDA, sin orden, y se cuenta aparte")
    void rechazoDefinitivo() {
        var c = conTurno();
        cuentaDelBeneficiario(c, true);
        aportesConfirma(caso(), "6000.00");

        assertThat(automatica.recibir(aviso(c, "COMPLETO"))).isEqualTo(Resultado.RECHAZADO);
        assertThat(estadoDeLaSaga(c)).isEqualTo("FALLIDA");
        assertThat(automatica.fallidas()).isEqualTo(1);
        assertThat(entregaDe(c)).isNull();
    }

    @Test
    @DisplayName("invalido: si una persona anulo la entrega, el sistema no insiste cada hora: FALLIDA con su motivo")
    void anuladaPorUnaPersona() {
        var c = conTurno();
        aportesConfirma(c, "6000.00");
        automatica.recibir(aviso(c, "COMPLETO"));
        dslFixtura.execute("UPDATE entregas.entrega_fondo SET estado = 'ANULADA' WHERE id = ?", entregaDe(c));
        cuentaDelBeneficiario(c, true);

        automatica.barrer(YA, 10);

        assertThat(estadoDeLaSaga(c)).isEqualTo("FALLIDA");
        assertThat(datoDeLaSaga(c, "espera")).isEqualTo("ENTREGA_CERRADA_POR_UNA_PERSONA");
        assertThat(ordenes(c)).isZero();
    }

    private long minutosDeEspera(Caso c) {
        return Math.round(
                ChronoUnit.SECONDS.between(OffsetDateTime.now(), OffsetDateTime.parse(datoDeLaSaga(c, "proximoEn")))
                        / 60.0);
    }
}
