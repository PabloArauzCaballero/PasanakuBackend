package bo.aportaya.garantia.dominio;

import bo.aportaya.plataforma.dominio.CalendarioHabil;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * Hasta que apertura (o rechazo) ya termino el primer dia habil sin que conste el aviso: lo anterior a esta fecha se le
 * muestra a una persona, para que no espere semanas a alguien que no se entero. No cuenta el dia del hecho, como el plazo.
 */
public final class PrimerDiaSinAviso {

    private PrimerDiaSinAviso() {}

    /** Exclusiva: el comienzo, en La Paz, del dia que todavia no cumplio. */
    public static OffsetDateTime abiertosAntesDe(OffsetDateTime ahora, CalendarioHabil calendario) {
        var dia = ahora.atZoneSameInstant(Reloj.ZONA).toLocalDate();
        while (!PlazoDelExpediente.limite(dia.atStartOfDay(Reloj.ZONA).toOffsetDateTime(), 1, calendario)
                .isBefore(ahora)) {
            dia = dia.minusDays(1);
        }
        return dia.plusDays(1).atStartOfDay(Reloj.ZONA).toOffsetDateTime().withOffsetSameInstant(ZoneOffset.UTC);
    }
}
