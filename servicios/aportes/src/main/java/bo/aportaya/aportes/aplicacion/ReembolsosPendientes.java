package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.PendienteDeReembolso;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.ReembolsosPendientesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-19 · lo que espera la segunda firma, con el importe del pago, lo de sus otros reembolsos y lo que queda. Lo que se dice aca no
 * autoriza nada: {@link CU19ReembolsarPago} lo vuelve a exigir todo.
 */
@Service
public class ReembolsosPendientes {

    private final Datos datos;
    private final ReembolsosPendientesRepositorio pendientes;
    private final PagoRepositorio pagos;
    private final CanalesDeReembolso canales;

    public ReembolsosPendientes(
            Datos datos,
            ReembolsosPendientesRepositorio pendientes,
            PagoRepositorio pagos,
            CanalesDeReembolso canales) {
        this.datos = datos;
        this.pendientes = pendientes;
        this.pagos = pagos;
        this.canales = canales;
    }

    @Transactional(readOnly = true)
    public Pagina listar(OffsetDateTime despuesDe, UUID despuesDeId, int limite, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var filas = pendientes.pagina(dsl, despuesDe, despuesDeId, limite + 1);
            var items = filas.stream()
                    .limit(limite)
                    .map(p -> {
                        // Cuenta tambien los pedidos sin aprobar, este incluido: es el tope que mira CU-19 al pedir.
                        Dinero tomado =
                                pagos.reembolsadoDe(dsl, p.pagoId(), p.monto().moneda());
                        return new Fila(
                                p,
                                tomado.menos(p.monto()),
                                p.montoDelPago().menos(tomado),
                                p.solicitadoPor().equals(ctx.usuarioId()),
                                ctx.usuarioId().equals(p.quienPago()),
                                canales.admite(p.canal()));
                    })
                    .toList();
            return new Pagina(items, filas.size() > limite);
        });
    }

    /** {@code otros}: los demas reembolsos del mismo pago, hechos o pedidos. {@code queda}: lo libre despues de todos. */
    public record Fila(
            PendienteDeReembolso pendiente,
            Dinero otros,
            Dinero queda,
            boolean loPidio,
            boolean loPago,
            boolean canalAdmitido) {}

    public record Pagina(List<Fila> items, boolean hayMas) {}
}
