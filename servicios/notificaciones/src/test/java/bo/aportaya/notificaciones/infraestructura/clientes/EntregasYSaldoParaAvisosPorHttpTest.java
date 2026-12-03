package bo.aportaya.notificaciones.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.dominio.puertos.EntregasParaAvisos;
import bo.aportaya.notificaciones.dominio.puertos.RespuestaFueraDeContrato;
import bo.aportaya.notificaciones.dominio.puertos.SaldoDelMayor;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H12.S1.M2 · {@link EntregasParaAvisosPorHttp} y {@link SaldoDelMayorPorHttp} contra el DOBLE que sirve el ejemplo del
 * pacto PROPUESTO (los endpoints no existen en entregas ni en nucleo-financiero). Correcto, límite e inválido.
 */
class EntregasYSaldoParaAvisosPorHttpTest {

    private static final String ENTREGAS = "entregas-notificaciones-entrega-consulta.json";
    private static final String SALDO = "nucleo-financiero-notificaciones-saldo-consulta.json";
    private static final UUID ENTREGA = UUID.fromString("e0000000-0000-4000-8000-000000000051");
    private static final UUID USUARIO = UUID.fromString("e0000000-0000-4000-8000-000000000032");
    private static final UUID CORRELACION = UUID.randomUUID();

    private DuenoDeEnsayo dueno;
    private EntregasParaAvisos entregas;
    private SaldoDelMayor saldo;

    @BeforeEach
    void levantar() throws Exception {
        dueno = new DuenoDeEnsayo();
        entregas = new EntregasParaAvisosPorHttp(Pactos.cliente(dueno, "entregas"));
        saldo = new SaldoDelMayorPorHttp(Pactos.cliente(dueno, "nucleo-financiero"));
    }

    @AfterEach
    void bajar() {
        dueno.close();
    }

    @Test
    @DisplayName(
            "correcto: el ejemplo de entregas da beneficiario, turno y neto con moneda; el de nucleo da el saldo del mayor en la moneda pedida")
    void correcto() {
        dueno.responde(200, Pactos.texto(Pactos.ejemplo(ENTREGAS, "entrega")));
        var entrega = entregas.entrega(ENTREGA, CORRELACION).orElseThrow();
        assertThat(entrega.usuarioId()).isEqualTo(USUARIO);
        assertThat(entrega.turno()).isEqualTo(1);
        assertThat(entrega.neto()).isEqualByComparingTo(new BigDecimal("950.00"));
        assertThat(entrega.moneda()).isEqualTo("BOB");
        assertThat(dueno.recibidos.get(0).rutaYConsulta()).isEqualTo("/entregas/" + ENTREGA + "/aviso");

        dueno.responde(200, Pactos.texto(Pactos.ejemplo(SALDO, "saldo")));
        var s = saldo.disponible(USUARIO, "BOB", CORRELACION).orElseThrow();
        assertThat(s.monto()).isEqualByComparingTo(new BigDecimal("1200.50"));
        assertThat(dueno.recibidos.get(1).rutaYConsulta())
                .isEqualTo("/billetera/usuarios/" + USUARIO + "/saldo-disponible?moneda=BOB");
    }

    @Test
    @DisplayName("limite: neto cero y saldo cero se leen; 404 de entregas y de nucleo son vacio")
    void limite() {
        ObjectNode netoCero = Pactos.ejemplo(ENTREGAS, "entrega");
        netoCero.withObject("neto").put("monto", "0.00");
        dueno.responde(200, Pactos.texto(netoCero));
        assertThat(entregas.entrega(ENTREGA, CORRELACION).orElseThrow().neto()).isZero();

        ObjectNode saldoCero = Pactos.ejemplo(SALDO, "saldo");
        saldoCero.withObject("disponible").put("monto", "0");
        dueno.responde(200, Pactos.texto(saldoCero));
        assertThat(saldo.disponible(USUARIO, "BOB", CORRELACION).orElseThrow().monto())
                .isZero();

        dueno.responde(404, "");
        assertThat(entregas.entrega(ENTREGA, CORRELACION)).isEmpty();
        assertThat(saldo.disponible(USUARIO, "BOB", CORRELACION)).isEmpty();
    }

    @Test
    @DisplayName(
            "rechaza fuera del pacto: otra entrega, turno 0, neto negativo, sin beneficiario; saldo de otra persona u otra moneda")
    void invalido() {
        ObjectNode otra = Pactos.ejemplo(ENTREGAS, "entrega")
                .put("entregaId", UUID.randomUUID().toString());
        ObjectNode turnoCero = Pactos.ejemplo(ENTREGAS, "entrega").put("turno", 0);
        ObjectNode negativo = Pactos.ejemplo(ENTREGAS, "entrega");
        negativo.withObject("neto").put("monto", "-950.00");
        ObjectNode sinBeneficiario = Pactos.ejemplo(ENTREGAS, "entrega");
        sinBeneficiario.putNull("usuarioId");
        for (ObjectNode malo : new ObjectNode[] {otra, turnoCero, negativo, sinBeneficiario}) {
            dueno.responde(200, Pactos.texto(malo));
            assertThatThrownBy(() -> entregas.entrega(ENTREGA, CORRELACION))
                    .as(malo.toString())
                    .isInstanceOf(RespuestaFueraDeContrato.class);
        }

        ObjectNode ajeno = Pactos.ejemplo(SALDO, "saldo")
                .put("usuarioId", UUID.randomUUID().toString());
        ObjectNode otraMoneda = Pactos.ejemplo(SALDO, "saldo");
        otraMoneda.withObject("disponible").put("moneda", "USD");
        for (ObjectNode malo : new ObjectNode[] {ajeno, otraMoneda}) {
            dueno.responde(200, Pactos.texto(malo));
            assertThatThrownBy(() -> saldo.disponible(USUARIO, "BOB", CORRELACION))
                    .as(malo.toString())
                    .isInstanceOf(RespuestaFueraDeContrato.class);
        }
    }
}
