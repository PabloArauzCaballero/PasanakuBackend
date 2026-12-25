package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela;
import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela.Entrada;
import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela.Resultado;
import bo.aportaya.aportes.aplicacion.CU21EmitirOrdenDeCobro;
import bo.aportaya.aportes.dominio.VerificadorDeFirmaWebhook;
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
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S1.M2 · el webhook firmado contra una ORDEN de cobro, en tres niveles (regla 65). El doble de la pasarela firma
 * con el verificador real y el mismo secreto que el servicio: la firma se verifica de verdad, nunca se simula el «sí».
 */
class CU100WebhookOrdenTest extends BaseDeAportes {

    private static final Instant T0 = Instant.parse("2026-12-09T12:00:00Z");
    private static final Duration VIGENCIA = Duration.ofMinutes(30);
    private final OrdenCobroRepositorio ordenes = new OrdenCobroRepositorio();

    @AfterEach
    void limpiar() {
        // El aviso es append-only (R-BIL-36): fixtura.limpiar() lo borra con la barrera de prueba abierta.
        dslFixtura.execute("DELETE FROM aportes.orden_cobro");
        fixtura.limpiar();
    }

    private UUID proveedor;
    private UUID obligacionDeLaOrden;
    private UUID pagador;

    private void ordenEmitida(String ref, String monto) {
        UUID usuario = fixtura.usuario();
        var ob = fixtura.obligacion(usuario, monto, 10);
        if (proveedor == null) {
            proveedor = fixtura.proveedor("QR_TEST", false, 1);
        }
        UUID prov = proveedor;
        obligacionDeLaOrden = ob.id();
        pagador = usuario;
        var ctx = ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
        new CU21EmitirOrdenDeCobro(
                        new Datos(dsl),
                        gestor,
                        ordenes,
                        Reloj.fijo(T0),
                        new bo.aportaya.aportes.infraestructura.ObligacionRepositorio(),
                        ComisionDoble.sinComision(T0))
                .emitir(
                        new CU21EmitirOrdenDeCobro.Entrada(
                                ob.id(), prov, Dinero.de(monto, Moneda.BOB), ref, "k-" + ref, VIGENCIA, usuario),
                        ctx);
    }

    private Resultado enviar(String evento, String ref, String monto, String moneda, Instant ahora, long ts) {
        return enviarTipo("pago.acreditado", evento, ref, monto, moneda, ahora, ts);
    }

    private Resultado enviarTipo(
            String tipo, String evento, String ref, String monto, String moneda, Instant ahora, long ts) {
        String cuerpo =
                """
                {"evento":"%s","idEvento":"%s","referenciaProveedor":"%s","monto":"%s","moneda":"%s"}"""
                        .formatted(tipo, evento, ref, monto, moneda);
        String firma = VerificadorDeFirmaWebhook.firmar(String.valueOf(ts), cuerpo, SECRETO_DE_PRUEBA);
        var cu = new CU100RecibirWebhookPasarela(
                new Datos(dsl),
                new ProveedorPagoRepositorio(),
                new WebhookRepositorio(),
                new PagoRepositorio(),
                codigo -> Optional.of(SECRETO_DE_PRUEBA),
                Reloj.fijo(ahora),
                new InterpreteDeWebhookJson(new ObjectMapper()),
                acreditacionDeOrden);
        return transaccion.execute(t -> cu.recibir(new Entrada("QR_TEST", cuerpo, firma, String.valueOf(ts))));
    }

    private String estadoDeOrden(String ref) {
        return ordenes.porReferencia(dsl, ref).orElseThrow().estado();
    }

    @Test
    @DisplayName("correcto: firma, monto y moneda exactos, orden vigente -> PROCESADO y la orden queda PAGADA")
    void cobraUnaVez() {
        ordenEmitida("ref-w-1", "250.00");
        var r = enviar(
                "e-1",
                "ref-w-1",
                "250.00",
                "BOB",
                T0.plusSeconds(60),
                T0.plusSeconds(60).getEpochSecond());
        assertThat(r.estado()).isEqualTo(Resultado.Estado.PROCESADO);
        assertThat(estadoDeOrden("ref-w-1")).isEqualTo("PAGADA");
        // M3: el cobro quedo registrado (un pago, con la clave de la orden) y el aviso esta en el outbox
        assertThat(contar("SELECT count(*)::int FROM aportes.pago WHERE id = ?", r.pagoId()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.aporte_cobrado'  AND agregado_id = ?",
                        obligacionDeLaOrden))
                .isEqualTo(1);
        var aviso = dslFixtura.fetchOne(
                "SELECT payload->>'usuarioId', payload->>'moneda', payload->>'canal' FROM aportes.evento_dominio  WHERE tipo = 'aportes.aporte_cobrado' AND agregado_id = ?",
                obligacionDeLaOrden);
        assertThat(aviso.get(0, String.class)).isEqualTo(pagador.toString());
        assertThat(aviso.get(1, String.class)).isEqualTo("BOB");
        assertThat(aviso.get(2, String.class)).isEqualTo("QR_INTEROPERABLE");
        // Caida del consumidor (regla 65, doble: ningun consumidor corre en esta prueba): el aviso queda PENDIENTE en
        // el
        // outbox, no se pierde, y el cobro ya esta registrado.
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT publicado_en IS NULL FROM aportes.evento_dominio WHERE tipo = 'aportes.aporte_cobrado'  AND agregado_id = ?",
                                obligacionDeLaOrden)
                        .get(0, Boolean.class))
                .isTrue();
    }

    @Test
    @DisplayName(
            "límite: el mismo evento dos veces cobra una sola vez; un evento nuevo sobre orden ya pagada se descarta")
    void duplicadoYOrdenYaPagada() {
        ordenEmitida("ref-w-2", "250.00");
        Instant ahora = T0.plusSeconds(60);
        long ts = ahora.getEpochSecond();
        var a = enviar("e-2", "ref-w-2", "250.00", "BOB", ahora, ts);
        var b = enviar("e-2", "ref-w-2", "250.00", "BOB", ahora, ts);
        var c = enviar("e-2b", "ref-w-2", "250.00", "BOB", ahora, ts);
        assertThat(a.estado()).isEqualTo(Resultado.Estado.PROCESADO);
        assertThat(b.estado()).isEqualTo(Resultado.Estado.DUPLICADO);
        assertThat(c.estado()).isEqualTo(Resultado.Estado.DESCARTADO);
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.historial_estado_webhook WHERE estado_nuevo = 'PROCESADO'"))
                .isEqualTo(1);
        // duplicado: un solo pago y un solo aviso, aunque el proveedor reintente
        assertThat(contar("SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ?", obligacionDeLaOrden))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.aporte_cobrado'  AND agregado_id = ?",
                        obligacionDeLaOrden))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("límite: un evento un instante antes de vencer la orden se acepta; en el instante exacto, no")
    void bordeDeVencimiento() {
        ordenEmitida("ref-w-3", "100.00");
        ordenEmitida("ref-w-4", "100.00");
        Instant vence = T0.plus(VIGENCIA);
        // timestamp dentro de la ventana de +-5 min del reloj fijo: se usa el mismo instante que el reloj
        var antes = enviar("e-3", "ref-w-3", "100.00", "BOB", vence.minusMillis(1), vence.getEpochSecond());
        var justo = enviar("e-4", "ref-w-4", "100.00", "BOB", vence, vence.getEpochSecond());
        assertThat(antes.estado()).isEqualTo(Resultado.Estado.PROCESADO);
        assertThat(justo.estado()).isEqualTo(Resultado.Estado.DESCARTADO);
        assertThat(estadoDeOrden("ref-w-4")).isEqualTo("GENERADA");
    }

    @Test
    @DisplayName("inválido: firma mala, monto distinto, moneda distinta, orden vencida: sin efecto sobre la orden")
    void invalidosNoTienenEfecto() {
        ordenEmitida("ref-w-5", "100.00");
        Instant ahora = T0.plusSeconds(10);
        long ts = ahora.getEpochSecond();

        String cuerpo =
                "{\"idEvento\":\"e-5\",\"referenciaProveedor\":\"ref-w-5\",\"monto\":\"100.00\",\"moneda\":\"BOB\"}";
        var cu = new CU100RecibirWebhookPasarela(
                new Datos(dsl),
                new ProveedorPagoRepositorio(),
                new WebhookRepositorio(),
                new PagoRepositorio(),
                codigo -> Optional.of(SECRETO_DE_PRUEBA),
                Reloj.fijo(ahora),
                new InterpreteDeWebhookJson(new ObjectMapper()),
                acreditacionDeOrden);
        var malaFirma = transaccion.execute(t -> cu.recibir(new Entrada("QR_TEST", cuerpo, "00", String.valueOf(ts))));
        assertThat(malaFirma.estado()).isEqualTo(Resultado.Estado.FIRMA_INVALIDA);

        assertThat(enviar("e-6", "ref-w-5", "99.99", "BOB", ahora, ts).estado()).isEqualTo(Resultado.Estado.DESCARTADO);
        assertThat(enviar("e-7", "ref-w-5", "100.00", "USD", ahora, ts).estado())
                .isEqualTo(Resultado.Estado.DESCARTADO);
        Instant tarde = T0.plus(VIGENCIA).plusSeconds(30);
        assertThat(enviar("e-8", "ref-w-5", "100.00", "BOB", tarde, tarde.getEpochSecond())
                        .estado())
                .isEqualTo(Resultado.Estado.DESCARTADO);
        assertThat(estadoDeOrden("ref-w-5")).isEqualTo("GENERADA");
        assertThat(contar("SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ?", obligacionDeLaOrden))
                .isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.aporte_cobrado'  AND agregado_id = ?",
                        obligacionDeLaOrden))
                .isZero();
    }

    private Resultado avisoDe(String tipo, String evento, String ref) {
        Instant ahora = T0.plusSeconds(60);
        return enviarTipo(tipo, evento, ref, "250.00", "BOB", ahora, ahora.getEpochSecond());
    }

    private void cobros(int cuantos) {
        assertThat(contar("SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ?", obligacionDeLaOrden))
                .isEqualTo(cuantos);
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.aporte_cobrado' AND agregado_id = ?",
                        obligacionDeLaOrden))
                .isEqualTo(cuantos);
    }

    @Test
    @DisplayName("rechaza un aviso firmado que no confirma el pago: queda guardado y la cuota sigue pendiente")
    void soloLaConfirmacionMueveDinero() {
        ordenEmitida("ref-w-9", "250.00");
        for (String tipo : List.of("pago.rechazado", "pago.vencido", "PAGO.ACREDITADO", "")) {
            assertThat(avisoDe(tipo, "e-9-" + tipo, "ref-w-9").estado()).isEqualTo(Resultado.Estado.DESCARTADO);
            assertThat(avisoDe(tipo, "e-9-" + tipo, "ref-w-9").estado()).isEqualTo(Resultado.Estado.DUPLICADO);
        }
        assertThat(estadoDeOrden("ref-w-9")).isEqualTo("GENERADA");
        cobros(0);
        assertThat(contar("SELECT count(*)::int FROM aportes.webhook_pasarela")).isEqualTo(4);
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.historial_estado_webhook WHERE estado_nuevo = 'DESCARTADO'"))
                .isEqualTo(4);
    }

    @Test
    @DisplayName("fuera de orden: el rechazo antes o después de la confirmación, y repetido, deja un solo cobro")
    void rechazoYConfirmacionEnCualquierOrden() {
        ordenEmitida("ref-w-10", "250.00");
        avisoDe("pago.rechazado", "e-10-no", "ref-w-10");
        assertThat(avisoDe("pago.acreditado", "e-10-si", "ref-w-10").estado()).isEqualTo(Resultado.Estado.PROCESADO);
        avisoDe("pago.rechazado", "e-10-no", "ref-w-10");
        cobros(1);

        ordenEmitida("ref-w-11", "250.00");
        assertThat(avisoDe("pago.acreditado", "e-11-si", "ref-w-11").estado()).isEqualTo(Resultado.Estado.PROCESADO);
        // Un rechazo que llega tarde no deshace nada: devolver una cuota ya cobrada es una reversa, con dos personas.
        assertThat(avisoDe("pago.rechazado", "e-11-no", "ref-w-11").estado()).isEqualTo(Resultado.Estado.DESCARTADO);
        assertThat(avisoDe("pago.acreditado", "e-11-si", "ref-w-11").estado()).isEqualTo(Resultado.Estado.DUPLICADO);
        assertThat(estadoDeOrden("ref-w-11")).isEqualTo("PAGADA");
        cobros(1);
    }

    @Test
    @DisplayName("concurrencia: rechazos y una confirmación repetida, todos a la vez, dejan un solo cobro")
    void aLaVez() throws Exception {
        ordenEmitida("ref-w-12", "250.00");
        var largada = new CyclicBarrier(10);
        try (var hilos = Executors.newFixedThreadPool(10)) {
            var todos = new ArrayList<Future<Resultado>>();
            for (int i = 0; i < 10; i++) {
                boolean confirma = i % 2 == 0;
                String evento = confirma ? "e-12-si" : "e-12-no-" + i;
                todos.add(hilos.submit(() -> {
                    largada.await();
                    return avisoDe(confirma ? "pago.acreditado" : "pago.rechazado", evento, "ref-w-12");
                }));
            }
            int procesados = 0;
            for (int i = 0; i < todos.size(); i++) {
                var estado = todos.get(i).get().estado();
                procesados += estado == Resultado.Estado.PROCESADO ? 1 : 0;
                // Los impares son rechazos: ninguno cobra, llegue cuando llegue.
                assertThat(i % 2 == 1 && estado != Resultado.Estado.DESCARTADO).isFalse();
            }
            assertThat(procesados).isEqualTo(1);
        }
        cobros(1);
    }
}
