package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.LibroDeAsientosRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeAsientosRepositorio.Rastro;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * El rastro de quien mira el libro (regla 90.2.7), en la MISMA transaccion que la lectura: si no se puede escribir, no se
 * muestra nada. Una fila por persona alcanzada; una consulta que no toca la plata de nadie deja la de quien pregunto.
 *
 * <p>Corre como sistema a proposito. Las politicas de fila esconden las billeteras ajenas a un operador cuyo rol no ve datos de
 * personas: con el rol de la sesion, el rastro diria que se leyo a si mismo justo en el caso que mas importa registrar.
 */
@Component
class RastroDelLibro {

    private final LibroDeAsientosRepositorio libro;
    private final Reloj reloj;

    RastroDelLibro(LibroDeAsientosRepositorio libro, Reloj reloj) {
        this.libro = libro;
        this.reloj = reloj;
    }

    /** @param movimientos las transacciones de billetera que se van a mostrar */
    void dejar(
            DSLContext dsl, Collection<UUID> movimientos, Rastro rastro, int cantidad, String ip, ContextoSesion ctx) {
        Datos.comoSistema(dsl, () -> {
            var personas = libro.personasDe(dsl, movimientos);
            libro.registrarLectura(
                    dsl,
                    ctx.usuarioId(),
                    personas.isEmpty() ? List.of(ctx.usuarioId()) : personas,
                    rastro,
                    cantidad,
                    ip,
                    reloj.ahora().atOffset(ZoneOffset.UTC));
            return null;
        });
    }
}
