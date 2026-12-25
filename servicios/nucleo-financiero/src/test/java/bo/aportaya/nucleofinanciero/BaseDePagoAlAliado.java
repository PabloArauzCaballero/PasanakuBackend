package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.aplicacion.CU13PagarAlAliado;
import bo.aportaya.nucleofinanciero.aplicacion.CU13PagarAlAliado.SalidaPago;
import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo.EntradaRetencion;
import bo.aportaya.nucleofinanciero.dominio.puertos.CotizadorDeComision;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentasDeSistemaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.RegistroDeIdempotencia;
import bo.aportaya.nucleofinanciero.infraestructura.RetencionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;

/**
 * Armado comun de las pruebas de {@code pagarAlAliado} (CORR-C H5) contra Postgres real. {@code tarifas} es un DOBLE
 * del contrato {@code CotizadorDeComision.costoDe} (regla 65) en tres niveles: correcto (gratuita = 0), limite
 * (comision que no divide exacto; comision = precio) e invalido (no responde). Las salidas «ASIENTO |», «CUADRE |»,
 * «IDEMPOTENCIA |», «EVENTO |» y «CARRERA |» son la evidencia 91.6.
 */
abstract class BaseDePagoAlAliado extends BaseDeInversiones {

    /** El doble de tarifas: lo que «responde» en esta prueba. Vacio = no respondio. */
    static final AtomicReference<Optional<Dinero>> TARIFA = new AtomicReference<>();

    /** Como la tarifas real, no acepta una clave que no sea UUID: un doble mas permisivo tapo el P0 del 2026-12-25. */
    static final CotizadorDeComision TARIFAS_DOBLE = (hecho, ref, base, clave) -> {
        UUID.fromString(clave);
        return TARIFA.get();
    };

    UUID usuario;
    UUID cuenta;
    UUID obligacion;
    UUID ingresos;
    UUID compra;
    UUID retencion;
    ContextoSesion publicidad;
    CU13PagarAlAliado pagoCU;

    @BeforeEach
    void prepararPago() {
        TARIFA.set(Optional.of(Dinero.cero(Moneda.BOB)));
        usuario = fixtura.usuario();
        cuenta = fixtura.billetera(usuario, "ESTANDAR", new BigDecimal("500.00"));
        obligacion = sistemaFx.obligacionConAliados("BOB");
        ingresos = sistemaFx.ingresosDePlataforma("BOB");
        compra = UUID.randomUUID();
        retencion = retenerCompraAAliado("120.00", compra, Optional.empty());
        publicidad = comoServicio("SERVICIO_PUBLICIDAD");
        pagoCU = pagoCon(Reloj.delSistema());
    }

    /**
     * El cliente HTTP con el JSON de produccion ({@code fail-on-unknown-properties: true}). El de {@code
     * RestClient.builder()} a secas es permisivo y tapaba que la respuesta de tarifas no se podia leer.
     */
    static org.springframework.web.client.RestClient.Builder clienteEstricto() {
        var json = new com.fasterxml.jackson.databind.ObjectMapper()
                .findAndRegisterModules()
                .enable(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        return org.springframework.web.client.RestClient.builder().messageConverters(convertidores -> {
            convertidores.clear();
            convertidores.add(new org.springframework.http.converter.json.MappingJackson2HttpMessageConverter(json));
        });
    }

    /** Lo que en produccion hace el respaldo de {@code @Retry} (los aspectos de Spring no estan aca): sin precio, vacio. */
    static CotizadorDeComision conRespaldo(CotizadorDeComision real) {
        return (hecho, ref, base, clave) -> {
            try {
                return real.costoDe(hecho, ref, base, clave);
            } catch (org.springframework.web.client.RestClientException sinPrecio) {
                return Optional.empty();
            }
        };
    }

    CU13PagarAlAliado pagoCon(Reloj reloj) {
        return pagoCon(reloj, TARIFAS_DOBLE);
    }

    CU13PagarAlAliado pagoCon(Reloj reloj, CotizadorDeComision tarifas) {
        return new CU13PagarAlAliado(
                new Datos(dsl),
                new CuentaBilleteraRepositorio(),
                new RetencionRepositorio(),
                new CuentasDeSistemaRepositorio(),
                retencionCU,
                new LibroDeBilletera(),
                new bo.aportaya.nucleofinanciero.infraestructura.MovimientoBilleteraRepositorio(),
                tarifas,
                new Outbox("nucleo_financiero"),
                reloj);
    }

    /** La retencion tal como la pide publicidad con el token de la persona (motivo, referencia, 7 dias). */
    UUID retenerCompraAAliado(String monto, UUID compraId, Optional<OffsetDateTime> expira) {
        return transaccion
                .execute(t -> retencionCU.retener(
                        new EntradaRetencion(
                                cuenta,
                                Dinero.de(monto, Moneda.BOB),
                                "COMPRA_A_ALIADO",
                                Optional.empty(),
                                Optional.of("COMPRA_A_ALIADO"),
                                Optional.of(compraId),
                                Optional.of(expira.orElse(
                                        OffsetDateTime.now(ZoneOffset.UTC).plusDays(7)))),
                        "ret-" + compraId,
                        contextoDe(usuario)))
                .retencionId();
    }

    SalidaPago pagar(String clave, UUID retencionId, ContextoSesion quien) {
        return transaccion.execute(t -> pagoCU.pagar(retencionId, clave, quien));
    }

    String codigo(Throwable e) {
        return ((ErrorDeNegocio) e).codigo().valor();
    }

    int asientosDe(UUID retencionId) {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.transaccion_billetera WHERE tipo='COMPRA_A_ALIADO' AND origen_id=?",
                retencionId);
    }

    String estadoDe(UUID retencionId) {
        return dsl.fetchOne("SELECT estado FROM nucleo_financiero.retencion_saldo WHERE id=?", retencionId)
                .get(0, String.class);
    }

    static CU13RetenerSaldo retencionConReloj(Reloj reloj) {
        return new CU13RetenerSaldo(
                new Datos(dsl),
                new CuentaBilleteraRepositorio(),
                new RetencionRepositorio(),
                new Outbox("nucleo_financiero"),
                reloj,
                new RegistroDeIdempotencia());
    }
}
