package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import bo.aportaya.aportes.aplicacion.CU21CompensarAporte;
import bo.aportaya.aportes.aplicacion.CU21ConfirmarAporte.Resultado;
import bo.aportaya.aportes.aplicacion.CU21EmitirOrdenDeCobro;
import bo.aportaya.aportes.aplicacion.MoraPorVencimiento;
import bo.aportaya.aportes.trabajos.VigilanciaDePagosEnProceso;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** «Pagada» solo cuando {@code nucleo-financiero} debito. Aca se controla cuando contesta y que. */
class CU21PagoEnProcesoTest extends BaseDePagoConSaldoPorHttp {

    @Autowired
    private MoraPorVencimiento mora;

    @Autowired
    private CU21EmitirOrdenDeCobro ordenes;

    @Autowired
    private VigilanciaDePagosEnProceso vigilancia;

    @Autowired
    private MeterRegistry metricas;

    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    private UUID periodoDe(UUID cuota) {
        return dslFixtura
                .fetchOne("SELECT periodo_id FROM aportes.obligacion_aporte WHERE id = ?", cuota)
                .get(0, UUID.class);
    }

    private boolean laAppLaVeEnProceso() throws Exception {
        var r = mvc.perform(get("/aportes/obligaciones/{id}", obligacion)
                        .with(Sesiones.de(persona, "PARTICIPANTE", "BILLETERA_VER")))
                .andReturn()
                .getResponse();
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
        return JSON.readTree(r.getContentAsString()).path("pagoEnProceso").asBoolean();
    }

    @Test
    @DisplayName(
            "Dada una cuota de Bs 100 y saldo que alcanza · Cuando se paga · Entonces responde EN_PROCESO y sigue pendiente · Y recién con el débito queda PAGADO")
    void recienConElDebito() throws Exception {
        tiene("100.00", "BOB");
        UUID clave = UUID.randomUUID();

        var respuesta = pagar(clave);
        UUID pago = pagoDe(respuesta);

        assertThat(respuesta.json().path("estadoPago").asText()).isEqualTo("EN_PROCESO");
        assertThat(respuesta.json().path("estadoObligacion").asText()).isEqualTo("PENDIENTE");
        assertThat(quedo()).isEqualTo("1 pagos, PENDIENTE");
        assertThat(laAppLaVeEnProceso()).isTrue();
        assertThat(eventos("aportes.aporte_cobrado", obligacion))
                .as("el pedido de debito")
                .isEqualTo(1);
        assertThat(eventos("aportes.periodo_recaudado", periodoDe(obligacion)))
                .as("nada se entrega con plata sin debitar")
                .isZero();

        assertThat(debitado(pago, obligacion)).isEqualTo(Resultado.CONFIRMADO);
        assertThat(debitado(pago, obligacion)).as("otro evento del mismo pago").isEqualTo(Resultado.YA_CONFIRMADO);

        assertThat(quedo()).isEqualTo("1 pagos, PAGADO");
        assertThat(laAppLaVeEnProceso()).isFalse();
        assertThat(eventos("aportes.periodo_recaudado", periodoDe(obligacion))).isEqualTo(1);
        var otraVez = pagar(clave);
        assertThat(otraVez.estado()).isEqualTo(200);
        assertThat(otraVez.json().path("estadoPago").asText()).isEqualTo("ACREDITADO");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM aportes.obligacion_aporte o JOIN aportes.pago p ON p.obligacion_id = o.id
                         WHERE o.id = ? AND o.fecha_pago_efectivo = p.fecha_hora_pago
                        """,
                        obligacion))
                .as("para la puntualidad cuenta cuando pago la persona")
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "compensa: si no se pudo debitar, el pago queda RECHAZADO, la cuota nunca dejó de estar pendiente y se puede volver a pagar")
    void noSePudoDebitar() {
        tiene("100.00", "BOB");
        UUID clave = UUID.randomUUID();
        UUID pago = pagoDe(pagar(clave));

        assertThat(noDebitado(pago, obligacion).estadoDeLaObligacion()).contains("PENDIENTE");
        assertThat(noDebitado(pago, obligacion).resultado()).isNotEqualTo(CU21CompensarAporte.Resultado.COMPENSADO);

        assertThat(quedo()).isEqualTo("1 pagos, PENDIENTE");
        assertThat(eventos("aportes.aporte_compensado", obligacion))
                .as("de aca sale el aviso a la persona")
                .isEqualTo(1);
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT payload->>'usuarioId' FROM aportes.evento_dominio WHERE tipo = 'aportes.aporte_compensado' AND agregado_id = ?",
                                obligacion)
                        .get(0, String.class))
                .isEqualTo(persona.toString());
        assertThat(pagar(clave).json().path("estadoPago").asText()).isEqualTo("RECHAZADO");
        assertThat(debitado(pago, obligacion))
                .as("contradiccion: no se da por pagada")
                .isEqualTo(Resultado.CONTRADICCION);
        assertThat(estadoDe(obligacion)).isEqualTo("PENDIENTE");
        assertThat(debitado(pagoDe(pagar(UUID.randomUUID())), obligacion)).isEqualTo(Resultado.CONFIRMADO);
    }

    @Test
    @DisplayName(
            "rechaza una segunda cuota si el saldo alcanza para una sola (AP-CU21-19), y la misma cuota dos veces (AP-CU21-18)")
    void dosCuotasSeguidas() {
        tiene("100.00", "BOB");
        UUID primera = obligacion;
        pagoDe(pagar(UUID.randomUUID()));

        assertThat(pagar(UUID.randomUUID()).codigo())
                .as("la misma, con otra clave")
                .isEqualTo("AP-CU21-18");
        assertThatThrownBy(() -> ordenes.emitir(
                        new CU21EmitirOrdenDeCobro.Entrada(
                                primera,
                                UUID.randomUUID(),
                                Dinero.de("100.00", Moneda.BOB),
                                "ref-" + primera,
                                "k-" + primera,
                                Duration.ofMinutes(10),
                                persona),
                        contextoDe(persona)))
                .as("por QR tampoco")
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU21-18"));

        obligacion = fixtura.obligacion(persona, "100.00", 10).id();
        assertThat(pagar(UUID.randomUUID()).codigo()).isEqualTo("AP-CU21-19");
        assertThat(quedo()).isEqualTo("0 pagos, PENDIENTE");
        tiene("200.00", "BOB");
        assertThat(pagar(UUID.randomUUID()).estado())
                .as("con plata para las dos, si")
                .isEqualTo(201);
    }

    @Test
    @DisplayName(
            "Dada una cuota con la gracia vencida y un pago en proceso · Cuando corre la mora · Entonces espera · Y si el débito no ocurre, primero se ve pendiente")
    void laMoraEspera() {
        obligacion = fixtura.obligacion(persona, "100.00", -30).id();
        tiene("100.00", "BOB");
        UUID pago = pagoDe(pagar(UUID.randomUUID()));

        mora.correr(sistema());
        assertThat(estadoDe(obligacion)).isEqualTo("PENDIENTE");

        noDebitado(pago, obligacion);
        assertThat(estadoDe(obligacion)).as("todavia la puede pagar").isEqualTo("PENDIENTE");
        assertThat(eventos("aportes.cuota_en_mora", obligacion)).isZero();

        mora.correr(sistema());
        assertThat(estadoDe(obligacion)).isEqualTo("EN_MORA");
    }

    @Test
    @DisplayName(
            "rechaza dar por pagado mientras núcleo no contesta: sigue en proceso, se cuenta como trabado y al volver se confirma")
    void nucleoNoContesta() {
        tiene("100.00", "BOB");
        UUID pago = pagoDe(pagar(UUID.randomUUID()));
        vigilancia.contar();
        double antes = trabados();
        // Como si hubiera pagado hace una hora: la fila es append-only y solo la dueña de la base puede envejecerla.
        transaccionDelDueno.executeWithoutResult(t -> {
            dslFixtura.execute("ALTER TABLE aportes.pago DISABLE TRIGGER USER");
            dslFixtura.execute(
                    "UPDATE aportes.pago SET fecha_hora_pago = now() - interval '1 hour' WHERE id = ?", pago);
            dslFixtura.execute("ALTER TABLE aportes.pago ENABLE TRIGGER USER");
        });

        vigilancia.contar();
        assertThat(trabados()).isEqualTo(antes + 1);
        assertThat(quedo()).isEqualTo("1 pagos, PENDIENTE");

        assertThat(debitado(pago, obligacion)).isEqualTo(Resultado.CONFIRMADO);
        vigilancia.contar();
        assertThat(trabados()).isEqualTo(antes);
    }

    private double trabados() {
        return metricas.get(VigilanciaDePagosEnProceso.METRICA).gauge().value();
    }

    @Test
    @DisplayName("rechaza un débito de un pago que no existe o que es de otra cuota: no toca nada")
    void deOtraCuota() {
        tiene("100.00", "BOB");
        UUID pago = pagoDe(pagar(UUID.randomUUID()));

        assertThat(debitado(UUID.randomUUID(), obligacion)).isEqualTo(Resultado.PAGO_INEXISTENTE);
        assertThatThrownBy(() -> debitado(pago, UUID.randomUUID())).isInstanceOf(IllegalArgumentException.class);
        assertThat(quedo()).isEqualTo("1 pagos, PENDIENTE");
    }
}
