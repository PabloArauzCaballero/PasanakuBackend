package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.dominio.LugarDeAnuncio;
import bo.aportaya.publicidad.dominio.anuncios.AnuncioMostrado;
import bo.aportaya.publicidad.infraestructura.AnunciosRepositorio;
import bo.aportaya.publicidad.socios.aplicacion.TransaccionDeSocios;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-113 visto desde la app: la persona es la de la sesion, los lugares son los de la lista cerrada y el costo no sale de
 * aca. Elegir, cobrar y contar lo hace {@link CU113EntregarAnuncio}: no hay dos motores.
 */
@Service
public class MostrarAnuncioEnLaApp {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000a19");

    private final Datos datos;
    private final TransaccionDeSocios transaccion;
    private final AnunciosRepositorio anuncios;
    private final CU113EntregarAnuncio entrega;
    private final ImagenesDeAnuncio imagenes;
    private final Reloj reloj;

    public MostrarAnuncioEnLaApp(
            Datos datos,
            TransaccionDeSocios transaccion,
            AnunciosRepositorio anuncios,
            CU113EntregarAnuncio entrega,
            ImagenesDeAnuncio imagenes,
            Reloj reloj) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.anuncios = anuncios;
        this.entrega = entrega;
        this.imagenes = imagenes;
        this.reloj = reloj;
    }

    @Transactional
    public Optional<AnuncioMostrado> mostrar(LugarDeAnuncio lugar, String plataforma, UUID clave, ContextoSesion ctx) {
        var espacio = datos.conContexto(
                ctx, dsl -> anuncios.lugar(dsl, lugar, reloj.ahora().atOffset(ZoneOffset.UTC)));
        if (espacio.isEmpty()) {
            return Optional.empty();
        }
        // La clave lleva a la persona: con la de otro no se ve ni se cuenta la vista de otro.
        var salida = entrega.entregar(
                new CU113EntregarAnuncio.Entrada(
                        espacio.get().espacioId(),
                        ctx.usuarioId(),
                        "app|" + ctx.usuarioId() + "|" + clave,
                        plataforma,
                        true),
                ctx);
        return Optional.ofNullable(salida.impresionId()).flatMap(id -> suyo(id, ctx));
    }

    /** Un toque por vista: la clave sale de la vista, no del pedido, y un segundo toque no se cobra. */
    @Transactional
    public void tocar(UUID impresionId, ContextoSesion ctx) {
        var mostrado = exigirSuyo(impresionId, ctx);
        if (mostrado.socioId().isEmpty()) {
            throw new ErrorDeNegocio(CodigoError.de(113, 4), "Ese anuncio no abre nada: no se cuentan toques.");
        }
        entrega.registrarClic(impresionId, "app|" + impresionId, ctx);
    }

    /** La transaccion termina antes de pedir el archivo: es una llamada de red. */
    public ImagenesDeAnuncio.Contenido imagen(UUID impresionId, ContextoSesion ctx) {
        return imagenes.contenido(
                transaccion.en(ctx, dsl -> exigirSuyo(impresionId, ctx).recurso()));
    }

    private AnuncioMostrado exigirSuyo(UUID impresionId, ContextoSesion ctx) {
        return suyo(impresionId, ctx).orElseThrow(() -> new AnuncioNoEncontrado("Ese anuncio no existe."));
    }

    private Optional<AnuncioMostrado> suyo(UUID impresionId, ContextoSesion ctx) {
        return datos.conContexto(
                ContextoSesion.deSistema(PROCESO, ctx.traza()),
                dsl -> anuncios.mostrado(dsl, impresionId, ctx.usuarioId()));
    }
}
