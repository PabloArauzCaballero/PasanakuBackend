package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.ObligacionesPorVencerRepositorio;
import bo.aportaya.aportes.dominio.ObligacionPorVencer.Cursor;
import bo.aportaya.aportes.dominio.ObligacionPorVencer;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** La respuesta a {@code notificaciones} sobre que cuotas recordar. Con rol de sistema: pregunta un servicio. */
@Service
public class ConsultarObligacionesPorVencer {

    private final Datos datos;
    private final ObligacionesPorVencerRepositorio obligaciones;

    public ConsultarObligacionesPorVencer(Datos datos, ObligacionesPorVencerRepositorio obligaciones) {
        this.datos = datos;
        this.obligaciones = obligaciones;
    }

    /** Lee una fila de mas para saber si hay pagina siguiente. */
    @Transactional(readOnly = true)
    public Pagina entre(LocalDate desde, LocalDate hasta, Optional<Cursor> despuesDe, int limite, ContextoSesion ctx) {
        var sistema = ContextoSesion.deSistema(ctx.usuarioId(), new Traza(ctx.traza().id()));
        List<ObligacionPorVencer> filas = datos.conContexto(
                sistema, dsl -> obligaciones.entre(dsl, desde, hasta, despuesDe, limite + 1));
        if (filas.size() <= limite) {
            return new Pagina(filas, Optional.empty());
        }
        var items = List.copyOf(filas.subList(0, limite));
        var ultima = items.get(items.size() - 1);
        return new Pagina(items, Optional.of(new Cursor(ultima.vence(), ultima.obligacionId())));
    }

    public record Pagina(List<ObligacionPorVencer> obligaciones, Optional<Cursor> siguiente) {}
}
