package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.SolicitudReversoRepositorio.Solicitud;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * B-47 · el contra-asiento del reverso de CU-14, en la misma transaccion de base que el espejo de la billetera.
 *
 * <p>Si la transaccion original tiene asiento en el mayor, su contra-asiento lo escribe CU-24 ({@code reversar}:
 * inverso exacto, {@code REVERSADO}, enlazado por {@code asiento_reversa_id}). Una transaccion sin asiento no lo tiene
 * y su reverso tampoco: no se inventa uno. La glosa no copia el motivo (texto libre del operador): nombra la
 * solicitud, que es lo trazable.
 *
 * <p>R7-15: si el asiento ya tiene contra-asiento (alguien lo reverso por otro camino), se ADOPTA ese: el mayor ya esta
 * corregido y un segundo inverso lo rechazaria R-AUD-15. Si dos caminos compiten a la vez, el que pierde choca con
 * R-AUD-15, todo se revierte y el reintento cae aca. R-BIL-33 impide que dos espejos compartan el contra.
 */
@Component
public class ContraAsientoDelReverso {

    private final ReversoRepositorio reversos;
    private final CU24RegistrarAsiento mayor;
    private final AsientoRepositorio asientos;

    public ContraAsientoDelReverso(
            ReversoRepositorio reversos, CU24RegistrarAsiento mayor, AsientoRepositorio asientos) {
        this.reversos = reversos;
        this.mayor = mayor;
        this.asientos = asientos;
    }

    /** El contra-asiento que el espejo tiene que enlazar, o vacio si el original no tenia asiento. */
    Optional<UUID> resolver(
            DSLContext dsl, ReversoRepositorio.Original original, Solicitud solicitud, ContextoSesion ctx) {
        return original.asientoId()
                .or(() -> asientos.asientoAgregado(dsl, original.id()))
                .map(asiento -> reversos.contraAsientoDe(dsl, asiento)
                        .map(previo -> adoptable(dsl, asiento, previo))
                        .orElseGet(() -> mayor.reversar(
                                        dsl,
                                        asiento,
                                        "CU-14 " + solicitud.tipo() + ", solicitud " + solicitud.id(),
                                        ctx)
                                .asientoId()));
    }

    /**
     * R7-18 · un contra-asiento previo se adopta solo si es el inverso EXACTO del original: cada linea, en la misma
     * cuenta y moneda, con debe y haber intercambiados (como AP-CU24-05 en el consumo de asientos). Si no lo es (p. ej.
     * 1.00 sobre 300.00, escrito por fuera), adoptarlo dejaria el mayor y la billetera diciendo cosas distintas: se
     * rechaza con AP-CU14-06, no se escribe nada y la solicitud sigue pendiente hasta que contabilidad corrija el mayor.
     */
    private UUID adoptable(DSLContext dsl, UUID asientoOriginal, UUID contraPrevio) {
        List<String> inverso = reversos.lineasDe(dsl, asientoOriginal).stream()
                .map(l -> {
                    String[] p = l.split("\\|");
                    return p[0] + "|" + p[2] + "|" + p[1] + "|" + p[3];
                })
                .sorted()
                .toList();
        if (!inverso.equals(reversos.lineasDe(dsl, contraPrevio))) {
            throw new ErrorDeNegocio(
                    CodigoError.de(14, 6),
                    "El asiento ya tiene un contra-asiento que no es su inverso exacto: el mayor se corrige antes de"
                            + " reversar.",
                    Map.of("asientoId", asientoOriginal.toString(), "contraAsientoId", contraPrevio.toString()));
        }
        return contraPrevio;
    }
}
