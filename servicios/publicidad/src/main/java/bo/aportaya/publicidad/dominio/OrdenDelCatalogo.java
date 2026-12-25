package bo.aportaya.publicidad.dominio;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.Arrays;

/**
 * CU-140 · el orden del catalogo como LISTA BLANCA (regla 96.6.3): lo que pide la persona se compara contra estos
 * cinco nombres y nunca se interpola en la consulta. Cada orden declara cuantas claves lleva su cursor; el desempate
 * por {@code id} va siempre al final (regla 96.6.2), asi dos ofertas con el mismo precio no se repiten ni se pierden
 * entre paginas.
 */
public enum OrdenDelCatalogo {
    /** {@code vigente_desde DESC, id DESC}: el de 1.1.0. */
    RECIENTES(2),
    /** {@code precio ASC, id ASC}. */
    PRECIO_ASC(2),
    /** {@code precio DESC, id DESC}. */
    PRECIO_DESC(2),
    /** {@code promedio DESC, cantidad DESC, id DESC}; las ofertas sin resenas van al final. */
    MEJOR_CALIFICADOS(3),
    /** {@code metros ASC, id ASC} hasta la sucursal activa mas cercana (4.0.0); exige ubicacion. */
    CERCANIA(2);

    /** AP-CU140-01 · ORDEN_NO_ADMITIDO. */
    public static final CodigoError NO_ADMITIDO = CodigoError.de(140, 1);

    private final int claves;

    OrdenDelCatalogo(int claves) {
        this.claves = claves;
    }

    /** Cuantas claves lleva el cursor de este orden (la ultima es siempre el id). */
    public int claves() {
        return claves;
    }

    /**
     * El orden pedido, o {@link #RECIENTES} si no se pidio ninguno. Cualquier otro texto —en minusculas, con
     * espacios, {@code PRECIO} a secas, una inyeccion— es AP-CU140-01, antes de tocar la base.
     */
    public static OrdenDelCatalogo de(String pedido) {
        if (pedido == null) {
            return RECIENTES;
        }
        return Arrays.stream(values())
                .filter(o -> o.name().equals(pedido))
                .findFirst()
                .orElseThrow(() -> new ErrorDeNegocio(
                        NO_ADMITIDO,
                        "Ese orden no existe. Usa RECIENTES, PRECIO_ASC, PRECIO_DESC, MEJOR_CALIFICADOS o CERCANIA."));
    }
}
