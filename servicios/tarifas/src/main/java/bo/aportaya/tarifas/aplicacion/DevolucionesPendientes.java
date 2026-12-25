package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.tarifas.dominio.MaximoDevolvible;
import bo.aportaya.tarifas.dominio.PendienteDeDevolucion;
import bo.aportaya.tarifas.infraestructura.DevengoRepositorio;
import bo.aportaya.tarifas.infraestructura.DevolucionRepositorio;
import bo.aportaya.tarifas.infraestructura.DevolucionesPendientesRepositorio;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-33 · lo que espera la segunda firma, con cuanto se cobro, cuanto ya se devolvio y por que quien mira no puede autorizarla.
 * Lo que se dice aca no autoriza nada: {@link CU33DevolverComision} lo vuelve a exigir todo.
 */
@Service
public class DevolucionesPendientes {

    /** Por que quien mira no puede autorizar una devolucion. */
    public enum Impedimento {
        LA_PEDISTE,
        TENES_PARTE,
        SIN_SOLICITANTE,
        NO_QUEDA
    }

    private final Datos datos;
    private final DevolucionesPendientesRepositorio pendientes;
    private final DevengoRepositorio devengos;
    private final DevolucionRepositorio devoluciones;

    public DevolucionesPendientes(
            Datos datos,
            DevolucionesPendientesRepositorio pendientes,
            DevengoRepositorio devengos,
            DevolucionRepositorio devoluciones) {
        this.datos = datos;
        this.pendientes = pendientes;
        this.devengos = devengos;
        this.devoluciones = devoluciones;
    }

    @Transactional(readOnly = true)
    public Pagina listar(OffsetDateTime despuesDe, UUID despuesDeId, int limite, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var filas = pendientes.pagina(dsl, despuesDe, despuesDeId, limite + 1);
            return new Pagina(
                    filas.stream()
                            .limit(limite)
                            .map(p -> fila(dsl, p, ctx.usuarioId()))
                            .toList(),
                    filas.size() > limite);
        });
    }

    private Fila fila(DSLContext dsl, PendienteDeDevolucion p, UUID quienMira) {
        var moneda = p.monto().moneda();
        var maximo = new MaximoDevolvible(
                devengos.cobradoDe(dsl, p.devengoId(), moneda), devoluciones.devueltoDe(dsl, p.devengoId(), moneda));
        return new Fila(
                p, maximo.cobrado(), maximo.yaDevuelto(), maximo.disponible(), impedimento(p, maximo, quienMira));
    }

    private static Optional<Impedimento> impedimento(PendienteDeDevolucion p, MaximoDevolvible maximo, UUID quienMira) {
        if (p.solicitadaPor() == null) {
            return Optional.of(Impedimento.SIN_SOLICITANTE);
        }
        if (p.solicitadaPor().equals(quienMira)) {
            return Optional.of(Impedimento.LA_PEDISTE);
        }
        if (p.quienPago().equals(quienMira)) {
            return Optional.of(Impedimento.TENES_PARTE);
        }
        return maximo.admite(p.monto()) ? Optional.empty() : Optional.of(Impedimento.NO_QUEDA);
    }

    /** {@code queda}: lo que se puede devolver todavia, sin contar esta. */
    public record Fila(
            PendienteDeDevolucion pendiente,
            Dinero cobrado,
            Dinero yaDevuelto,
            Dinero queda,
            Optional<Impedimento> impedimento) {}

    public record Pagina(List<Fila> items, boolean hayMas) {}
}
