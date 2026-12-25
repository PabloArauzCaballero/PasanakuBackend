package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.EvaluacionDeTope;
import bo.aportaya.nucleofinanciero.dominio.VentanaDeLimite;
import bo.aportaya.nucleofinanciero.infraestructura.ConsumoDeRetirosRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio.Cuenta;
import bo.aportaya.nucleofinanciero.infraestructura.LimiteRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.util.List;
import org.jooq.DSLContext;

/**
 * CU-40 para el retiro · cuanto se retiro ya en el dia, el mes o la ventana que diga el limite.
 *
 * <p>Lo consumido se CALCULA de las ordenes: lo pedido en la ventana, menos lo rechazado o reversado. No es un contador que haya que
 * sumar al pedir y restar al volver: el cupo vuelve solo cuando cambia el estado de la orden, una vez y en la ventana en que se
 * uso, y los retiros anteriores a este control tambien cuentan. {@code consumo_limite} recibe el resultado, para mostrarlo.
 *
 * <p>Todo con la cuenta bloqueada y con el MISMO instante que lleva la orden: con dos relojes, un pedido de medianoche se compararia
 * contra un dia y se anotaria en el otro. El dia y el mes son los de La Paz.
 */
public final class CupoDeRetiro {

    static final String CONCEPTO = "RETIRO";

    private final LimiteRepositorio limites;
    private final ConsumoDeRetirosRepositorio retiros;

    public CupoDeRetiro() {
        this(new LimiteRepositorio(), new ConsumoDeRetirosRepositorio());
    }

    CupoDeRetiro(LimiteRepositorio limites, ConsumoDeRetirosRepositorio retiros) {
        this.limites = limites;
        this.retiros = retiros;
    }

    static OffsetDateTime enLaPaz(OffsetDateTime momento) {
        return momento.atZoneSameInstant(Reloj.ZONA).toOffsetDateTime();
    }

    /** Lanza si este retiro, sumado a los de la ventana, pasa el monto o la cantidad. El tope por operacion lo mira CU-40. */
    void exigir(DSLContext dsl, Cuenta cuenta, Dinero monto, OffsetDateTime momento) {
        List<EvaluacionDeTope.Tope> topes = ventanas(dsl, cuenta, momento).stream()
                .map(v -> {
                    var usado = retiros.pedidos(dsl, cuenta.id(), v.rango());
                    return new EvaluacionDeTope.Tope(
                            CONCEPTO,
                            v.limite().ventana(),
                            v.limite().montoMaximo(),
                            v.limite().cantidadMaxima(),
                            Dinero.de(usado.monto(), v.limite().moneda()),
                            usado.cantidad());
                })
                .toList();
        if (topes.isEmpty()) {
            return;
        }
        var resultado = EvaluacionDeTope.evaluar(topes, monto);
        if (!resultado.permitido()) {
            boolean porCantidad = resultado.motivoRechazo().contains("cantidad maxima");
            throw new ErrorDeNegocio(CodigoError.de(40, porCantidad ? 3 : 2), resultado.motivoRechazo());
        }
    }

    /** Deja escrito lo consumido en las ventanas que contienen ese momento. Repetirlo da lo mismo. */
    int anotar(DSLContext dsl, Cuenta cuenta, OffsetDateTime momento, OffsetDateTime ahora) {
        var ventanas = ventanas(dsl, cuenta, momento);
        ventanas.forEach(v -> retiros.anotar(dsl, cuenta.id(), v.limite().id(), v.rango(), ahora));
        return ventanas.size();
    }

    private List<Ventana> ventanas(DSLContext dsl, Cuenta cuenta, OffsetDateTime momento) {
        OffsetDateTime local = enLaPaz(momento);
        return limites.vigentes(dsl, CONCEPTO, cuenta.nivelDiligencia(), local.toLocalDate()).stream()
                .filter(l -> !"OPERACION".equals(l.ventana()))
                .map(l -> new Ventana(l, VentanaDeLimite.resolver(l.ventana(), local)))
                .toList();
    }

    private record Ventana(LimiteRepositorio.Limite limite, VentanaDeLimite.Rango rango) {}
}
