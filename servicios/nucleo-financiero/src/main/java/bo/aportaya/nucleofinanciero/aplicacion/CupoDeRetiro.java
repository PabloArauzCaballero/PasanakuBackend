package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.VentanaDeLimite;
import bo.aportaya.nucleofinanciero.infraestructura.ConsumoDeRetirosRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio.Cuenta;
import bo.aportaya.nucleofinanciero.infraestructura.LimiteRepositorio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.jooq.DSLContext;

/**
 * CU-40 para el retiro · deja en {@code consumo_limite} cuanto se retiro ya en cada ventana, para que CU-40 lo compare.
 *
 * <p>Lo consumido se CALCULA de las ordenes: lo pedido en la ventana, menos lo rechazado o reversado. No es un contador que haya que
 * sumar al pedir y restar al volver: el cupo vuelve solo cuando cambia el estado de la orden, una vez y en la ventana en que se
 * uso, y los retiros anteriores a este control tambien cuentan.
 *
 * <p>Con la cuenta bloqueada, y antes de comparar y despues de crear la orden, siempre con el MISMO instante que ella lleva.
 */
final class CupoDeRetiro {

    private static final String CONCEPTO = "RETIRO";

    private final LimiteRepositorio limites = new LimiteRepositorio();
    private final ConsumoDeRetirosRepositorio retiros = new ConsumoDeRetirosRepositorio();

    /** Escribe lo consumido en las ventanas que contienen ese momento. Repetirlo da lo mismo. */
    int anotar(DSLContext dsl, Cuenta cuenta, OffsetDateTime momento, OffsetDateTime ahora) {
        OffsetDateTime enLaPaz = momento.atZoneSameInstant(Reloj.ZONA).toOffsetDateTime();
        // Que limite rige, con la misma fecha que CU-40.
        LocalDate vigencia = momento.withOffsetSameInstant(ZoneOffset.UTC).toLocalDate();
        var porVentana = limites.vigentes(dsl, CONCEPTO, cuenta.nivelDiligencia(), vigencia).stream()
                .filter(l -> !"OPERACION".equals(l.ventana()))
                .toList();
        porVentana.forEach(
                l -> retiros.anotar(dsl, cuenta.id(), l.id(), VentanaDeLimite.resolver(l.ventana(), enLaPaz), ahora));
        return porVentana.size();
    }
}
