package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento.EntradaAsiento;
import bo.aportaya.nucleofinanciero.dominio.OrigenAsiento;
import bo.aportaya.nucleofinanciero.dominio.Partida;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Vinculos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * H3.S1.M3 · la contrapartida del cobro por QR: el dinero entra por el banco recaudador, no sale de una billetera.
 *
 * <p>Decision de contabilidad, supuesto <b>a confirmar con Pablo y con el contador</b> (el plan MINIMO ya tiene la cuenta):
 *
 * <ul>
 *   <li><b>Debe</b>: la cuenta del plan a la que apunta la billetera puente de custodia (lo que el banco custodia; la misma
 *       pata que usa la recarga, {@link AsientoEspejoDeRecarga}).
 *   <li><b>Haber</b>: la cuenta del destino (el saldo del grupo o el fondo de garantia), en la moneda del cobro.
 * </ul>
 *
 * <p>La transaccion de billetera tiene las mismas dos patas: la puente sale y el grupo (o el fondo) recibe, asi el libro
 * y el mayor siguen diciendo lo mismo. El dinero nunca pasa por la cuenta del organizador (regla 91.5). La idempotencia la
 * garantiza quien llama ({@link ConsumoDeAportes}: marca del evento y clave {@code aporte-cobrado:<pagoId>} bajo bloqueo).
 */
@Component
public class AsientoDelCobroPorQr {

    /** El canal del cobro que entra por el banco recaudador. */
    static final String CANAL = "QR_INTEROPERABLE";

    private final CU24RegistrarAsiento cu24;
    private final CuentaBilleteraRepositorio cuentas;
    private final CuentaContableRepositorio plan;
    private final CuentasLogicas logicas;
    private final LibroDeBilletera libro;
    private final Reloj reloj;
    private final UUID cuentaPuenteDeCustodia;

    public AsientoDelCobroPorQr(
            CU24RegistrarAsiento cu24,
            CuentaBilleteraRepositorio cuentas,
            CuentaContableRepositorio plan,
            CuentasLogicas logicas,
            LibroDeBilletera libro,
            Reloj reloj,
            @Value("${aportaya.custodia.cuenta-puente}") UUID cuentaPuenteDeCustodia) {
        this.cu24 = cu24;
        this.cuentas = cuentas;
        this.plan = plan;
        this.logicas = logicas;
        this.libro = libro;
        this.reloj = reloj;
        this.cuentaPuenteDeCustodia = cuentaPuenteDeCustodia;
    }

    /** Lo que quedo escrito: la transaccion de billetera y su asiento. */
    record Asentado(UUID transaccionId, UUID asientoId) {}

    Asentado asentar(
            DSLContext dsl,
            AporteCobrado aporte,
            DestinoDelCobro hacia,
            UUID cuentaDelDestino,
            String clave,
            ContextoSesion ctx) {
        Dinero monto = aporte.monto();
        String deCustodia = plan.codigoDe(
                        dsl,
                        cuentas.cuentaContableDe(dsl, cuentaPuenteDeCustodia)
                                .orElseThrow(() -> sinMapeo(
                                        "La billetera puente de custodia no apunta a una cuenta del plan.", monto)))
                .orElseThrow(() -> sinMapeo("La cuenta del plan de la custodia no existe.", monto));
        String delDestino = logicas.codigoDe(hacia.cuentaLogica, monto.moneda())
                .orElseThrow(() -> sinMapeo(
                        "La cuenta logica «%s» no tiene codigo en el plan de cuentas para %s."
                                .formatted(hacia.cuentaLogica, monto.moneda()),
                        monto));
        // Bloqueo en orden de identificador, como el resto de los consumos: sin abrazo mortal.
        List.of(cuentaPuenteDeCustodia, cuentaDelDestino).stream().sorted().forEach(id -> cuentas.bloquear(dsl, id));
        var destino = cuentas.ver(dsl, cuentaDelDestino).orElseThrow();
        if (!destino.operativa()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(12, 3),
                    hacia.billetera + " esta " + destino.estado() + ".",
                    Map.of("pagoId", aporte.pagoId().toString()));
        }

        UUID transaccionId = UUID.randomUUID();
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        String glosa = "Cobro por QR, pago " + aporte.pagoId();
        var asiento = cu24.ejecutar(
                dsl,
                new EntradaAsiento(
                        OrigenAsiento.PAGO,
                        transaccionId,
                        List.of(
                                new Partida(deCustodia, monto.monto(), BigDecimal.ZERO, monto.moneda()),
                                new Partida(delDestino, BigDecimal.ZERO, monto.monto(), monto.moneda())),
                        glosa,
                        Optional.of(aporte.grupoId())),
                ctx);
        libro.registrarVinculada(
                dsl,
                transaccionId,
                hacia.tipoTransaccion,
                "OBLIGACION_APORTE",
                aporte.obligacionId(),
                "API",
                monto,
                clave,
                Optional.of(aporte.usuarioId()),
                List.of(
                        Pata.debito(cuentaPuenteDeCustodia, monto, glosa),
                        Pata.credito(cuentaDelDestino, monto, glosa)),
                new Vinculos(Optional.of(aporte.grupoId()), Optional.of(asiento.asientoId())),
                ahora);
        return new Asentado(transaccionId, asiento.asientoId());
    }

    private static ErrorDeNegocio sinMapeo(String mensaje, Dinero monto) {
        return new ErrorDeNegocio(
                CodigoError.de(24, 2),
                mensaje + " No se asienta el cobro sin su cuenta del plan (DECISION_REQUIRED de contabilidad).",
                Map.of("moneda", monto.moneda().name()));
    }
}
