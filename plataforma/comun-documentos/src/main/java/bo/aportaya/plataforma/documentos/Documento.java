package bo.aportaya.plataforma.documentos;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Lo que tiene un archivo descargable, sin saber en que formato sale: un bloque de datos arriba, una tabla y sus totales.
 *
 * <p>Las filas no viven aca: pueden ser miles y llegan de a una por {@link Filas}. Que filas son, quien las puede ver y
 * que va enmascarado lo decide el servicio dueño ANTES de armar esto; aca solo se escribe.
 */
public record Documento(
        String titulo,
        List<Dato> datos,
        List<Columna> columnas,
        List<Dato> totales,
        Optional<Verificacion> verificacion) {

    public Documento(String titulo, List<Dato> datos, List<Columna> columnas, List<Dato> totales) {
        this(titulo, datos, columnas, totales, Optional.empty());
    }

    public Documento {
        if (titulo == null || titulo.isBlank()) {
            throw new IllegalArgumentException("El documento necesita un titulo.");
        }
        datos = List.copyOf(datos);
        columnas = List.copyOf(columnas);
        totales = List.copyOf(totales);
        Objects.requireNonNull(verificacion, "verificacion");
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

    /** @param peso cuanto ancho toma la columna respecto de las demas, donde el formato tiene ancho (PDF) */
    public record Columna(String titulo, Tipo tipo, int peso) {
        public Columna {
            Objects.requireNonNull(titulo, "titulo");
            Objects.requireNonNull(tipo, "tipo");
            if (peso < 1) {
                throw new IllegalArgumentException("El peso de una columna es al menos 1.");
            }
        }

        public Columna(String titulo, Tipo tipo) {
            this(titulo, tipo, tipo == Tipo.TEXTO ? 3 : 2);
        }
    }

    /**
     * El codigo con el que un tercero comprueba el documento. Lo genera el servicio dueño, y tambien el QR, que llega como
     * PNG ya hecho: nunca una imagen que haya subido alguien.
     */
    public record Verificacion(String codigo, byte[] qrPng) {
        public Verificacion {
            Objects.requireNonNull(codigo, "codigo");
            qrPng = qrPng.clone();
        }

        @Override
        public byte[] qrPng() {
            return qrPng.clone();
        }
    }

    public enum Tipo {
        /** Puede traer lo que alguien escribio: es lo unico que hay que neutralizar en una planilla. */
        TEXTO,
        /** Un decimal exacto como cadena («-1250.00»), nunca un {@code double} (regla 91.1.1). Vacio si no hay. */
        NUMERO
    }
}
