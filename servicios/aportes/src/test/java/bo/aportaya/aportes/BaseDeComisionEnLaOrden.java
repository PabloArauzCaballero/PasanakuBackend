package bo.aportaya.aportes;

import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela;
import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela.Resultado;
import bo.aportaya.aportes.aplicacion.CU21EmitirOrdenDeCobro;
import bo.aportaya.aportes.aplicacion.CU21EmitirOrdenDeCobro.Entrada;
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
import bo.aportaya.plataforma.dominio.VerificadorDeFirmaWebhook;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;

/** Armado compartido de las pruebas de la orden de cobro: la nueva sin comision y la emitida antes con ella. */
abstract class BaseDeComisionEnLaOrden extends BaseDeAportes {

    protected static final Instant T0 = Instant.parse("2026-12-10T12:00:00Z");
    protected static final Duration VIGENCIA = Duration.ofMinutes(30);
    protected final OrdenCobroRepositorio ordenes = new OrdenCobroRepositorio();

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    protected CU21EmitirOrdenDeCobro emisor() {
        return new CU21EmitirOrdenDeCobro(new Datos(dsl), ordenes, Reloj.fijo(T0), new ObligacionRepositorio());
    }

    protected Entrada entrada(UUID obligacion, UUID proveedor, UUID pagador, String cuota, String ref, String clave) {
        return new Entrada(obligacion, proveedor, Dinero.de(cuota, Moneda.BOB), ref, clave, VIGENCIA, pagador);
    }

    protected Orden emitir(Entrada e, UUID pagador) {
        return transaccion.execute(t -> emisor().emitir(e, contextoDe(pagador)));
    }

    /** Una orden como las emitidas antes del retiro de la comision: ya no sale del caso de uso, se siembra. */
    protected Orden ordenConComision(
            UUID obligacion, UUID proveedor, UUID pagador, String cuota, String comision, String ref) {
        dslFixtura.execute(
                """
                INSERT INTO aportes.orden_cobro (id, obligacion_id, proveedor_id, monto_exacto, moneda, referencia_unica,
                    estado, emitida_en, expira_en, clave_idempotencia, usuario_pagador_id, monto_comision, cotizacion_comision_id)
                VALUES (gen_random_uuid(), ?, ?, ?, 'BOB', ?, 'GENERADA', ?::timestamptz, ?::timestamptz, ?, ?, ?, gen_random_uuid())
                """,
                obligacion,
                proveedor,
                new BigDecimal(cuota).add(new BigDecimal(comision)),
                ref,
                T0.atOffset(ZoneOffset.UTC),
                T0.plus(VIGENCIA).atOffset(ZoneOffset.UTC),
                "clave-" + ref,
                pagador,
                new BigDecimal(comision));
        return ordenes.porReferencia(dsl, ref).orElseThrow();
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
                acreditacionDeOrden,
                sinAplicar);
        return transaccion.execute(
                t -> cu.recibir(new CU100RecibirWebhookPasarela.Entrada("QR_TEST", cuerpo, firma, ts)));
    }
}
