package bo.aportaya.aportes;

import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela;
import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela.Resultado;
import bo.aportaya.aportes.aplicacion.CU21EmitirOrdenDeCobro;
import bo.aportaya.aportes.aplicacion.CU21EmitirOrdenDeCobro.Entrada;
import bo.aportaya.aportes.dominio.VerificadorDeFirmaWebhook;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio;
import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio.Orden;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.ProveedorPagoRepositorio;
import bo.aportaya.aportes.infraestructura.WebhookRepositorio;
import bo.aportaya.aportes.infraestructura.pasarela.simulada.InterpreteDeWebhookJson;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;

/** H3.S8.M3 · armado compartido de las pruebas de la comision en la orden de cobro. */
abstract class BaseDeComisionEnLaOrden extends BaseDeAportes {

    protected static final Instant T0 = Instant.parse("2026-12-10T12:00:00Z");
    protected static final Duration VIGENCIA = Duration.ofMinutes(30);
    protected final OrdenCobroRepositorio ordenes = new OrdenCobroRepositorio();

    @AfterEach
    void limpiar() {
        dslFixtura.execute("DELETE FROM aportes.orden_cobro");
        fixtura.limpiar();
    }

    protected CU21EmitirOrdenDeCobro emisor(ComisionDoble comision) {
        return new CU21EmitirOrdenDeCobro(
                new Datos(dsl), ordenes, Reloj.fijo(T0), new ObligacionRepositorio(), comision);
    }

    protected Entrada entrada(UUID obligacion, UUID proveedor, UUID pagador, String cuota, String ref, String clave) {
        return new Entrada(obligacion, proveedor, Dinero.de(cuota, Moneda.BOB), ref, clave, VIGENCIA, pagador);
    }

    protected Orden emitir(ComisionDoble comision, Entrada e, UUID pagador) {
        return transaccion.execute(t -> emisor(comision).emitir(e, contextoDe(pagador)));
    }

    protected Resultado webhook(String evento, String ref, String monto, Instant ahora) {
        String cuerpo =
                """
                {"evento":"pago.acreditado","idEvento":"%s","referenciaProveedor":"%s","monto":"%s","moneda":"BOB"}"""
                        .formatted(evento, ref, monto);
        String ts = String.valueOf(ahora.getEpochSecond());
        String firma = VerificadorDeFirmaWebhook.firmar(ts, cuerpo, SECRETO_DE_PRUEBA);
        var cu = new CU100RecibirWebhookPasarela(
                new Datos(dsl),
                new ProveedorPagoRepositorio(),
                new WebhookRepositorio(),
                new PagoRepositorio(),
                codigo -> Optional.of(SECRETO_DE_PRUEBA),
                Reloj.fijo(ahora),
                new InterpreteDeWebhookJson(new ObjectMapper()),
                acreditacionDeOrden);
        return transaccion.execute(
                t -> cu.recibir(new CU100RecibirWebhookPasarela.Entrada("QR_TEST", cuerpo, firma, ts)));
    }
}
