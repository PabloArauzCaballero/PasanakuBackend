package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.ActoDeRestitucion;
import bo.aportaya.nucleofinanciero.dominio.ActoDeRestitucion.Tipo;
import bo.aportaya.nucleofinanciero.dominio.Restitucion;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeAsientosRepositorio.Rastro;
import bo.aportaya.nucleofinanciero.infraestructura.RestitucionesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** CU-245 · cuanto falta de cada restitucion, sus actos y si se puede cobrar o asumir. Deja rastro de quien miro. */
@Service
public class ConsultarRestituciones {

    private final Datos datos;
    private final RestitucionesRepositorio restituciones;
    private final AsientoDeRestitucion asiento;
    private final RastroDelLibro rastro;
    private final Reloj reloj;

    ConsultarRestituciones(
            Datos datos,
            RestitucionesRepositorio restituciones,
            AsientoDeRestitucion asiento,
            RastroDelLibro rastro,
            Reloj reloj) {
        this.datos = datos;
        this.restituciones = restituciones;
        this.asiento = asiento;
        this.rastro = rastro;
        this.reloj = reloj;
    }

    @Transactional
    public Pagina listar(
            Optional<Boolean> cerradas,
            Optional<OffsetDateTime> despuesDe,
            Optional<UUID> despuesDeId,
            int limite,
            String ip,
            ContextoSesion ctx) {
        if (despuesDe.isPresent() != despuesDeId.isPresent()) {
            throw new ErrorDeNegocio(CodigoError.de(245, 7), "El cursor lleva la fecha y el identificador juntos.");
        }
        var hoy = LocalDate.ofInstant(reloj.ahora(), Reloj.ZONA);
        return datos.conContexto(ctx, dsl -> {
            var filas = restituciones.pagina(dsl, cerradas.orElse(null), despuesDe, despuesDeId, hoy, limite + 1);
            var pagina = filas.stream().limit(limite).toList();
            var actos = restituciones.de(
                    dsl, pagina.stream().map(Restitucion::reversoId).toList());
            rastro.dejar(
                    dsl,
                    pagina.stream().map(Restitucion::transaccionOriginalId).toList(),
                    Rastro.lectura("Listado de restituciones (CU-245)"),
                    pagina.size(),
                    ip,
                    ctx);
            var items = pagina.stream()
                    .map(r -> new Fila(
                            r,
                            actos.getOrDefault(r.reversoId(), List.of()),
                            asiento.definido(Tipo.PAGO, r.monto().moneda()),
                            asiento.definido(Tipo.ASUMIDA, r.monto().moneda())))
                    .toList();
            return new Pagina(items, filas.size() > limite);
        });
    }

    /** {@code sePuedeCobrar} y {@code sePuedeAsumir}: si Contabilidad ya definio con que cuentas. */
    public record Fila(
            Restitucion restitucion, List<ActoDeRestitucion> actos, boolean sePuedeCobrar, boolean sePuedeAsumir) {}

    public record Pagina(List<Fila> items, boolean hayMas) {}
}
