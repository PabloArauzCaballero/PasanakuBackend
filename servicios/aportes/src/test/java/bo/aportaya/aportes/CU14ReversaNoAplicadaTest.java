package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CU14RevertirAporte.Resultado;
import bo.aportaya.aportes.aplicacion.CU14RevertirAporte.TransaccionReversada;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago.EntradaReembolso;
import bo.aportaya.aportes.aplicacion.CU19SeguirElCierre;
import bo.aportaya.aportes.consumo.ConsumidorDeTransaccionesReversadasKafka;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.CierreDeAportesRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R8-24 (REV-8, quinta pasada) · la reversa CU-14 que NO se aplica deja rastro durable y consultable: una fila en
 * {@code comun.bitacora_evento} ({@code entidad='transaccion_reversada'}, {@code entidad_id=<original>},
 * {@code accion='RECHAZO'}), una sola por original, y la original queda sin sellar para reprocesarla cuando operaciones
 * destrabe la causa. El evento es un doble del pacto {@code nucleo-financiero-aportes-transaccion-reversada.json}.
 */
class CU14ReversaNoAplicadaTest extends BaseDeReversaDeAporte {

    @Test
    @DisplayName("correcto · la reversa que se aplica sella la original y NO deja fila de no aplicada")
    void aplicadaNoDejaFila() {
        Caso c = pagado("500.00", 10);
        var r = reverso(c.obligacion(), "500.00");

        assertThat(revertir(r).resultado()).isEqualTo(Resultado.REVERTIDO);

        assertThat(filasNoAplicadas(r.transaccionOriginalId())).isZero();
        assertThat(marcasDeLaOriginal(r.transaccionOriginalId())).isEqualTo(1);
        // R8-25 · el hecho sale por outbox, una vez.
        assertThat(eventos("aportes.aporte_revertido", c.obligacion())).isEqualTo(1);
    }

    @Test
    @DisplayName("invalido · SIN_PAGO_QUE_COINCIDA deja 1 fila en la bitacora con el resultado y la obligacion, sin"
            + " importes; la cuota no cambia y la original no queda sellada")
    void sinPagoDejaFila() {
        Caso c = pagado("500.00", 10);
        var r = reverso(c.obligacion(), "400.00");

        assertThat(revertir(r).resultado()).isEqualTo(Resultado.SIN_PAGO_QUE_COINCIDA);

        assertThat(filasNoAplicadas(r.transaccionOriginalId())).isEqualTo(1);
        assertThat(campo(r.transaccionOriginalId(), "resultado")).isEqualTo("SIN_PAGO_QUE_COINCIDA");
        assertThat(campo(r.transaccionOriginalId(), "obligacionId"))
                .isEqualTo(c.obligacion().toString());
        assertThat(campo(r.transaccionOriginalId(), "requiereRevision")).isEqualTo("true");
        // Los ids del valor son UUID aleatorios: el importe se busca fuera de ellos (un UUID con "400" la tumbaba al
        // azar).
        assertThat(sinIdsAleatorios(valorNuevo(r.transaccionOriginalId())))
                .doesNotContain("400")
                .doesNotContain("monto");
        assertThat(marcasDeLaOriginal(r.transaccionOriginalId())).isZero();
        assertThat(estadoDe(c.obligacion())).isEqualTo("PAGADO");
        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("500.00");
        assertThat(eventos("aportes.aporte_revertido", c.obligacion())).isZero();
    }

    @Test
    @DisplayName("invalido · OBLIGACION_INEXISTENTE deja 1 fila en la bitacora")
    void obligacionInexistenteDejaFila() {
        var r = reverso(UUID.randomUUID(), "500.00");

        assertThat(revertir(r).resultado()).isEqualTo(Resultado.OBLIGACION_INEXISTENTE);

        assertThat(filasNoAplicadas(r.transaccionOriginalId())).isEqualTo(1);
        assertThat(campo(r.transaccionOriginalId(), "resultado")).isEqualTo("OBLIGACION_INEXISTENTE");
    }

    @Test
    @DisplayName(
            "limite · el MISMO mensaje dos veces deja una sola fila (DUPLICADO); otro evento de la misma original no"
                    + " aplicada tampoco agrega otra")
    void idempotente() {
        Caso c = pagado("500.00", 10);
        var r = reverso(c.obligacion(), "400.00");

        assertThat(revertir(r).resultado()).isEqualTo(Resultado.SIN_PAGO_QUE_COINCIDA);
        assertThat(revertir(r).resultado()).isEqualTo(Resultado.DUPLICADO);
        var otroEvento = new TransaccionReversada(
                UUID.randomUUID(),
                UUID.randomUUID(),
                r.transaccionOriginalId(),
                r.origenTipo(),
                r.origenId(),
                r.monto(),
                java.util.Optional.empty());
        assertThat(revertir(otroEvento).resultado()).isEqualTo(Resultado.SIN_PAGO_QUE_COINCIDA);

        assertThat(filasNoAplicadas(r.transaccionOriginalId())).isEqualTo(1);
        assertThat(estadoDe(c.obligacion())).isEqualTo("PAGADO");
    }

    @Test
    @DisplayName(
            "limite · NO_REVERTIBLE (aviso de antes, pago con reembolso aprobado) deja la fila con el pagoId; cuando el"
                    + " reembolso se rechaza, la re-entrega de la misma original SE APLICA una vez y no agrega otra fila")
    void reprocesoTrasDestrabar() {
        Caso c = pagado("500.00", 10);
        var solicitud = transaccion.execute(t -> reembolsoCU.solicitar(
                new EntradaReembolso(c.pago(), bob("100.00"), "DUPLICADO", "r824-" + UUID.randomUUID()),
                contextoDe(fixtura.usuario())));
        transaccion.execute(t -> aprobacionCU.aprobar(solicitud.reembolsoId(), contextoDe(fixtura.usuario())));
        var r = reverso(c.obligacion(), "500.00");

        assertThat(revertir(r).resultado()).isEqualTo(Resultado.NO_REVERTIBLE);
        assertThat(campo(r.transaccionOriginalId(), "pagoId"))
                .isEqualTo(c.pago().toString());
        assertThat(estadoDelPago(c.pago())).isEqualTo("ACREDITADO");

        // El libro avisa que no hizo ese reembolso (doble de su pacto).
        transaccion.execute(t -> new CU19SeguirElCierre(
                        new Datos(dsl),
                        new PagoRepositorio(),
                        new ObligacionRepositorio(),
                        new CierreDeAportesRepositorio(),
                        consumidos,
                        new AuditoriaRepositorio(),
                        Reloj.delSistema())
                .rechazado(new CU19SeguirElCierre.ReembolsoRechazado(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        solicitud.reembolsoId(),
                        c.pago(),
                        "APORTE_YA_DEVUELTO")));
        var reentrega = new TransaccionReversada(
                UUID.randomUUID(),
                UUID.randomUUID(),
                r.transaccionOriginalId(),
                r.origenTipo(),
                r.origenId(),
                r.monto(),
                java.util.Optional.empty());

        assertThat(revertir(reentrega).resultado()).isEqualTo(Resultado.REVERTIDO);
        assertThat(revertir(reverso(c.obligacion(), "500.00")).resultado()).isEqualTo(Resultado.SIN_PAGO_QUE_COINCIDA);
        assertThat(revertir(new TransaccionReversada(
                                UUID.randomUUID(),
                                UUID.randomUUID(),
                                r.transaccionOriginalId(),
                                r.origenTipo(),
                                r.origenId(),
                                r.monto(),
                                java.util.Optional.empty()))
                        .resultado())
                .isEqualTo(Resultado.YA_REVERTIDO);

        assertThat(estadoDelPago(c.pago())).isEqualTo("REVERSADO");
        assertThat(estadoDe(c.obligacion())).isEqualTo("PENDIENTE");
        assertThat(filasNoAplicadas(r.transaccionOriginalId())).isEqualTo(1);
        assertThat(marcasDeLaOriginal(r.transaccionOriginalId())).isEqualTo(1);
        assertThat(eventos("aportes.aporte_revertido", c.obligacion())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "borde · el consumidor cuenta por resultado (aportes.reversas{resultado}) lo aplicado y lo no aplicado")
    void contadorPorResultado() {
        Caso c = pagado("500.00", 10);
        var metricas = new SimpleMeterRegistry();
        var consumidor = new ConsumidorDeTransaccionesReversadasKafka(revertirCU(Reloj.delSistema()), metricas);

        transaccion.execute(t -> {
            consumidor.alRecibir(registro(reverso(c.obligacion(), "400.00")));
            return null;
        });
        transaccion.execute(t -> {
            consumidor.alRecibir(registro(reverso(c.obligacion(), "500.00")));
            return null;
        });

        assertThat(contador(metricas, "SIN_PAGO_QUE_COINCIDA")).isEqualTo(1.0);
        assertThat(contador(metricas, "REVERTIDO")).isEqualTo(1.0);
    }

    private static double contador(SimpleMeterRegistry metricas, String resultado) {
        var c = metricas.find(ConsumidorDeTransaccionesReversadasKafka.METRICA)
                .tag("resultado", resultado)
                .counter();
        return c == null ? 0.0 : c.count();
    }

    private static ConsumerRecord<String, String> registro(TransaccionReversada r) {
        String cuerpo =
                """
                {"transaccionOriginalId":"%s","origenTipo":"%s","origenId":"%s","monto":"%s","moneda":"%s"}"""
                        .formatted(
                                r.transaccionOriginalId(),
                                r.origenTipo(),
                                r.origenId(),
                                r.monto().monto().toPlainString(),
                                r.monto().moneda().name());
        var registro = new ConsumerRecord<String, String>(
                "aportaya.nucleo_financiero.transaccion_reversada",
                0,
                0L,
                r.transaccionOriginalId().toString(),
                cuerpo);
        registro.headers().add("event_id", r.eventoId().toString().getBytes(StandardCharsets.UTF_8));
        registro.headers().add("correlation_id", r.correlationId().toString().getBytes(StandardCharsets.UTF_8));
        return registro;
    }

    private int filasNoAplicadas(UUID original) {
        return contar(
                """
                SELECT count(*)::int FROM comun.bitacora_evento
                 WHERE entidad = 'transaccion_reversada' AND entidad_id = ? AND accion = 'RECHAZO'
                """,
                original);
    }

    private String valorNuevo(UUID original) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT valor_nuevo::text FROM comun.bitacora_evento
                         WHERE entidad = 'transaccion_reversada' AND entidad_id = ? AND accion = 'RECHAZO'
                        """,
                        original)
                .get(0, String.class);
    }

    private String campo(UUID original, String nombre) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT valor_nuevo ->> ? FROM comun.bitacora_evento
                         WHERE entidad = 'transaccion_reversada' AND entidad_id = ? AND accion = 'RECHAZO'
                        """,
                        nombre,
                        original)
                .get(0, String.class);
    }
}
