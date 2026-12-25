package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.publicidad.dominio.ImagenDeLaTienda;
import bo.aportaya.publicidad.infraestructura.ImagenesDeLaTiendaRepositorio;
import bo.aportaya.publicidad.socios.aplicacion.TransaccionDeSocios;
import bo.aportaya.publicidad.socios.dominio.AlmacenDelSocio;
import bo.aportaya.publicidad.socios.dominio.TipoRealDeArchivo;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * CU-147 · los bytes de una imagen de la tienda. La lista de lo servible ({@link ImagenDeLaTienda#servible}) y el tipo
 * real se vuelven a mirar al leer: el almacen es el mismo de los documentos del expediente, y ninguno sale por aca.
 */
@Service
public class ImagenesDeLaTienda {

    public record Imagen(byte[] datos, String tipo) {}

    private final TransaccionDeSocios tx;
    private final ImagenesDeLaTiendaRepositorio imagenes;
    private final AlmacenDelSocio almacen;

    public ImagenesDeLaTienda(TransaccionDeSocios tx, ImagenesDeLaTiendaRepositorio imagenes, AlmacenDelSocio almacen) {
        this.tx = tx;
        this.imagenes = imagenes;
        this.almacen = almacen;
    }

    /** Sin sesion: solo lo APROBADO que una publicacion muestra. */
    public Optional<Imagen> publica(UUID piezaId) {
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        return tx.en(sistema, dsl -> imagenes.publicada(dsl, piezaId)).flatMap(this::leer);
    }

    /** Para quien modera (el permiso lo exige la ruta): en cualquier estado. */
    public Optional<Imagen> deModeracion(UUID piezaId, ContextoSesion ctx) {
        return tx.en(ctx, dsl -> imagenes.deModeracion(dsl, piezaId)).flatMap(this::leer);
    }

    public Optional<Imagen> leer(String objeto) {
        if (!ImagenDeLaTienda.servible(objeto)) {
            return Optional.empty();
        }
        byte[] datos = almacen.leer(objeto);
        return TipoRealDeArchivo.de(datos).filter(t -> t.startsWith("image/")).map(tipo -> new Imagen(datos, tipo));
    }
}
