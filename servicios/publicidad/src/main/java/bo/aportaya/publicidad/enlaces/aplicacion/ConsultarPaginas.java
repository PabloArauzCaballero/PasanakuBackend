package bo.aportaya.publicidad.enlaces.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.publicidad.enlaces.dominio.Bloque;
import bo.aportaya.publicidad.enlaces.dominio.CodigoDeEnlace;
import bo.aportaya.publicidad.enlaces.dominio.FilaDePagina;
import bo.aportaya.publicidad.enlaces.dominio.PaginaDeEnlaces;
import bo.aportaya.publicidad.enlaces.dominio.PaginaPublicada;
import bo.aportaya.publicidad.enlaces.dominio.VersionDePagina;
import bo.aportaya.publicidad.enlaces.infraestructura.PaginaRepositorio;
import bo.aportaya.publicidad.enlaces.infraestructura.VersionDePaginaRepositorio;
import bo.aportaya.publicidad.socios.aplicacion.TransaccionDeSocios;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** CU-186 · Lo que lee el backoffice y lo que ve cualquiera sin sesion. */
@Service
public class ConsultarPaginas {

    private static final int POR_OMISION = 25;
    /** Quien lee cuando no hay sesion. */
    private static final UUID PROCESO = UUID.nameUUIDFromBytes("publicidad.paginas.ver".getBytes());

    private final TransaccionDeSocios transaccion;
    private final PaginaRepositorio paginas;
    private final VersionDePaginaRepositorio versiones;

    public ConsultarPaginas(
            TransaccionDeSocios transaccion, PaginaRepositorio paginas, VersionDePaginaRepositorio versiones) {
        this.transaccion = transaccion;
        this.paginas = paginas;
        this.versiones = versiones;
    }

    public ConsultarEnlaces.Pagina<FilaDePagina> listar(
            boolean porAprobar,
            Integer limite,
            OffsetDateTime despuesDeFecha,
            UUID despuesDeId,
            ContextoSesion ctx) {
        if ((despuesDeFecha == null) != (despuesDeId == null)) {
            throw new ErrorDeNegocio(CodigoError.de(185, 8), "La página pedida no es válida.");
        }
        int tope = limite == null ? POR_OMISION : limite;
        return ConsultarEnlaces.Pagina.de(
                transaccion.en(
                        ctx, dsl -> paginas.lista(dsl, porAprobar, despuesDeFecha, despuesDeId, tope + 1)),
                tope);
    }

    public PaginaDeEnlaces una(UUID id, ContextoSesion ctx) {
        return transaccion.en(ctx, dsl -> paginas.una(dsl, id)).orElseThrow(PaginaNoEncontrada::new);
    }

    public ConsultarEnlaces.Pagina<VersionDePagina> versiones(
            UUID id, Integer limite, Integer despuesDeNumero, ContextoSesion ctx) {
        int tope = limite == null ? POR_OMISION : limite;
        return ConsultarEnlaces.Pagina.de(
                transaccion.en(ctx, dsl -> {
                    paginas.una(dsl, id).orElseThrow(PaginaNoEncontrada::new);
                    return versiones.lista(dsl, id, despuesDeNumero, tope + 1);
                }),
                tope);
    }

    public Optional<List<Bloque>> publicados(String codigo, Traza traza) {
        return publicada(codigo, traza).map(PaginaPublicada::bloques);
    }

    public Optional<PaginaPublicada> publicada(String codigo, Traza traza) {
        if (!CodigoDeEnlace.tieneForma(codigo)) {
            return Optional.empty();
        }
        return transaccion.en(ContextoSesion.deSistema(PROCESO, traza), dsl -> paginas.publicada(dsl, codigo));
    }

    /** A donde lleva el bloque publicado en esa posicion, si es un enlace. */
    public Optional<BloqueAbierto> destinoDeBloque(String codigo, int posicion, Traza traza) {
        return publicada(codigo, traza)
                .filter(p -> posicion >= 0 && posicion < p.bloques().size())
                .filter(p -> p.bloques().get(posicion).esEnlace())
                .map(p -> new BloqueAbierto(p.paginaId(), p.bloques().get(posicion).destino()));
    }

    public record BloqueAbierto(UUID paginaId, String destino) {}
}
