package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.AcreditacionDeOrdenDeCobro;
import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela;
import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela.Entrada;
import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela.Resultado;
import bo.aportaya.aportes.aplicacion.CU21EmitirOrdenDeCobro;
import bo.aportaya.aportes.dominio.VerificadorDeFirmaWebhook;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.ProveedorPagoRepositorio;
import bo.aportaya.aportes.infraestructura.WebhookRepositorio;
import bo.aportaya.aportes.infraestructura.pasarela.simulada.InterpreteDeWebhookJson;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S1.M6 · el pago que llega cuando la cuota ya no lo admite NO se descarta: se reparte (deuda con el fondo, cuota, a favor de
 * la persona) y la suma de lo aplicado es el pago. Webhook firmado real contra PostgreSQL real; {@code garantia} (la deuda con el
 * fondo, H3.S3.M3) es un DOBLE declarado: lo que se prueba aca vale contra el doble, no contra garantia real.
 *
 * <p>Tres niveles: correcto (con deuda: al fondo; sin deuda y cuota ya cubierta: a favor), limite (deuda parcial; sobrepago de
 * una cuota viva; el mismo evento dos veces aplica una vez; un segundo evento sobre la orden ya pagada no aplica nada) e
 * invalido (orden vencida o monto distinto: sin efecto y sin dinero aplicado).
 */
class CU100PagoTardioTest extends BaseDeAportes {

    private static final Instant T0 = Instant.parse("2026-12-09T12:00:00Z");
    private static final Duration VIGENCIA = Duration.ofMinutes(30);
    private final OrdenCobroRepositorio ordenes = new OrdenCobroRepositorio();

    private UUID proveedor;
    private UUID obligacion;
    private UUID pagador;

    @AfterEach
    void limpiar() {
        dsl.execute("DELETE FROM aportes.orden_cobro");
        fixtura.limpiar();
    }

    private void ordenEmitida(String ref, String monto) {
        pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, monto, 10);
        if (proveedor == null) {
            proveedor = fixtura.proveedor("QR_TEST", false, 1);
        }
        obligacion = ob.id();
        var ctx = ContextoSesion.de(
                pagador, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
        transaccion.execute(t -> new CU21EmitirOrdenDeCobro(new Datos(dsl), ordenes, Reloj.fijo(T0))
                .emitir(
                        new CU21EmitirOrdenDeCobro.Entrada(
                                obligacion,
                                proveedor,
                                Dinero.de(monto, Moneda.BOB),
                                ref,
                                "k-" + ref,
                                VIGENCIA,
                                pagador),
                        ctx));
    }

    /** Lo que paso con la cuota DESPUES de emitir la orden: el fondo la cubrio (o ya estaba pagada en parte). */
    private void cuota(String estado, String pagado, String cubierto) {
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET estado = ?, monto_pagado = ?, monto_cubierto_garantia = ? WHERE id = ?",
                estado,
                new BigDecimal(pagado),
                new BigDecimal(cubierto),
                obligacion);
    }

    private Resultado webhook(String evento, String ref, String monto, Instant ahora, String deuda) {
        String cuerpo =
                """
                {"evento":"pago.acreditado","idEvento":"%s","referenciaProveedor":"%s","monto":"%s","moneda":"BOB"}"""
                        .formatted(evento, ref, monto);
        long ts = ahora.getEpochSecond();
        String firma = VerificadorDeFirmaWebhook.firmar(String.valueOf(ts), cuerpo, SECRETO_DE_PRUEBA);
        var acreditacion = new AcreditacionDeOrdenDeCobro(
                ordenes,
                new ObligacionRepositorio(),
                cobroCU,
                new Outbox("aportes"),
                (participante, grupo, moneda) -> Optional.of(Dinero.de(deuda, moneda)));
        var cu = new CU100RecibirWebhookPasarela(
                new Datos(dsl),
                new ProveedorPagoRepositorio(),
                new WebhookRepositorio(),
                new PagoRepositorio(),
                codigo -> Optional.of(SECRETO_DE_PRUEBA),
                Reloj.fijo(ahora),
                new InterpreteDeWebhookJson(new ObjectMapper()),
                acreditacion);
        return transaccion.execute(t -> cu.recibir(new Entrada("QR_TEST", cuerpo, firma, String.valueOf(ts))));
    }

    /** Los avisos de cobro de la obligacion: (tipo, monto) en orden de emision. */
    private List<String> avisos() {
        return dsl.fetch(
                        """
                        SELECT (payload->>'tipo') || '=' || (payload->>'monto') FROM aportes.evento_dominio
                         WHERE tipo = 'aportes.aporte_cobrado' AND agregado_id = ? ORDER BY payload->>'tipo'
                        """,
                        obligacion)
                .map(r -> r.get(0, String.class));
    }

    private BigDecimal totalAplicado() {
        return dsl
                .fetch(
                        "SELECT payload->>'monto' FROM aportes.evento_dominio WHERE tipo = 'aportes.aporte_cobrado' AND agregado_id = ?",
                        obligacion)
                .stream()
                .map(r -> new BigDecimal(r.get(0, String.class)))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    @DisplayName(
            "correcto: el fondo ya cubrio la cuota y la persona le debe 250 → el pago tardio de 250 va ENTERO al fondo")
    void conDeudaVaAlFondo() {
        ordenEmitida("ref-t-1", "250.00");
        cuota("CUBIERTO_POR_GARANTIA", "0", "250.00");

        var r = webhook("t-1", "ref-t-1", "250.00", T0.plusSeconds(60), "250.00");

        assertThat(r.estado()).isEqualTo(Resultado.Estado.PROCESADO);
        assertThat(avisos()).hasSize(1).allMatch(a -> a.startsWith("RECUPERACION_FONDO="));
        assertThat(totalAplicado()).isEqualByComparingTo("250.00");
        assertThat(contar("SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ?", obligacion))
                .isZero();
        System.out.println("PAGO TARDIO | pagado=250.00 | avisos=" + avisos() + " | suma aplicada=" + totalAplicado());
    }

    @Test
    @DisplayName(
            "correcto: sin dato de garantia y la cuota ya cubierta, el pago tardio NO se descarta: queda a favor de la persona")
    void sinDeudaQuedaAFavor() {
        ordenEmitida("ref-t-2", "250.00");
        cuota("CUBIERTO_POR_GARANTIA", "0", "250.00");

        var r = webhook("t-2", "ref-t-2", "250.00", T0.plusSeconds(60), "0.00");

        assertThat(r.estado()).isEqualTo(Resultado.Estado.PROCESADO);
        assertThat(avisos()).hasSize(1).allMatch(a -> a.startsWith("A_FAVOR_DEL_PARTICIPANTE="));
        assertThat(totalAplicado()).isEqualByComparingTo("250.00");
        assertThat(estadoDeOrden("ref-t-2")).isEqualTo("PAGADA");
    }

    @Test
    @DisplayName(
            "limite: deuda parcial (100) y sobrepago de una cuota viva (pendiente 100): 100 al fondo, 100 a la cuota, 50 a favor; la suma es el pago")
    void repartoCompleto() {
        ordenEmitida("ref-t-3", "250.00");
        cuota("PAGADO_PARCIAL", "150.00", "0");

        var r = webhook("t-3", "ref-t-3", "250.00", T0.plusSeconds(60), "100.00");

        assertThat(r.estado()).isEqualTo(Resultado.Estado.PROCESADO);
        assertThat(r.pagoId()).isNotNull();
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ? AND monto = 100.00",
                        obligacion))
                .isEqualTo(1);
        assertThat(avisos())
                .anyMatch(a -> a.startsWith("A_FAVOR_DEL_PARTICIPANTE=") && a.endsWith("50.00"))
                .anyMatch(a -> a.startsWith("RECUPERACION_FONDO=") && a.endsWith("100.00"))
                .anyMatch(a -> a.startsWith("APORTE_PERIODICO=") && a.endsWith("100.00"));
        assertThat(totalAplicado()).isEqualByComparingTo("250.00");
        System.out.println("PAGO TARDIO | pagado=250.00 deuda=100.00 pendiente=100.00 | avisos=" + avisos()
                + " | suma aplicada=" + totalAplicado());
    }

    @Test
    @DisplayName(
            "limite: el mismo evento dos veces y un evento nuevo sobre la orden ya pagada aplican UNA vez el dinero")
    void idempotente() {
        ordenEmitida("ref-t-4", "250.00");
        cuota("CUBIERTO_POR_GARANTIA", "0", "250.00");
        Instant ahora = T0.plusSeconds(60);

        var a = webhook("t-4", "ref-t-4", "250.00", ahora, "100.00");
        var b = webhook("t-4", "ref-t-4", "250.00", ahora, "100.00");
        var c = webhook("t-4b", "ref-t-4", "250.00", ahora, "100.00");

        assertThat(a.estado()).isEqualTo(Resultado.Estado.PROCESADO);
        assertThat(b.estado()).isEqualTo(Resultado.Estado.DUPLICADO);
        assertThat(c.estado()).isEqualTo(Resultado.Estado.DESCARTADO);
        assertThat(totalAplicado()).isEqualByComparingTo("250.00");
        assertThat(avisos()).hasSize(2);
    }

    @Test
    @DisplayName("invalido: orden vencida o monto distinto no aplican nada, ni a favor ni al fondo")
    void invalidosNoAplican() {
        ordenEmitida("ref-t-5", "250.00");
        cuota("CUBIERTO_POR_GARANTIA", "0", "250.00");

        var distinto = webhook("t-5", "ref-t-5", "249.99", T0.plusSeconds(10), "250.00");
        Instant tarde = T0.plus(VIGENCIA).plusSeconds(30);
        var vencida = webhook("t-5b", "ref-t-5", "250.00", tarde, "250.00");

        assertThat(distinto.estado()).isEqualTo(Resultado.Estado.DESCARTADO);
        assertThat(vencida.estado()).isEqualTo(Resultado.Estado.DESCARTADO);
        assertThat(avisos()).isEmpty();
        assertThat(estadoDeOrden("ref-t-5")).isEqualTo("GENERADA");
    }

    private String estadoDeOrden(String ref) {
        return ordenes.porReferencia(dsl, ref).orElseThrow().estado();
    }
}
