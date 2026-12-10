package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S8.M3 (D21) · la comision de Pasanaku como LINEA APARTE del mismo QR, contra PostgreSQL real, en tres niveles (regla 65):
 * correcto, limite e invalido. `tarifas` es un DOBLE declarado ({@link ComisionDoble}, porcentaje SINTETICO): lo que se
 * verifica aca es lo que `aportes` hace con lo que `tarifas` promete; la integracion real contra el productor es
 * {@code ComisionDePasanakuPorHttpTest} (adaptador contra un servidor HTTP con el cuerpo del pacto) y
 * {@code CU31ComisionDeOrdenCobradaTest} (tarifas, contra PostgreSQL real).
 *
 * <p>Invariantes de dinero (regla 91): decimales exactos, total = cuota + comision, la comision NUNCA sale del pozo (a la
 * obligacion se le acredita solo la cuota), un solo efecto por orden aunque el webhook o la emision se repitan.
 */
class CU21ComisionEnLaOrdenTest extends BaseDeAportes {

    private static final Instant T0 = Instant.parse("2026-12-10T12:00:00Z");
    private static final Duration VIGENCIA = Duration.ofMinutes(30);
    private final OrdenCobroRepositorio ordenes = new OrdenCobroRepositorio();

    @AfterEach
    void limpiar() {
        dsl.execute("DELETE FROM aportes.orden_cobro");
        fixtura.limpiar();
    }

    private CU21EmitirOrdenDeCobro emisor(ComisionDoble comision) {
        return new CU21EmitirOrdenDeCobro(
                new Datos(dsl), ordenes, Reloj.fijo(T0), new ObligacionRepositorio(), comision);
    }

    private Entrada entrada(UUID obligacion, UUID proveedor, UUID pagador, String cuota, String ref, String clave) {
        return new Entrada(obligacion, proveedor, Dinero.de(cuota, Moneda.BOB), ref, clave, VIGENCIA, pagador);
    }

    private Orden emitir(ComisionDoble comision, Entrada e, UUID pagador) {
        return transaccion.execute(t -> emisor(comision).emitir(e, contextoDe(pagador)));
    }

    private Resultado webhook(String evento, String ref, String monto, Instant ahora) {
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

    // ---------------------------------------------------------------- correcto

    @Test
    @DisplayName(
            "cuadre · correcto: la orden suma UNA linea de comision a la cuota; la cuota que va al pozo no se toca")
    void laComisionSeSumaALaCuota() {
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "500.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);
        var tarifas = ComisionDoble.conPorcentaje("2.50", T0);

        Orden o = emitir(tarifas, entrada(ob.id(), prov, pagador, "500.00", "ref-c-1", "k-c-1"), pagador);

        System.out.println("EVIDENCIA orden de cobro · cuota=500.00 -> monto_exacto(QR)=" + o.monto()
                + " monto_comision=" + o.montoComision() + " cuota_al_pozo=" + o.cuota() + " moneda=" + o.moneda());
        assertThat(o.monto()).as("total del QR = cuota + comision").isEqualByComparingTo("512.50");
        assertThat(o.montoComision()).isEqualByComparingTo("12.50");
        assertThat(o.cuota()).as("lo que llega al pozo").isEqualByComparingTo("500.00");
        assertThat(o.cotizacionComisionId()).isNotNull();
        assertThat(tarifas.pedidos).hasSize(1);
        // El pedido a tarifas lleva la CUOTA como base (no el total) y el periodo y el grupo de la obligacion.
        assertThat(tarifas.pedidos.get(0).cuota()).isEqualTo(Dinero.de("500.00", Moneda.BOB));
        assertThat(tarifas.pedidos.get(0).grupoId()).isEqualTo(ob.grupoId());
        assertThat(contar("SELECT count(*)::int FROM aportes.orden_cobro WHERE obligacion_id = ?", ob.id()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "cuadre · correcto: con impuesto sobre la comision, la linea es comision + impuesto y todo en decimal exacto")
    void conImpuesto() {
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "333.33", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);

        // 333.33 * 2.50 % = 8.33325 -> 8.33 (redondeo del doble: HALF_UP; el real lo decide tarifas); impuesto 13 % de
        // 8.33
        // = 1.0829 -> 1.08. Linea = 9.41, total = 342.74: ni un centavo se pierde ni se inventa.
        Orden o = emitir(
                ComisionDoble.conPorcentaje("2.50", "13", T0),
                entrada(ob.id(), prov, pagador, "333.33", "ref-c-2", "k-c-2"),
                pagador);

        assertThat(o.montoComision()).isEqualByComparingTo("9.41");
        assertThat(o.monto()).isEqualByComparingTo("342.74");
        assertThat(o.monto().subtract(o.montoComision())).isEqualByComparingTo("333.33");
    }

    @Test
    @DisplayName(
            "cuadre · correcto: cobrada la orden, a la obligacion se le acredita SOLO la cuota y el aviso de comision sale aparte")
    void laComisionNoEntraAlPozo() {
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "500.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);
        var o = emitir(
                ComisionDoble.conPorcentaje("2.50", T0),
                entrada(ob.id(), prov, pagador, "500.00", "ref-c-3", "k-c-3"),
                pagador);

        var r = webhook("e-c-3", "ref-c-3", "512.50", T0.plusSeconds(60));

        assertThat(r.estado()).isEqualTo(Resultado.Estado.PROCESADO);
        assertThat(ordenes.porReferencia(dsl, "ref-c-3").orElseThrow().estado()).isEqualTo("PAGADA");
        // El pago y el aviso al pozo son por 500.00, no por 512.50.
        assertThat(dsl.fetchOne("SELECT monto FROM aportes.pago WHERE id = ?", r.pagoId())
                        .get(0, BigDecimal.class))
                .isEqualByComparingTo("500.00");
        assertThat(dsl.fetchOne(
                                "SELECT payload->>'monto' FROM aportes.evento_dominio WHERE tipo = 'aportes.aporte_cobrado' AND agregado_id = ?",
                                ob.id())
                        .get(0, String.class))
                .isEqualTo("500.00");
        assertThat(dsl.fetchOne("SELECT monto_pagado FROM aportes.obligacion_aporte WHERE id = ?", ob.id())
                        .get(0, BigDecimal.class))
                .isEqualByComparingTo("500.00");
        // La comision viaja APARTE, con su cotizacion, su pago y su moneda, en la misma transaccion del cobro.
        var aviso = dsl.fetchOne(
                """
                SELECT payload->>'monto', payload->>'moneda', payload->>'pagoId', payload->>'cotizacionId',
                       payload->>'ordenId', payload->>'usuarioId', payload->>'grupoId', payload->>'obligacionId'
                  FROM aportes.evento_dominio WHERE tipo = 'aportes.comision_de_orden_cobrada' AND agregado_id = ?
                """,
                o.id());
        assertThat(aviso.get(0, String.class)).isEqualTo("12.50");
        assertThat(aviso.get(1, String.class)).isEqualTo("BOB");
        assertThat(aviso.get(2, String.class)).isEqualTo(r.pagoId().toString());
        assertThat(aviso.get(3, String.class))
                .isEqualTo(o.cotizacionComisionId().toString());
        assertThat(aviso.get(4, String.class)).isEqualTo(o.id().toString());
        assertThat(aviso.get(5, String.class)).isEqualTo(pagador.toString());
        assertThat(aviso.get(6, String.class)).isEqualTo(ob.grupoId().toString());
        assertThat(aviso.get(7, String.class)).isEqualTo(ob.id().toString());
    }

    // ------------------------------------------------------------------ limite

    @Test
    @DisplayName("cuadre · límite: tarifario gratuito -> comision cero: el QR es la cuota, no hay aviso de comision")
    void sinComisionNoHayLinea() {
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "200.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);

        Orden o = emitir(
                ComisionDoble.sinComision(T0), entrada(ob.id(), prov, pagador, "200.00", "ref-c-4", "k-c-4"), pagador);
        assertThat(o.monto()).isEqualByComparingTo("200.00");
        assertThat(o.montoComision()).isEqualByComparingTo("0.00");

        var r = webhook("e-c-4", "ref-c-4", "200.00", T0.plusSeconds(60));
        assertThat(r.estado()).isEqualTo(Resultado.Estado.PROCESADO);
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.comision_de_orden_cobrada' AND agregado_id = ?",
                        o.id()))
                .isZero();
    }

    @Test
    @DisplayName(
            "cuadre · límite: la orden no vive mas que la cotizacion (vence con ella); un instante antes se paga, en el exacto no")
    void ordenVenceConLaCotizacion() {
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "100.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);
        // La cotizacion vale 10 minutos y la vigencia pedida es de 30: manda la cotizacion.
        Orden o = emitir(
                ComisionDoble.conPorcentaje("3.00", T0).conVigencia(Duration.ofMinutes(10)),
                entrada(ob.id(), prov, pagador, "100.00", "ref-c-5", "k-c-5"),
                pagador);
        Instant vence = T0.plus(Duration.ofMinutes(10));
        assertThat(o.expiraEn().toInstant()).isEqualTo(vence);

        assertThat(webhook("e-c-5", "ref-c-5", "103.00", vence).estado()).isEqualTo(Resultado.Estado.DESCARTADO);
        assertThat(webhook("e-c-5b", "ref-c-5", "103.00", vence.minusMillis(1)).estado())
                .isEqualTo(Resultado.Estado.PROCESADO);
    }

    @Test
    @DisplayName("reintento · límite: la misma clave dos veces es la MISMA orden, no recotiza y no duplica fila")
    void mismaClaveEsLaMismaOrden() {
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "500.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);
        var tarifas = ComisionDoble.conPorcentaje("2.50", T0);

        Orden a = emitir(tarifas, entrada(ob.id(), prov, pagador, "500.00", "ref-c-6", "k-c-6"), pagador);
        // El segundo intento llega con tarifas CAIDO: es un reintento, no necesita a tarifas.
        Orden b =
                emitir(ComisionDoble.caida(), entrada(ob.id(), prov, pagador, "500.00", "ref-c-6b", "k-c-6"), pagador);

        assertThat(b.id()).isEqualTo(a.id());
        assertThat(b.monto()).isEqualByComparingTo("512.50");
        assertThat(tarifas.pedidos).hasSize(1);
        assertThat(contar("SELECT count(*)::int FROM aportes.orden_cobro WHERE obligacion_id = ?", ob.id()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "reintento · límite: dos emisiones simultaneas con la misma clave dejan UNA orden y la misma respuesta")
    void emisionConcurrente() throws Exception {
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "500.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);
        var tarifas = ComisionDoble.conPorcentaje("2.50", T0);
        Callable<Orden> emitir =
                () -> emitir(tarifas, entrada(ob.id(), prov, pagador, "500.00", "ref-c-7", "k-c-7"), pagador);

        var pool = Executors.newFixedThreadPool(2);
        try {
            var f1 = pool.submit(emitir);
            var f2 = pool.submit(emitir);
            assertThat(f1.get().id()).isEqualTo(f2.get().id());
        } finally {
            pool.shutdownNow();
        }
        assertThat(contar("SELECT count(*)::int FROM aportes.orden_cobro WHERE obligacion_id = ?", ob.id()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "reintento · límite (idempotencia del cobro): el mismo aviso del proveedor dos veces y otro evento sobre la orden ya pagada = UN pago y UN aviso de comision")
    void cobroUnaSolaVez() {
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "500.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);
        var o = emitir(
                ComisionDoble.conPorcentaje("2.50", T0),
                entrada(ob.id(), prov, pagador, "500.00", "ref-c-8", "k-c-8"),
                pagador);
        Instant ahora = T0.plusSeconds(30);

        var a = webhook("e-c-8", "ref-c-8", "512.50", ahora);
        var b = webhook("e-c-8", "ref-c-8", "512.50", ahora);
        var c = webhook("e-c-8b", "ref-c-8", "512.50", ahora);

        assertThat(a.estado()).isEqualTo(Resultado.Estado.PROCESADO);
        assertThat(b.estado()).isEqualTo(Resultado.Estado.DUPLICADO);
        assertThat(c.estado()).isEqualTo(Resultado.Estado.DESCARTADO);
        assertThat(contar("SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ?", ob.id()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.comision_de_orden_cobrada' AND agregado_id = ?",
                        o.id()))
                .isEqualTo(1);
    }

    // ----------------------------------------------------------------- invalido

    @Test
    @DisplayName(
            "rechaza · inválido: tarifas caido -> AP-CU21-12 y NO hay orden (ni se inventa ni se omite la comision)")
    void sinTarifasNoSeEmite() {
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "500.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);

        assertThatThrownBy(() -> emitir(
                        ComisionDoble.caida(), entrada(ob.id(), prov, pagador, "500.00", "ref-c-9", "k-c-9"), pagador))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("comision");
        assertThat(contar("SELECT count(*)::int FROM aportes.orden_cobro WHERE obligacion_id = ?", ob.id()))
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza · inválido: cotizacion ya vencida al emitir, o en otra moneda que la cuota -> AP-CU21-12 sin orden")
    void cotizacionInservible() {
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "500.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);

        assertThatThrownBy(() -> emitir(
                        ComisionDoble.conPorcentaje("2.50", T0).conVigencia(Duration.ZERO),
                        entrada(ob.id(), prov, pagador, "500.00", "ref-c-10", "k-c-10"),
                        pagador))
                .hasMessageContaining("vencio");
        var enOtraMoneda = new bo.aportaya.aportes.aplicacion.ComisionDePasanaku() {
            @Override
            public Optional<Cotizacion> cotizar(Pedido p) {
                var usd = Dinero.de("12.50", Moneda.USD);
                return Optional.of(new Cotizacion(
                        UUID.randomUUID(),
                        usd,
                        Dinero.cero(Moneda.USD),
                        usd,
                        T0.plus(VIGENCIA).atOffset(java.time.ZoneOffset.UTC)));
            }
        };
        assertThatThrownBy(() -> transaccion.execute(t -> new CU21EmitirOrdenDeCobro(
                                new Datos(dsl), ordenes, Reloj.fijo(T0), new ObligacionRepositorio(), enOtraMoneda)
                        .emitir(entrada(ob.id(), prov, pagador, "500.00", "ref-c-11", "k-c-11"), contextoDe(pagador))))
                .hasMessageContaining("otra moneda");
        assertThat(contar("SELECT count(*)::int FROM aportes.orden_cobro WHERE obligacion_id = ?", ob.id()))
                .isZero();
    }

    @Test
    @DisplayName("rechaza · inválido: pagar solo la cuota (sin la comision) o de mas no acredita: el QR se paga EXACTO")
    void elQrSePagaExacto() {
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "500.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);
        emitir(
                ComisionDoble.conPorcentaje("2.50", T0),
                entrada(ob.id(), prov, pagador, "500.00", "ref-c-12", "k-c-12"),
                pagador);
        Instant ahora = T0.plusSeconds(30);

        assertThat(webhook("e-c-12a", "ref-c-12", "500.00", ahora).estado()).isEqualTo(Resultado.Estado.DESCARTADO);
        assertThat(webhook("e-c-12b", "ref-c-12", "513.00", ahora).estado()).isEqualTo(Resultado.Estado.DESCARTADO);
        assertThat(ordenes.porReferencia(dsl, "ref-c-12").orElseThrow().estado())
                .isEqualTo("GENERADA");
        assertThat(contar("SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ?", ob.id()))
                .isZero();
        assertThat(
                        contar(
                                "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.comision_de_orden_cobrada'"))
                .isZero();
    }

    @Test
    @DisplayName("rechaza · inválido: la misma clave con OTRA cuota no es una segunda orden: se rechaza")
    void mismaClaveOtraCuota() {
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "500.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);
        var tarifas = ComisionDoble.conPorcentaje("2.50", T0);
        emitir(tarifas, entrada(ob.id(), prov, pagador, "500.00", "ref-c-13", "k-c-13"), pagador);

        assertThatThrownBy(() ->
                        emitir(tarifas, entrada(ob.id(), prov, pagador, "400.00", "ref-c-13b", "k-c-13"), pagador))
                .hasMessageContaining("otro monto");
    }

    @Test
    @DisplayName(
            "rechaza · inválido (la base, R-BIL-37): la comision no puede ser negativa, ni toda la orden, ni mayor que cero sin cotizacion")
    void laBaseSostieneLasInvariantes() {
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "500.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);
        String base =
                """
                INSERT INTO aportes.orden_cobro (id, obligacion_id, proveedor_id, monto_exacto, moneda, referencia_unica,
                    estado, emitida_en, expira_en, clave_idempotencia, usuario_pagador_id, monto_comision, cotizacion_comision_id)
                VALUES (gen_random_uuid(), '%s', '%s', %s, 'BOB', '%s', 'GENERADA', now(), now() + interval '1 hour', '%s', '%s', %s, %s)
                """;
        String negativa =
                base.formatted(ob.id(), prov, "100.00", "ref-n-1", "k-n-1", pagador, "-1.00", "gen_random_uuid()");
        String todaLaOrden =
                base.formatted(ob.id(), prov, "100.00", "ref-n-2", "k-n-2", pagador, "100.00", "gen_random_uuid()");
        String mayorQueLaOrden =
                base.formatted(ob.id(), prov, "100.00", "ref-n-3", "k-n-3", pagador, "150.00", "gen_random_uuid()");
        String sinCotizacion = base.formatted(ob.id(), prov, "100.00", "ref-n-4", "k-n-4", pagador, "5.00", "NULL");
        String valida =
                base.formatted(ob.id(), prov, "105.00", "ref-n-5", "k-n-5", pagador, "5.00", "gen_random_uuid()");

        assertThat(rechazaLaBase(negativa)).contains("ck_orden_cobro_monto_comision");
        assertThat(rechazaLaBase(todaLaOrden)).contains("ck_orden_cobro_comision_aparte");
        assertThat(rechazaLaBase(mayorQueLaOrden)).contains("ck_orden_cobro_comision_aparte");
        assertThat(rechazaLaBase(sinCotizacion)).contains("ck_orden_cobro_comision_aparte");
        // Control: la fila bien formada SI entra (la prueba rechaza por la restriccion, no por otra cosa).
        assertThat(rechazaLaBase(valida)).isEmpty();
    }
}
