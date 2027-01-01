package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** CU-27 · cuanto debe quien esta restringido: lo que dice la lista y lo que ve la persona. */
class CU27DeudaDeLaRestriccionTest extends BaseDeCobranza {

    @ParameterizedTest
    @ValueSource(strings = {"VIGENTE", "EN_MORA", "EN_PLAN_DE_PAGO", "JUDICIALIZADA"})
    @DisplayName(
            "Dado un restringido cuya deuda sigue viva · Cuando se consulta · Entonces el importe figura en la lista y en lo que ve la persona")
    void deudaViva(String estado) {
        Puesta p = restringido();
        estadoDeLaDeuda(p.usuario(), estado);

        comprobarDeuda(p, List.of(Dinero.de("800.00", Moneda.BOB)), List.of(), false);
        assertThat(loQueVe(p.usuario()).montoQueLaLevanta()).isEqualByComparingTo("800.00");
        assertThat(loQueVe(p.usuario()).pagarLaLevanta()).isEqualTo(!"JUDICIALIZADA".equals(estado));
    }

    @Test
    @DisplayName(
            "Dado un restringido con la deuda castigada · Cuando se consulta · Entonces figura como dada por perdida y no como sin deuda")
    void deudaCastigada() {
        Puesta p = restringido();
        estadoDeLaDeuda(p.usuario(), "CASTIGADA");

        comprobarDeuda(p, List.of(), List.of(Dinero.de("800.00", Moneda.BOB)), false);
        assertThat(loQueVe(p.usuario()).pagarLaLevanta()).isFalse();
        assertThat(loQueVe(p.usuario()).montoQueLaLevanta()).isNull();
    }

    @Test
    @DisplayName(
            "Dado un restringido sin fila de deuda · Cuando se consulta · Entonces debe el monto involucrado del expediente")
    void sinFilaDeDeuda() {
        Puesta p = restringido(false);

        comprobarDeuda(p, List.of(Dinero.de("800.00", Moneda.BOB)), List.of(), false);
    }

    @Test
    @DisplayName(
            "Dado un restringido sin fila de deuda y con el expediente cerrado · Cuando se consulta · Entonces el importe queda sin confirmar")
    void sinFilaYCerrado() {
        Puesta p = restringido(false);
        dslFixtura.execute(
                """
                INSERT INTO garantia.historial_estado_incumplimiento
                    (id, registro_id, estado_anterior, estado_nuevo, motivo, es_automatico, fecha_hora)
                SELECT gen_random_uuid(), registro_origen_id, 'NOTIFICADO', 'SUBSANADO', 'cerrado', true, now()
                  FROM garantia.lista_restriccion_interna WHERE id = ?
                """,
                p.restriccionId());

        comprobarDeuda(p, List.of(), List.of(), true);
        assertThat(loQueVe(p.usuario()).montoQueLaLevanta()).isNull();
    }

    @Test
    @DisplayName("Dado un restringido con la deuda pagada · Cuando se consulta · Entonces consta que no debe")
    void deudaPagada() {
        Puesta p = restringido();
        estadoDeLaDeuda(p.usuario(), "PAGADA");

        comprobarDeuda(p, List.of(), List.of(), false);
        assertThat(loQueVe(p.usuario()).montoQueLaLevanta()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName(
            "Dado un restringido con su deuda pagada y otro expediente abierto · Cuando se consulta · Entonces no consta que no debe")
    void pagadaYOtroAbierto() {
        Puesta p = restringido();
        estadoDeLaDeuda(p.usuario(), "PAGADA");
        otroExpedienteAbierto(p);

        comprobarDeuda(p, List.of(), List.of(), true);
        assertThat(loQueVe(p.usuario()).montoQueLaLevanta()).isNull();
        assertThat(loQueVe(p.usuario()).pagarLaLevanta()).isFalse();
    }

    @Test
    @DisplayName(
            "Dado un restringido con deuda viva y otro expediente abierto · Cuando se consulta · Entonces el otro no se omite")
    void vivaYOtroAbierto() {
        Puesta p = restringido();
        otroExpedienteAbierto(p);

        comprobarDeuda(p, List.of(Dinero.de("800.00", Moneda.BOB)), List.of(), true);
        assertThat(loQueVe(p.usuario()).montoQueLaLevanta()).isNull();
        assertThat(loQueVe(p.usuario()).pagarLaLevanta()).isFalse();
    }

    @Test
    @DisplayName(
            "Dado un restringido que pagar no levanta · Cuando consulta · Entonces ve su deuda sin la promesa de que pagando se levanta")
    void pagarNoSiempreLevanta() {
        Puesta p = restringido();
        dslFixtura.execute(
                "UPDATE garantia.lista_restriccion_interna SET registro_origen_id = NULL WHERE id = ?",
                p.restriccionId());

        assertThat(loQueVe(p.usuario()).porMoneda()).containsExactly(Dinero.de("800.00", Moneda.BOB));
        assertThat(loQueVe(p.usuario()).pagarLaLevanta()).isFalse();
    }
}
