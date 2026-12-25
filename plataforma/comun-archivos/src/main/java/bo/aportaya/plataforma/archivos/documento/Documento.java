package bo.aportaya.plataforma.archivos.documento;

import java.util.List;
import java.util.Objects;

/**
 * Lo que tiene un archivo descargable, sin saber en que formato sale: un bloque de datos arriba, una tabla y sus totales.
 *
 * <p>Las filas no viven aca: pueden ser miles y llegan de a una por {@link Filas}. Que filas son, quien las puede ver y
 * que va enmascarado lo decide el servicio dueño ANTES de armar esto; aca solo se escribe.
 */
public record Documento(String titulo, List<Dato> datos, List<Columna> columnas, List<Dato> totales) {

    public Documento {
        if (titulo == null || titulo.isBlank()) {
            throw new IllegalArgumentException("El documento necesita un titulo.");
        }
        datos = List.copyOf(datos);
        columnas = List.copyOf(columnas);
        totales = List.copyOf(totales);
        if (columnas.isEmpty()) {
            throw new IllegalArgumentException("El documento necesita al menos una columna.");
        }
    }

    /** Un renglon «etiqueta: valor», como el periodo o un total con su moneda. */
    public record Dato(String etiqueta, String valor) {
        public Dato {
            Objects.requireNonNull(etiqueta, "etiqueta");
            Objects.requireNonNull(valor, "valor");
        }
    }

    public record Columna(String titulo, Tipo tipo) {
        public Columna {
            Objects.requireNonNull(titulo, "titulo");
            Objects.requireNonNull(tipo, "tipo");
        }
    }

    public enum Tipo {
        /** Puede traer lo que alguien escribio: es lo unico que hay que neutralizar en una planilla. */
        TEXTO,
        /** Un decimal exacto como cadena («-1250.00»), nunca un {@code double} (regla 91.1.1). Vacio si no hay. */
        NUMERO
    }
}
