package bo.aportaya.notificaciones.dominio.campanas;

import bo.aportaya.notificaciones.dominio.AvisoEnPantallaBloqueada;
import java.util.Optional;

/**
 * CU-180 · lo que dice una campana y la pantalla que abre. Puro.
 *
 * <p>El texto es el mismo para todos: no admite variables, asi que no puede llevar el dato de nadie. Los largos son los
 * que entran sin cortarse en la pantalla bloqueada de Android y iOS. El destino sale de la lista cerrada de los avisos:
 * una campana no abre una pantalla que mueve dinero ni un sitio externo.
 */
public record TextoDeCampana(String titulo, String cuerpo, String ruta) {

    public static final int LARGO_DEL_TITULO = 50;
    public static final int LARGO_DEL_CUERPO = 150;

    public TextoDeCampana {
        titulo = titulo == null ? "" : titulo.strip();
        cuerpo = cuerpo == null ? "" : cuerpo.strip();
    }

    /** El primer problema, en palabras para quien escribe; vacio si se puede usar. */
    public Optional<String> problema() {
        if (titulo.isEmpty() || titulo.length() > LARGO_DEL_TITULO) {
            return Optional.of("El titulo tiene que tener entre 1 y " + LARGO_DEL_TITULO + " caracteres.");
        }
        if (cuerpo.isEmpty() || cuerpo.length() > LARGO_DEL_CUERPO) {
            return Optional.of("El mensaje tiene que tener entre 1 y " + LARGO_DEL_CUERPO + " caracteres.");
        }
        if ((titulo + cuerpo).contains("{{")) {
            return Optional.of("Una campana dice lo mismo a todos: no lleva datos de cada persona.");
        }
        if ((titulo + cuerpo).chars().anyMatch(Character::isISOControl)) {
            return Optional.of("El texto no puede tener saltos de linea.");
        }
        if (!AvisoEnPantallaBloqueada.DESTINOS.contains(ruta)) {
            return Optional.of("Elegi que pantalla abre el aviso.");
        }
        return Optional.empty();
    }
}
