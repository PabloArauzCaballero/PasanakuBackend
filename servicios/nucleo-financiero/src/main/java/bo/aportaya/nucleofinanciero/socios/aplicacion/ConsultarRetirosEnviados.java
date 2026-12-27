package bo.aportaya.nucleofinanciero.socios.aplicacion;

import bo.aportaya.nucleofinanciero.socios.dominio.MovimientoDeSocio.Cursor;
import bo.aportaya.nucleofinanciero.socios.dominio.RetiroEnviado;
import bo.aportaya.nucleofinanciero.socios.infraestructura.RetirosEnviadosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-149 · que retiros de un negocio pudieron salir desde una hora, para quien decide casos en Cumplimiento. Mirar deja rastro en la
 * misma transaccion: si no se puede escribir, no se muestra. Un negocio sin billetera es una lista vacia.
 */
@Service
public class ConsultarRetirosEnviados {

    private final Datos datos;
    private final RetirosEnviadosRepositorio retiros;

    public ConsultarRetirosEnviados(Datos datos, RetirosEnviadosRepositorio retiros) {
        this.datos = datos;
        this.retiros = retiros;
    }

    @Transactional
    public Pagina desde(UUID socioId, OffsetDateTime desde, int limite, Optional<String> cursor, ContextoSesion ctx) {
        var despuesDe = cursor.map(CursorDeSocio::leer);
        return datos.conContexto(
                ctx,
                // Son de un negocio: la politica de fila no se las muestra a ninguna persona.
                dsl -> Datos.comoSistema(dsl, () -> {
                    var filas = retiros.desde(dsl, socioId, desde, despuesDe, limite + 1);
                    var items = filas.stream().limit(limite).toList();
                    retiros.anotarLectura(
                            dsl, socioId, ctx.usuarioId(), ctx.rol(), correlacion(ctx), desde, items.size());
                    return new Pagina(
                            items,
                            filas.size() > limite
                                    ? Optional.of(CursorDeSocio.escribir(new Cursor(
                                            items.getLast().pedidoEn(),
                                            items.getLast().ordenId())))
                                    : Optional.empty());
                }));
    }

    /** La columna es un UUID: si la traza no lo es, uno estable que sale de ella. */
    private static UUID correlacion(ContextoSesion ctx) {
        String traza = ctx.traza().id();
        try {
            return UUID.fromString(traza);
        } catch (IllegalArgumentException noEsUuid) {
            return UUID.nameUUIDFromBytes(traza.getBytes(StandardCharsets.UTF_8));
        }
    }

    public record Pagina(List<RetiroEnviado> items, Optional<String> proximoCursor) {}
}
