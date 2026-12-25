package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.PagoDeReparto;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeAsientosRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RepartoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-215 · los pagos de los grupos que terminaron: los propios, y los que esperan para Tesoreria. Lo que lee Tesoreria es plata
 * de otras personas: el rastro va en la misma transaccion, y si no se puede escribir no se muestra nada (regla 90.2.7).
 */
@Service
public class ConsultarRepartos {

    private final Datos datos;
    private final RepartoRepositorio repartos;
    private final LibroDeAsientosRepositorio rastro;
    private final Reloj reloj;

    public ConsultarRepartos(Datos datos, RepartoRepositorio repartos, LibroDeAsientosRepositorio rastro, Reloj reloj) {
        this.datos = datos;
        this.repartos = repartos;
        this.rastro = rastro;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public Pagina mios(Optional<UUID> despuesDe, int limite, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> pagina(repartos.de(dsl, ctx.usuarioId(), despuesDe, limite + 1), limite));
    }

    /** El permiso lo exige la pagina. La politica de fila solo deja ver lo propio, asi que se lee como sistema. */
    @Transactional
    public Pagina porRevisar(Optional<UUID> despuesDe, int limite, String ip, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var pagina = pagina(Datos.comoSistema(dsl, () -> repartos.porRevisar(dsl, despuesDe, limite + 1)), limite);
            var personas = pagina.items().stream()
                    .map(PagoDeReparto::usuarioId)
                    .distinct()
                    .toList();
            rastro.registrarLectura(
                    dsl,
                    ctx.usuarioId(),
                    personas.isEmpty() ? List.of(ctx.usuarioId()) : personas,
                    "Pagos pendientes de grupos terminados (CU-215)",
                    pagina.items().size(),
                    ip,
                    reloj.ahora().atOffset(ZoneOffset.UTC));
            return pagina;
        });
    }

    private static Pagina pagina(List<PagoDeReparto> filas, int limite) {
        if (filas.size() <= limite) {
            return new Pagina(filas, Optional.empty());
        }
        var items = List.copyOf(filas.subList(0, limite));
        return new Pagina(items, Optional.of(items.get(limite - 1).id()));
    }

    public record Pagina(List<PagoDeReparto> items, Optional<UUID> proximo) {}
}
