package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.ReembolsoPedido;
import bo.aportaya.aportes.infraestructura.ReembolsosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-19 · que paso con cada reembolso, para Contabilidad y Finanzas. No aprueba ni rechaza. El rastro va en la misma transaccion:
 * si no se puede escribir, no se muestra nada. Nombra a quien pidio cada uno, que por la ruta es quien pago la cuota; el usuario
 * dueno de una cuota lo conoce {@code grupos}, no este servicio.
 */
@Service
public class ListarReembolsos {

    private static final String MOTIVO = "Listado de reembolsos pedidos (CU-19)";

    private final Datos datos;
    private final ReembolsosRepositorio reembolsos;
    private final Reloj reloj;

    public ListarReembolsos(Datos datos, ReembolsosRepositorio reembolsos, Reloj reloj) {
        this.datos = datos;
        this.reembolsos = reembolsos;
        this.reloj = reloj;
    }

    @Transactional
    public Pagina listar(
            String estado, OffsetDateTime antesDe, UUID antesDeId, int limite, String ip, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var filas = reembolsos.pagina(dsl, estado, antesDe, antesDeId, limite + 1);
            var items = filas.stream().limit(limite).toList();
            var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
            var personas = items.stream()
                    .map(ReembolsoPedido::solicitadoPor)
                    .distinct()
                    .toList();
            // Una pagina vacia tambien es una consulta: queda la de quien pregunto.
            (personas.isEmpty() ? List.of(ctx.usuarioId()) : personas)
                    .forEach(persona -> RastroDeLectura.registrar(
                            dsl, ctx.usuarioId(), persona, "HISTORIAL_PAGOS", MOTIVO, ip, ahora));
            return new Pagina(items, filas.size() > limite);
        });
    }

    public record Pagina(List<ReembolsoPedido> items, boolean hayMas) {}
}
