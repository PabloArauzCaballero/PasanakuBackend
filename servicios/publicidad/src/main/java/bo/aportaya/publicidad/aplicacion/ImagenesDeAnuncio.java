package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.dominio.ArchivoPorLeer;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.dominio.ImagenDeAnuncio;
import bo.aportaya.publicidad.dominio.anuncios.ImagenSubida;
import bo.aportaya.publicidad.infraestructura.AnunciosRepositorio;
import bo.aportaya.publicidad.socios.aplicacion.TransaccionDeSocios;
import bo.aportaya.publicidad.socios.dominio.AlmacenDelSocio;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * CU-183 · la imagen de un anuncio: se valida por su contenido, se guarda en el almacen privado y queda en la cola de
 * revision de CU-112. En la base va la clave del objeto, nunca una URL (ADR-034).
 */
@Service
public class ImagenesDeAnuncio {

    private final TransaccionDeSocios transaccion;
    private final AnunciosRepositorio anuncios;
    private final CU112ModerarPieza moderacion;
    private final AlmacenDelSocio almacen;

    public ImagenesDeAnuncio(
            TransaccionDeSocios transaccion,
            AnunciosRepositorio anuncios,
            CU112ModerarPieza moderacion,
            AlmacenDelSocio almacen) {
        this.transaccion = transaccion;
        this.anuncios = anuncios;
        this.moderacion = moderacion;
        this.almacen = almacen;
    }

    /**
     * Cada lectura y la escritura abren su transaccion: guardar el archivo es una llamada de red y no puede retener una conexion. Si la base
     * falla despues, queda un objeto que nadie referencia; al reves quedaria una pieza sin imagen.
     */
    public ImagenSubida subir(Subida s, UUID clave, ContextoSesion ctx) {
        UUID id = identificador("imagen", clave, ctx);
        var previa = una(s.anuncianteId(), id, ctx);
        if (previa.isPresent()) {
            return previa.get();
        }
        ImagenDeAnuncio.exigirPeso(s.archivo().bytes());
        String recurso = s.archivo().leer(datos -> {
            var imagen = ImagenDeAnuncio.de(datos);
            return guardar(imagen.sinRastro(datos), imagen.tipoMime());
        });
        try {
            transaccion.en(
                    ctx,
                    dsl -> moderacion.subir(
                            id,
                            new CU112ModerarPieza.EntradaPieza(
                                    s.anuncianteId(), s.titulo(), s.texto(), recurso, "IMAGEN"),
                            ctx));
        } catch (RuntimeException e) {
            // Dos subidas iguales a la vez: gano la otra, y es la misma imagen. Queda un archivo que nadie referencia.
            if (!TransaccionDeSocios.violo(e, "pk_pieza_creativa")) {
                throw e;
            }
        }
        return una(s.anuncianteId(), id, ctx).orElseThrow();
    }

    public List<ImagenSubida> listar(UUID anuncianteId, int limite, ContextoSesion ctx) {
        return transaccion.en(ctx, dsl -> anuncios.imagenes(dsl, anuncianteId, null, limite));
    }

    public Contenido contenidoDeLaPieza(UUID piezaId, ContextoSesion ctx) {
        return contenido(transaccion
                .en(ctx, dsl -> anuncios.recursoDeLaPieza(dsl, piezaId))
                .orElseThrow(() -> new AnuncioNoEncontrado("Esa imagen no existe.")));
    }

    Contenido contenido(String recurso) {
        if (!ImagenDeAnuncio.esPropia(recurso)) {
            throw new AnuncioNoEncontrado("Esa imagen no se subio como archivo.");
        }
        try {
            var imagen = ImagenAbierta.de(almacen.abrir(recurso))
                    .orElseThrow(() -> new AnuncioNoEncontrado("Esa imagen no se puede leer."));
            return new Contenido(imagen.abierto(), imagen.tipo());
        } catch (AlmacenDelSocio.AlmacenNoDisponible caido) {
            throw new AlmacenCaido();
        }
    }

    private String guardar(byte[] archivo, String tipo) {
        try {
            return almacen.guardar(ImagenDeAnuncio.CARPETA, archivo, tipo);
        } catch (AlmacenDelSocio.AlmacenNoDisponible caido) {
            throw new AlmacenCaido();
        }
    }

    private java.util.Optional<ImagenSubida> una(UUID anuncianteId, UUID id, ContextoSesion ctx) {
        return transaccion.en(ctx, dsl -> anuncios.imagenes(dsl, anuncianteId, id, 1)).stream()
                .findFirst();
    }

    /** El mismo pedido de la misma persona da siempre el mismo identificador: el reintento encuentra lo ya hecho. */
    static UUID identificador(String que, UUID clave, ContextoSesion ctx) {
        return UUID.nameUUIDFromBytes((que + "|" + ctx.usuarioId() + "|" + clave).getBytes(StandardCharsets.UTF_8));
    }

    public record Subida(UUID anuncianteId, String titulo, String texto, ArchivoPorLeer archivo) {}

    public record Contenido(AlmacenDelSocio.Abierto abierto, String tipoMime) {
        public Contenido(byte[] datos, String tipoMime) {
            this(AlmacenDelSocio.Abierto.de(datos), tipoMime);
        }

        /** La imagen entera, para quien la mira por dentro. Se puede pedir una sola vez. */
        public byte[] datos() {
            return abierto.todo();
        }
    }

    /** 503: no se guardo nada y se puede reintentar con la misma clave. */
    static class AlmacenCaido extends ErrorDeNegocio {

        private static final long serialVersionUID = 1L;

        AlmacenCaido() {
            super(CodigoError.de(183, 7), "No pudimos usar el archivo de imagenes. Proba de nuevo en unos minutos.");
        }

        @Override
        public int estadoHttp() {
            return 503;
        }
    }
}
