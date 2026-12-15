package bo.aportaya.auditoria.dominio;

import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * A finished deployment as the signed payload describes it, validated against the table's domain before anything is
 * written. The database checks the same values ({@code ck_despliegue_registrado_*}); validating here turns a bad
 * payload into a 400 instead of a constraint violation.
 */
public record EventoDeDespliegue(
        String claveEvento,
        Instant emitidoEn,
        String servicio,
        Optional<String> sha,
        String entorno,
        Optional<Instant> iniciadoEn,
        Instant terminadoEn,
        String resultado,
        String desplegadoPor,
        String origen) {

    public static final Set<String> RESULTADOS = Set.of("EXITOSO", "FALLIDO", "CANCELADO");
    public static final Set<String> ORIGENES = Set.of("AUTODESPLIEGUE", "COOLIFY", "MANUAL");
    private static final Pattern SHA = Pattern.compile("^[0-9a-f]{7,40}$");

    public EventoDeDespliegue {
        Textos.exigir("claveEvento", claveEvento, 120);
        Textos.exigir("servicio", servicio, 60);
        Textos.exigir("entorno", entorno, 20);
        Textos.exigir("desplegadoPor", desplegadoPor, 120);
        if (emitidoEn == null || terminadoEn == null) {
            throw new ErrorDeDominio("Faltan emitidoEn o terminadoEn");
        }
        if (!RESULTADOS.contains(resultado)) {
            throw new ErrorDeDominio("resultado fuera de " + RESULTADOS);
        }
        if (!ORIGENES.contains(origen)) {
            throw new ErrorDeDominio("origen fuera de " + ORIGENES);
        }
        sha.filter(s -> !SHA.matcher(s).matches()).ifPresent(s -> {
            throw new ErrorDeDominio("sha no es un hash de git en hexadecimal");
        });
        iniciadoEn.filter(i -> i.isAfter(terminadoEn)).ifPresent(i -> {
            throw new ErrorDeDominio("iniciadoEn es posterior a terminadoEn");
        });
    }
}
