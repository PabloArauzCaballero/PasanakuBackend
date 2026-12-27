package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.AplicarTurnosAsignados;
import bo.aportaya.entregas.aplicacion.EntregaAutomatica.Resultado;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F3.L2.M01 · la entrega automatica contra la base REAL. Los productores ({@code aportes.periodo_recaudado},
 * {@code grupos.turnos_asignados}) no existen todavia: sus eventos se construyen segun los pactos, y {@code aportes}
 * es el doble de {@link BaseDeEntregas} (regla 65). No cubre el broker ni la caida real del contenedor de aportes.
 */
class CU133EntregaAutomaticaTest extends BaseDeSagaAutomatica {

    @Test
    @DisplayName("correcto: con el turno conocido, el aviso de recaudo fondea una entrega sin pedido manual")
    void avisoFondea() {
        var c = casoSinReplica();
        turnosCU.procesar(turnos(c, 1));
        aportesConfirma(c, "6000.00");
        cuentaDelBeneficiario(c, true);

        assertThat(automatica.recibir(aviso(c, "COMPLETO"))).isEqualTo(Resultado.ORDENADA);

        assertThat(entregasDelTurno(c)).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM entregas.fondeo_entrega WHERE clave_idempotencia = ?",
                        "fondeo-auto-" + c.e().periodoId()))
                .isEqualTo(1);
        assertThat(estadoDeLaSaga(c)).isEqualTo("COMPLETADA");
    }

    @Test
    @DisplayName("limite: el mismo aviso dos veces deja una sola entrega y no vuelve a preguntar a aportes")
    void avisoDuplicado() {
        var c = casoSinReplica();
        turnosCU.procesar(turnos(c, 1));
        aportesConfirma(c, "6000.00");
        var aviso = aviso(c, "COMPLETO");

        automatica.recibir(aviso);
        int consultas = aportesDoble.consultas.get();

        assertThat(automatica.recibir(aviso)).isEqualTo(Resultado.DUPLICADO);
        assertThat(aportesDoble.consultas).hasValue(consultas);
        assertThat(entregasDelTurno(c)).isEqualTo(1);
    }

    @Test
    @DisplayName("limite: el aviso antes que los turnos espera, y el barrido fondea una sola vez cuando llegan")
    void fueraDeOrden() {
        var c = casoSinReplica();
        aportesConfirma(c, "6000.00");
        cuentaDelBeneficiario(c, true);

        assertThat(automatica.recibir(aviso(c, "COMPLETO"))).isEqualTo(Resultado.ESPERA_TURNO);
        assertThat(entregasDelTurno(c)).isZero();

        turnosCU.procesar(turnos(c, 1));
        pasaLaEspera(c);
        automatica.barrer(Duration.ofMinutes(-1), 10);
        automatica.barrer(Duration.ofMinutes(-1), 10);

        assertThat(entregasDelTurno(c)).isEqualTo(1);
        assertThat(estadoDeLaSaga(c)).isEqualTo("COMPLETADA");
    }

    @Test
    @DisplayName(
            "limite: gracia vencida con faltante y despues completo terminan en el MISMO fondeo, destrabado y sin autorizar")
    void graciaVencidaYDespuesCompleto() {
        var c = casoSinReplica();
        turnosCU.procesar(turnos(c, 1));
        aportesConfirma(c, "5000.00");
        assertThat(automatica.recibir(aviso(c, "GRACIA_VENCIDA"))).isEqualTo(Resultado.CON_PENDIENTE);
        assertThat(estadoDeLaSaga(c)).isEqualTo("EN_CURSO");
        // La incidencia la abre el sistema: sin autor y con su origen (R-DES-06).
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM entregas.incidencia_entrega i
                          JOIN entregas.entrega_fondo e ON e.id = i.entrega_id
                         WHERE e.turno_id = ? AND i.origen = 'SISTEMA' AND i.reportada_por IS NULL
                        """,
                        c.e().turnoId()))
                .isEqualTo(1);

        aportesConfirma(c, "6000.00");

        // Sin cuenta de cobro apta todavia: se fondea (un solo fondeo, el MISMO) pero NO se autoriza ni se ordena nada.
        assertThat(automatica.recibir(aviso(c, "COMPLETO"))).isEqualTo(Resultado.ESPERA_DESTINO);
        assertThat(entregasDelTurno(c)).isEqualTo(1);
        assertThat(contar("SELECT count(*)::int FROM entregas.fondeo_entrega WHERE turno_id = ?", c.e().turnoId()))
                .isEqualTo(1);
        assertThat(dslFixtura.fetchValue(
                        "SELECT estado FROM entregas.entrega_fondo WHERE turno_id = ?", c.e().turnoId()))
                .isEqualTo("PROGRAMADA");
    }

    @Test
    @DisplayName("invalido: con aportes caido no se escribe nada, y el reintento fondea cuando vuelve")
    void aportesCaidoYVuelve() {
        var c = casoSinReplica();
        turnosCU.procesar(turnos(c, 1));
        aportesDoble.seCae();

        assertThat(automatica.recibir(aviso(c, "COMPLETO"))).isEqualTo(Resultado.ESPERA_APORTES);
        assertThat(entregasDelTurno(c)).isZero();
        assertThat(estadoDeLaSaga(c)).isEqualTo("INICIADA");

        aportesConfirma(c, "6000.00");
        pasaLaEspera(c);
        automatica.barrer(Duration.ofMinutes(-1), 10);

        assertThat(entregasDelTurno(c)).isEqualTo(1);
    }

    @Test
    @DisplayName("limite: la copia de turnos aplica una version mayor y descarta una vieja o repetida")
    void versionesDeTurnos() {
        var c = casoSinReplica();
        var v2 = turnos(c, 2);

        assertThat(turnosCU.procesar(v2).aplicados()).isEqualTo(1);
        assertThat(turnosCU.procesar(v2).resultado()).isEqualTo(AplicarTurnosAsignados.Resultado.DUPLICADO);
        assertThat(turnosCU.procesar(turnos(c, 1)).descartados()).isEqualTo(1);
        assertThat(dslFixtura.fetchValue(
                        "SELECT version FROM entregas.turno_del_grupo WHERE turno_id = ?", c.e().turnoId()))
                .isEqualTo(2);
        assertThat(dslFixtura.fetchValue(
                        "SELECT titular_usuario_id FROM entregas.turno_del_grupo WHERE turno_id = ?", c.e().turnoId()))
                .as("pacto v2 (R10-01): la replica guarda el usuario del titular")
                .isEqualTo(c.usuario());
    }
}
