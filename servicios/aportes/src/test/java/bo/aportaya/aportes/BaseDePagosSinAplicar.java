package bo.aportaya.aportes;

import bo.aportaya.aportes.aplicacion.AplicarPagosEnEspera;
import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela;
import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela.Entrada;
import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela.Resultado;
import bo.aportaya.aportes.aplicacion.CU173ResolverPagoSinAplicar;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.aplicacion.CU21EmitirOrdenDeCobro;
import bo.aportaya.aportes.aplicacion.CU21PagarConSaldo;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio;
import bo.aportaya.aportes.infraestructura.PagoEnProcesoRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.PagoSinAplicarRepositorio;
import bo.aportaya.aportes.infraestructura.ProveedorPagoRepositorio;
import bo.aportaya.aportes.infraestructura.ResolucionDePagoRepositorio;
import bo.aportaya.aportes.infraestructura.WebhookRepositorio;
import bo.aportaya.aportes.infraestructura.pasarela.simulada.InterpreteDeWebhookJson;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.dominio.VerificadorDeFirmaWebhook;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/** El armado de CU-173: cuotas, sus QR y la pasarela (doble declarado) que firma con el verificador real. Datos sinteticos. */
abstract class BaseDePagosSinAplicar extends BaseDeAportes {

    protected static final Instant T0 = Instant.parse("2026-12-25T12:00:00Z");
    protected static final Duration VIGENCIA = Duration.ofMinutes(30);
    protected static final Instant TARDE = T0.plus(VIGENCIA).plusSeconds(3600);

    protected record Cuota(UUID id, UUID persona) {}

    protected UUID proveedor;
    protected AplicarPagosEnEspera enEspera;
    protected CU173ResolverPagoSinAplicar cu173;

    @BeforeEach
    void armarSinAplicar() {
        proveedor = fixtura.proveedor("QR_TEST", false, 1);
        enEspera = new AplicarPagosEnEspera(
                new Datos(dsl), new PagoSinAplicarRepositorio(), sinAplicar, Reloj.delSistema());
        cu173 = new CU173ResolverPagoSinAplicar(
                new Datos(dsl),
                new PagoSinAplicarRepositorio(),
                new ResolucionDePagoRepositorio(),
                sinAplicar,
                new AuditoriaRepositorio(),
                Reloj.delSistema());
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    protected Cuota cuota(String monto) {
        UUID persona = fixtura.usuario();
        return new Cuota(fixtura.obligacion(persona, monto, 10).id(), persona);
    }

    protected void qr(Cuota c, String referencia, String monto) {
        transaccion.execute(t -> new CU21EmitirOrdenDeCobro(
                        new Datos(dsl),
                        new OrdenCobroRepositorio(),
                        Reloj.fijo(T0),
                        new ObligacionRepositorio(),
                        ComisionDoble.sinComision(T0))
                .emitir(
                        new CU21EmitirOrdenDeCobro.Entrada(
                                c.id(),
                                proveedor,
                                Dinero.de(monto, Moneda.BOB),
                                referencia,
                                "k-" + referencia,
                                VIGENCIA,
                                c.persona()),
                        contextoDe(c.persona())));
    }

    protected Resultado aviso(String evento, String referencia, String monto, Instant cuando) {
        return firmado(cuerpo(evento, referencia, monto), cuando);
    }

    /** El mismo aviso, con su firma y su importe, pero de otro tipo: un rechazo, un vencimiento. */
    protected Resultado avisoDeTipo(String tipo, String evento, String referencia, String monto) {
        return firmado(cuerpo(evento, referencia, monto).replace("pago.acreditado", tipo), T0);
    }

    private Resultado firmado(String cuerpo, Instant cuando) {
        String ts = String.valueOf(cuando.getEpochSecond());
        return recibir(cuerpo, VerificadorDeFirmaWebhook.firmar(ts, cuerpo, SECRETO_DE_PRUEBA), cuando);
    }

    protected Resultado avisoSinFirma(String evento, String referencia, String monto) {
        return recibir(cuerpo(evento, referencia, monto), "00", T0);
    }

    private static String cuerpo(String evento, String referencia, String monto) {
        return """
                {"evento":"pago.acreditado","idEvento":"%s","referenciaProveedor":"%s","monto":"%s","moneda":"BOB"}"""
                .formatted(evento, referencia, monto);
    }

    private Resultado recibir(String cuerpo, String firma, Instant cuando) {
        var cu = new CU100RecibirWebhookPasarela(
                new Datos(dsl),
                new ProveedorPagoRepositorio(),
                new WebhookRepositorio(),
                new PagoRepositorio(),
                codigo -> Optional.of(SECRETO_DE_PRUEBA),
                Reloj.fijo(cuando),
                new InterpreteDeWebhookJson(new ObjectMapper()),
                acreditacionDeOrden,
                sinAplicar);
        return transaccion.execute(
                t -> cu.recibir(new Entrada("QR_TEST", cuerpo, firma, String.valueOf(cuando.getEpochSecond()))));
    }

    /** Deja un pago con saldo esperando el debito de nucleo-financiero, que en estas pruebas no contesta solo. */
    protected UUID pagarConSaldo(Cuota c, String monto) {
        var cobro = new CU21CobrarAporte(
                new Datos(dsl),
                new ObligacionRepositorio(),
                new PagoRepositorio(),
                new Outbox("aportes"),
                BaseDeCalendario.mora(Reloj.delSistema()),
                Reloj.delSistema());
        return transaccion
                .execute(t -> cobro.acreditar(
                        new EntradaCobro(
                                "saldo-" + c.id(),
                                c.id(),
                                Dinero.de(monto, Moneda.BOB),
                                Dinero.cero(Moneda.BOB),
                                CU21PagarConSaldo.CANAL_SALDO,
                                "SALDO-" + c.id(),
                                Optional.empty(),
                                true),
                        contextoDe(c.persona())))
                .pagoId();
    }

    protected void resolver(UUID pago, String estado) {
        transaccion.executeWithoutResult(t -> new Datos(dsl)
                .conContexto(
                        ContextoSesion.deSistema(
                                UUID.randomUUID(), new Traza(UUID.randomUUID().toString())),
                        d -> new PagoEnProcesoRepositorio().resolver(d, pago, estado, "prueba")));
    }

    protected int aplicarEnEspera() {
        List<UUID> ids = transaccion.execute(t -> enEspera.enEspera(100));
        return (int) ids.stream()
                .filter(id -> Boolean.TRUE.equals(transaccion.execute(t -> enEspera.intentar(id))))
                .count();
    }

    protected BigDecimal pagado(Cuota c) {
        return dslFixtura
                .fetchOne("SELECT monto_pagado FROM aportes.obligacion_aporte WHERE id = ?", c.id())
                .get(0, BigDecimal.class);
    }

    protected int filas() {
        return contar("SELECT count(*)::int FROM aportes.pago_sin_aplicar");
    }

    protected List<String> motivos() {
        return dslFixtura
                .fetch("SELECT motivo FROM aportes.pago_sin_aplicar ORDER BY recibido_en, id")
                .getValues(0, String.class);
    }

    protected int eventos(String tipo) {
        return contar("SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = ?", tipo);
    }
}
