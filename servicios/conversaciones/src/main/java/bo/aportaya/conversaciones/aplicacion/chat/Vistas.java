package bo.aportaya.conversaciones.aplicacion.chat;

import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.conversaciones.dominio.chat.Silencio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Lo que el chat devuelve, ya decidido para quien pregunta (respuesta minima, regla 90.1.8): sin claves de objeto, sin
 * contacto, sin contenido en los mensajes borrados, retirados o purgados. La web solo los traduce al contrato.
 */
public final class Vistas {

    private Vistas() {}

    public record VistaAdjunto(
            UUID adjuntoId,
            String tipoDetectado,
            long bytes,
            Integer duracionMs,
            Integer ancho,
            Integer alto,
            String estado) {}

    public record VistaReaccion(String reaccion, int cantidad, boolean mia) {}

    public record VistaMensaje(
            UUID mensajeId,
            UUID conversacionId,
            long secuencia,
            long version,
            UUID idCliente,
            Lado lado,
            boolean esMio,
            String tipo,
            String texto,
            VistaAdjunto adjunto,
            BigDecimal latitud,
            BigDecimal longitud,
            String etiquetaUbicacion,
            String estado,
            Boolean entregado,
            Boolean visto,
            List<VistaReaccion> reacciones,
            OffsetDateTime enviadoEn,
            boolean repetido) {}

    public record VistaPreferencias(Silencio silencio, OffsetDateTime silenciadaHasta, boolean vistoDesactivado) {}

    public record VistaConversacion(
            UUID conversacionId,
            UUID socioId,
            String nombreSocio,
            String logoSocioUrl,
            String nombreCliente,
            UUID publicacionOrigenId,
            Lado miLado,
            String estado,
            boolean bloqueadaPorMi,
            boolean bloqueadaPorElOtroLado,
            VistaPreferencias silencio,
            UUID carpetaId,
            long ultimaSecuencia,
            long ultimaVersion,
            int noLeidos,
            VistaMensaje ultimoMensaje,
            OffsetDateTime ultimoMensajeEn,
            OffsetDateTime creadaEn,
            boolean creada) {}

    public record PaginaDeConversaciones(List<VistaConversacion> elementos, String proximoCursor) {}

    public record PaginaDeMensajes(List<VistaMensaje> elementos, boolean hayAnteriores, boolean hayPosteriores) {}

    public record VistaCarpeta(UUID carpetaId, String nombre, int orden, int noLeidas) {}

    public record VistaDenuncia(
            UUID denunciaId,
            UUID mensajeId,
            String motivo,
            String estado,
            OffsetDateTime creadaEn,
            OffsetDateTime resueltaEn) {}

    public record VistaDenunciaParaModerar(
            VistaDenuncia denuncia, String detalle, VistaMensaje mensaje, List<VistaMensaje> contexto) {}

    public record PaginaDeDenuncias(List<VistaDenunciaParaModerar> elementos, String proximoCursor) {}

    /** Los bytes de un adjunto; el tipo es el que se detecto al subirlo, no el que diga el almacen. */
    public record Contenido(java.io.InputStream datos, long bytes, String tipo) {}

    public record UrlDeAdjunto(String url, OffsetDateTime venceEn) {}
}
