package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.MovimientoDelLibro;
import bo.aportaya.nucleofinanciero.infraestructura.DevolucionRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.SolicitudesDeReversoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-14 · que movimiento de una operacion se reversaria y por que hoy no se puede pedir. Es un aviso para no ofrecer lo que se va a
 * rechazar: {@link CU14ReversarTransaccion} lo vuelve a exigir todo.
 */
@Service
public class PedirReversoDesdeElLibro {

    /** Un reverso y una devolucion ya son la vuelta de otra cosa: no se ofrece deshacerlos. */
    private static final Set<String> YA_SON_LA_VUELTA = Set.of("REVERSO", "DEVOLUCION");

    private final Datos datos;
    private final ReversaDirecta directa;
    private final SolicitudesDeReversoRepositorio solicitudes;
    private final LoQueSePuedeReversar reversable;

    public PedirReversoDesdeElLibro(
            Datos datos,
            ReversaDirecta directa,
            SolicitudesDeReversoRepositorio solicitudes,
            ReversoRepositorio reversos,
            DevolucionRepositorio devoluciones) {
        this.datos = datos;
        this.directa = directa;
        this.solicitudes = solicitudes;
        this.reversable = new LoQueSePuedeReversar(reversos, devoluciones);
    }

    /** El movimiento de la operacion que se puede pedir reversar, o vacio si no hay uno solo que ofrecer. */
    @Transactional(readOnly = true)
    public Optional<Pedido> de(List<MovimientoDelLibro> movimientos, ContextoSesion ctx) {
        var propios = movimientos.stream()
                .filter(m -> !YA_SON_LA_VUELTA.contains(m.tipo()))
                .map(MovimientoDelLibro::transaccionId)
                .toList();
        return propios.size() != 1
                ? Optional.empty()
                : datos.conContexto(
                        ctx, dsl -> Optional.of(new Pedido(propios.getFirst(), impedimento(dsl, propios.getFirst()))));
    }

    private Optional<Impedimento> impedimento(DSLContext dsl, UUID transaccionId) {
        if (solicitudes.hayPendiente(dsl, transaccionId)) {
            return Optional.of(Impedimento.YA_PEDIDO);
        }
        try {
            reversable.exigirSinDevolver(dsl, reversable.exigir(dsl, transaccionId));
        } catch (ErrorDeNegocio yaVolvio) {
            return Optional.of(Impedimento.YA_DEVUELTA);
        }
        return directa.cerrada(dsl, transaccionId).map(i -> Impedimento.valueOf(i.name()));
    }

    public enum Impedimento {
        COMPRA_ENTREGADA,
        PAGO_CON_QR,
        CUOTA_CON_QR,
        YA_DEVUELTA,
        YA_PEDIDO
    }

    public record Pedido(UUID transaccionOriginalId, Optional<Impedimento> impedimento) {}
}
