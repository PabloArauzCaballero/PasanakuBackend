package bo.aportaya.publicidad.enlaces.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.enlaces.dominio.Enlace;
import bo.aportaya.publicidad.enlaces.infraestructura.CambiosDeEnlaceRepositorio;
import bo.aportaya.publicidad.enlaces.infraestructura.EnlaceRepositorio;
import bo.aportaya.publicidad.enlaces.infraestructura.EnlaceRepositorio.Filtro;
import bo.aportaya.publicidad.socios.aplicacion.TransaccionDeSocios;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** CU-185 · Lo que lee el backoffice: la lista, un enlace y quien cambio que. */
@Service
public class ConsultarEnlaces {

    private static final int POR_OMISION = 25;

    private final TransaccionDeSocios transaccion;
    private final EnlaceRepositorio enlaces;
    private final CambiosDeEnlaceRepositorio cambios;
    private final Reloj reloj;

    public ConsultarEnlaces(
            TransaccionDeSocios transaccion,
            EnlaceRepositorio enlaces,
            CambiosDeEnlaceRepositorio cambios,
            Reloj reloj) {
        this.transaccion = transaccion;
        this.enlaces = enlaces;
        this.cambios = cambios;
        this.reloj = reloj;
    }

    /** Una pagina; {@code hayMas} sale de pedir una fila de mas, no de contar. */
    public Pagina<Enlace> listar(
            String situacion,
            boolean porAprobar,
            Integer limite,
            OffsetDateTime despuesDeFecha,
            UUID despuesDeId,
            ContextoSesion ctx) {
        exigirCursorEntero(despuesDeFecha, despuesDeId);
        int tope = limite == null ? POR_OMISION : limite;
        var filtro = new Filtro(situacion, porAprobar, despuesDeFecha, despuesDeId);
        return Pagina.de(transaccion.en(ctx, dsl -> enlaces.pagina(dsl, filtro, ahora(), tope + 1)), tope);
    }

    public Enlace uno(UUID id, ContextoSesion ctx) {
        return transaccion.en(ctx, dsl -> enlaces.uno(dsl, id)).orElseThrow(EnlaceNoEncontrado::new);
    }

    public Pagina<Enlace.Cambio> historial(
            UUID id, Integer limite, OffsetDateTime despuesDeFecha, UUID despuesDeId, ContextoSesion ctx) {
        exigirCursorEntero(despuesDeFecha, despuesDeId);
        int tope = limite == null ? POR_OMISION : limite;
        return Pagina.de(
                transaccion.en(ctx, dsl -> {
                    enlaces.uno(dsl, id).orElseThrow(EnlaceNoEncontrado::new);
                    return cambios.historial(dsl, id, despuesDeFecha, despuesDeId, tope + 1);
                }),
                tope);
    }

    /** La hora con la que se decide si algo vencio; la misma para toda la respuesta. */
    public OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    public record Pagina<T>(List<T> items, boolean hayMas) {
        static <T> Pagina<T> de(List<T> filas, int tope) {
            return new Pagina<>(filas.size() > tope ? List.copyOf(filas.subList(0, tope)) : filas, filas.size() > tope);
        }
    }

    private static void exigirCursorEntero(OffsetDateTime fecha, UUID id) {
        if ((fecha == null) != (id == null)) {
            throw new ErrorDeNegocio(CodigoError.de(185, 8), "La página pedida no es válida.");
        }
    }
}
