package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.ConsumoDeRetirosRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Deja escrito en {@code consumo_limite} lo ya retirado en las ventanas abiertas. El freno no la necesita —se calcula de las ordenes
 * en cada pedido—: es para que lo que se MUESTRA como usado este bien antes del primer retiro nuevo. Repetirla da lo mismo.
 */
@Service
public class PonerAlDiaElCupoDeRetiros {

    /** La ventana mas larga del catalogo es el anio. */
    private static final int DIAS = 366;

    private final Datos datos;
    private final CuentaBilleteraRepositorio cuentas;
    private final ConsumoDeRetirosRepositorio retiros;
    private final Reloj reloj;
    private final CupoDeRetiro cupo = new CupoDeRetiro();

    public PonerAlDiaElCupoDeRetiros(
            Datos datos, CuentaBilleteraRepositorio cuentas, ConsumoDeRetirosRepositorio retiros, Reloj reloj) {
        this.datos = datos;
        this.cuentas = cuentas;
        this.retiros = retiros;
        this.reloj = reloj;
    }

    /** @param ultima la ultima cuenta del tramo; vacia si ya no quedan */
    public record Tramo(int cuentas, Optional<UUID> ultima) {}

    @Transactional
    public Tramo tramo(Optional<UUID> despuesDe, int cuantas, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    var ids = retiros.cuentasConRetiros(dsl, ahora.minusDays(DIAS), despuesDe, cuantas);
                    // En orden de id: el mismo en que las bloquea cualquier otra operacion.
                    ids.forEach(id -> cuentas.bloquear(dsl, id).ifPresent(c -> cupo.anotar(dsl, c, ahora, ahora)));
                    return new Tramo(ids.size(), ids.isEmpty() ? Optional.empty() : Optional.of(ids.getLast()));
                }));
    }
}
