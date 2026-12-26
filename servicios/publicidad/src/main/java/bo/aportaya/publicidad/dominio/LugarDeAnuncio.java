package bo.aportaya.publicidad.dominio;

import java.util.Arrays;
import java.util.Optional;

/**
 * Los lugares donde la app muestra un anuncio (ADR-087). Lista cerrada: pagar, retirar, confirmar y la billetera NO son
 * lugares de anuncio, aunque el catalogo {@code espacio_publicitario} tenga un banner de billetera. El aviso al telefono
 * tampoco entra: es otra herramienta (ADR-086).
 */
public enum LugarDeAnuncio {
    INICIO("BANNER_INICIO", "Pantalla de inicio", "Una tarjeta debajo del resumen, al abrir la app."),
    GRUPOS("LISTADO_GRUPOS_DESTACADO", "Lista de grupos", "Una tarjeta entre los grupos para sumarse.");

    private final String tipoDeEspacio;
    private final String nombre;
    private final String descripcion;

    LugarDeAnuncio(String tipoDeEspacio, String nombre, String descripcion) {
        this.tipoDeEspacio = tipoDeEspacio;
        this.nombre = nombre;
        this.descripcion = descripcion;
    }

    public String tipoDeEspacio() {
        return tipoDeEspacio;
    }

    public String nombre() {
        return nombre;
    }

    public String descripcion() {
        return descripcion;
    }

    public static Optional<LugarDeAnuncio> de(String codigo) {
        return Arrays.stream(values()).filter(l -> l.name().equals(codigo)).findFirst();
    }

    public static Optional<LugarDeAnuncio> delTipo(String tipoDeEspacio) {
        return Arrays.stream(values())
                .filter(l -> l.tipoDeEspacio.equals(tipoDeEspacio))
                .findFirst();
    }
}
