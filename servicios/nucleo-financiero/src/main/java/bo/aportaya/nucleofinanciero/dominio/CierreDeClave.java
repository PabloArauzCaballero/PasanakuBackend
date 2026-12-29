package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Como termino lo que se pidio con una clave: se hizo, o no se hizo y ya no se va a hacer. No hay un tercero. */
public sealed interface CierreDeClave {

    /** Existio. En {@code estado} RECHAZADA o REVERSADA la plata volvio: «hecha» no quiere decir que salio. */
    record Hecha(UUID operacionId, String estado, Dinero monto, OffsetDateTime hechaEn) implements CierreDeClave {}

    /** No esta, y si el pedido llega despues se rechaza. */
    record Cerrada() implements CierreDeClave {}
}
