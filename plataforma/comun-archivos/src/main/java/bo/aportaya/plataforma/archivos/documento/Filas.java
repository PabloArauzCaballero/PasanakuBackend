package bo.aportaya.plataforma.archivos.documento;

import java.util.List;
import java.util.function.Consumer;

/**
 * Las filas, de a una: quien las tiene las empuja y el escritor las manda al archivo sin juntarlas en memoria. Una celda
 * por columna, en el mismo orden.
 */
@FunctionalInterface
public interface Filas {

    void recorrer(Consumer<List<String>> escribir);
}
