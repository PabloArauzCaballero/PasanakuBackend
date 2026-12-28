package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.RetiroPendiente;
import bo.aportaya.nucleofinanciero.dominio.RetiroPendiente.Cursor;
import bo.aportaya.nucleofinanciero.dominio.RetiroPendiente.Liberacion;
import bo.aportaya.nucleofinanciero.infraestructura.RetirosPendientesRepositorio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.BanderaDeRetirosDeSocio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** CU-11 / CU-149 · que retiros esperan y hace cuanto, para que Tesoreria vea el que no avanza. Solo lectura. */
@Service
public class ConsultarRetirosPendientes {

    private final Datos datos;
    private final RetirosPendientesRepositorio pendientes;
    private final Reloj reloj;
    private final BanderaDeRetirosDeSocio negocios;

    public ConsultarRetirosPendientes(
            Datos datos, RetirosPendientesRepositorio pendientes, Reloj reloj, BanderaDeRetirosDeSocio negocios) {
        this.negocios = negocios;
        this.datos = datos;
        this.pendientes = pendientes;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public Pagina listar(
            int limite, Optional<OffsetDateTime> despuesDe, Optional<UUID> despuesDeId, ContextoSesion ctx) {
        if (despuesDe.isPresent() != despuesDeId.isPresent()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(11, 20), "El cursor no es valido: pedi la lista desde el principio.");
        }
        var cursor = despuesDe.map(d -> new Cursor(d, despuesDeId.get()));
        return datos.conContexto(ctx, dsl -> {
            // Ordenes de todos: la politica de fila solo le muestra a cada persona las suyas.
            var filas = Datos.comoSistema(dsl, () -> pendientes.listar(dsl, cursor, limite + 1));
            boolean hayMas = filas.size() > limite;
            var items = filas.stream()
                    .limit(limite)
                    .map(r -> conEspera(r, ctx.usuarioId()))
                    .toList();
            return new Pagina(items, hayMas ? Optional.of(items.getLast().retiro()) : Optional.empty());
        });
    }

    private Espera conEspera(RetiroPendiente r, UUID quienMira) {
        return new Espera(
                r,
                Math.max(
                        0,
                        Duration.between(r.solicitadoEn().toInstant(), reloj.ahora())
                                .toHours()),
                r.liberacion(negocios.salenDesde()),
                r.propuestaPor().filter(quienMira::equals).isPresent());
    }

    /** @param horas completas desde que se pidio. */
    public record Espera(RetiroPendiente retiro, long horas, Liberacion liberacion, boolean propuestaPropia) {}

    public record Pagina(List<Espera> items, Optional<RetiroPendiente> ultimo) {}
}
