package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ReversosPendientesRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ReversosPendientesRepositorio.Linea;
import bo.aportaya.nucleofinanciero.infraestructura.ReversosPendientesRepositorio.Pendiente;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-14 · lo que espera la segunda firma, con el asiento que saldria y por que quien mira no puede darla. Lo que se dice aca no
 * autoriza nada: {@link CU14ReversarTransaccion} lo vuelve a exigir todo.
 */
@Service
public class ReversosPendientes {

    /** Por que quien mira no puede autorizar una solicitud. */
    public enum Impedimento {
        LA_PEDISTE,
        TENES_PARTE,
        COMPRA_ENTREGADA,
        PAGO_CON_QR
    }

    private final Datos datos;
    private final ReversosPendientesRepositorio pendientes;
    private final ReversaDirecta directa;
    private final ReversoRepositorio reversos;
    private final CuentaBilleteraRepositorio cuentas;

    public ReversosPendientes(
            Datos datos,
            ReversosPendientesRepositorio pendientes,
            ReversaDirecta directa,
            ReversoRepositorio reversos,
            CuentaBilleteraRepositorio cuentas) {
        this.datos = datos;
        this.pendientes = pendientes;
        this.directa = directa;
        this.reversos = reversos;
        this.cuentas = cuentas;
    }

    @Transactional(readOnly = true)
    public Pagina listar(
            Optional<OffsetDateTime> despuesDe, Optional<UUID> despuesDeId, int limite, ContextoSesion ctx) {
        if (despuesDe.isPresent() != despuesDeId.isPresent()) {
            throw new ErrorDeNegocio(CodigoError.de(14, 4), "El cursor lleva la fecha y el identificador juntos.");
        }
        return datos.conContexto(ctx, dsl -> {
            var filas = pendientes.pagina(dsl, ctx.usuarioId(), despuesDe, despuesDeId, limite + 1);
            var items = filas.stream()
                    .limit(limite)
                    .map(p -> new Fila(
                            p,
                            impedimento(dsl, p, ctx.usuarioId()),
                            RestitucionDelReverso.haceFalta(
                                    dsl,
                                    cuentas,
                                    reversos.original(dsl, p.transaccionOriginalId())
                                            .orElseThrow()),
                            p.asientoId()
                                    .map(a -> pendientes.contraAsiento(dsl, a))
                                    .orElse(List.of())))
                    .toList();
            return new Pagina(items, filas.size() > limite);
        });
    }

    private Optional<Impedimento> impedimento(DSLContext dsl, Pendiente p, UUID quienMira) {
        if (p.solicitadaPor().equals(quienMira)) {
            return Optional.of(Impedimento.LA_PEDISTE);
        }
        if (p.tieneParte()) {
            return Optional.of(Impedimento.TENES_PARTE);
        }
        return directa.cerrada(dsl, p.transaccionOriginalId());
    }

    public record Fila(
            Pendiente pendiente,
            Optional<Impedimento> impedimento,
            boolean dejaRestitucion,
            List<Linea> contraAsiento) {}

    public record Pagina(List<Fila> items, boolean hayMas) {}
}
