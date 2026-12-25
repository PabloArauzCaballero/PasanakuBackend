package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento.EntradaAsiento;
import bo.aportaya.nucleofinanciero.dominio.OrigenAsiento;
import bo.aportaya.nucleofinanciero.dominio.Partida;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.nucleofinanciero.infraestructura.AporteAplicadoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Vinculos;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio.Movimiento;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio.Original;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Lo que le falta al reverso (CU-14) de una cuota pagada por QR. Su espejo devuelve la plata a la custodia, que nunca la
 * solto: la cuota volvia a deberse y a quien la pago no le quedaba nada a favor. Aca esa plata pasa al saldo de la persona,
 * con su asiento, en la misma transaccion.
 */
@Component
public class DevolucionDeCuotaPorQr {

    private static final String ORIGEN = "OBLIGACION_APORTE";
    private static final String DEVOLUCION = "DEVOLUCION";

    private final CuentaBilleteraRepositorio cuentas;
    private final AporteAplicadoRepositorio aportes;
    private final AsientoRepositorio asientos;
    private final CuentaContableRepositorio plan;
    private final CuentasLogicas logicas;
    private final CU24RegistrarAsiento mayor;
    private final LibroDeBilletera libro;

    public DevolucionDeCuotaPorQr(
            CuentaBilleteraRepositorio cuentas,
            AporteAplicadoRepositorio aportes,
            AsientoRepositorio asientos,
            CuentaContableRepositorio plan,
            CuentasLogicas logicas,
            CU24RegistrarAsiento mayor,
            LibroDeBilletera libro) {
        this.cuentas = cuentas;
        this.aportes = aportes;
        this.asientos = asientos;
        this.plan = plan;
        this.logicas = logicas;
        this.mayor = mayor;
        this.libro = libro;
    }

    /** La billetera de la persona, si esto es una cuota que no salio de una billetera; vacio en cualquier otro reverso. */
    Optional<UUID> quienRecibe(DSLContext dsl, Original original) {
        boolean esCobro = ORIGEN.equals(original.origenTipo()) && !DEVOLUCION.equals(original.tipo());
        if (!esCobro || cuentas.ver(dsl, custodiaDe(original)).orElseThrow().usuarioId() != null) {
            return Optional.empty();
        }
        return Optional.of(aportes.billeteraDelTitular(dsl, original.id())
                .filter(id -> cuentas.ver(dsl, id).orElseThrow().operativa())
                .orElseThrow(() -> noSePuede("La persona no tiene una billetera activa donde recibir la plata.")));
    }

    /**
     * Las cuentas del plan de los dos asientos, todas juntas y antes del primero: tomarlas de a uno dejaria esperar en
     * circulo con una transferencia de una persona a su grupo.
     */
    void bloquearElPlan(DSLContext dsl, Original original) {
        var ids = new ArrayList<UUID>();
        original.asientoId()
                .ifPresent(asiento -> asientos.movimientosDe(dsl, asiento).forEach(m -> ids.add(m.cuentaId())));
        logicas.codigoDe(ConsumoDeAportes.SALDO_USUARIOS, original.montoTotal().moneda())
                .flatMap(codigo -> plan.porCodigo(dsl, codigo))
                .ifPresent(cuenta -> ids.add(cuenta.id()));
        plan.bloquear(dsl, ids);
    }

    /** Va despues del espejo y dentro de su transaccion. La unicidad la da el reverso: uno por original (R-BIL-15). */
    void aplicar(DSLContext dsl, Original original, UUID persona, ContextoSesion ctx, OffsetDateTime ahora) {
        UUID asientoDelCobro = original.asientoId()
                .orElseThrow(() -> noSePuede("Esa cuota no esta en el mayor: se corrige antes de reversar."));
        String custodia = asientos.movimientosDe(dsl, asientoDelCobro).stream()
                .filter(m -> m.debe().signum() > 0)
                .findFirst()
                .flatMap(m -> plan.codigoDe(dsl, m.cuentaId()))
                .orElseThrow();
        var monto = original.montoTotal();
        String personas = logicas.codigoDe(ConsumoDeAportes.SALDO_USUARIOS, monto.moneda())
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(24, 2), "El saldo de las personas no tiene cuenta del plan en esa moneda."));

        UUID transaccionId = UUID.randomUUID();
        String glosa = "Devolucion de la cuota por QR reversada " + original.id();
        var asiento = mayor.ejecutar(
                dsl,
                new EntradaAsiento(
                        OrigenAsiento.PAGO,
                        transaccionId,
                        List.of(
                                new Partida(custodia, monto.monto(), BigDecimal.ZERO, monto.moneda()),
                                new Partida(personas, BigDecimal.ZERO, monto.monto(), monto.moneda())),
                        glosa,
                        Optional.empty()),
                ctx);
        libro.registrarVinculada(
                dsl,
                transaccionId,
                DEVOLUCION,
                ORIGEN,
                original.origenId(),
                "API",
                monto,
                "reverso-de-cuota-por-qr:" + original.id(),
                Optional.empty(),
                List.of(Pata.debito(custodiaDe(original), monto, glosa), Pata.credito(persona, monto, glosa)),
                new Vinculos(Optional.empty(), Optional.of(asiento.asientoId())),
                ahora);
    }

    private static UUID custodiaDe(Original original) {
        return original.patas().stream()
                .filter(p -> "DEBITO".equals(p.sentido()))
                .map(Movimiento::cuentaId)
                .findFirst()
                .orElseThrow();
    }

    private static ErrorDeNegocio noSePuede(String porQue) {
        return new ErrorDeNegocio(CodigoError.de(14, 7), porQue);
    }
}
