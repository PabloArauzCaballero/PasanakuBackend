package bo.aportaya.publicidad.socios.dominio;

import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;

/**
 * Un paquete de productos: que puede vender y usar un negocio (E7, CU-175). Un tope nulo es «sin tope». No lleva precio:
 * es una decision de negocio pendiente y no se inventa (regla 97.5.4).
 *
 * @param categorias codigos admitidos; vacio con {@code todasLasCategorias}
 */
public record PaqueteDeSocio(
        UUID id,
        String codigo,
        String nombre,
        String descripcion,
        Integer maxProductos,
        Integer maxSucursales,
        Integer maxUsuarios,
        boolean incluyeChat,
        boolean incluyePublicidad,
        boolean incluyeImportacion,
        boolean todasLasCategorias,
        Set<String> categorias,
        String estado,
        int version,
        int negocios) {

    public enum Tope {
        PRODUCTOS,
        SUCURSALES,
        USUARIOS
    }

    public enum Capacidad {
        CHAT,
        PUBLICIDAD,
        IMPORTACION
    }

    public Integer tope(Tope tope) {
        return switch (tope) {
            case PRODUCTOS -> maxProductos;
            case SUCURSALES -> maxSucursales;
            case USUARIOS -> maxUsuarios;
        };
    }

    /** Si con {@code actuales} ya cargados todavia entra uno mas. */
    public boolean admiteOtro(Tope tope, int actuales) {
        Integer maximo = tope(tope);
        return maximo == null || actuales < maximo;
    }

    public boolean incluye(Capacidad capacidad) {
        return switch (capacidad) {
            case CHAT -> incluyeChat;
            case PUBLICIDAD -> incluyePublicidad;
            case IMPORTACION -> incluyeImportacion;
        };
    }

    public boolean admiteCategoria(String codigo) {
        return todasLasCategorias || categorias.contains(codigo);
    }

    /** El paquete vigente de un negocio, desde cuando y cuanto lleva usado. */
    public record Vigente(PaqueteDeSocio paquete, OffsetDateTime desde, int productos, int usuarios) {}

    /** Una categoria de la tienda que se puede incluir. */
    public record Categoria(String codigo, String nombre) {}
}
