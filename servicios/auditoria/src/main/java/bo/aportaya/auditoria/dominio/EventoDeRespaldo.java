package bo.aportaya.auditoria.dominio;

import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.time.Instant;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * A backup taken ({@code RESPALDO}) or a restore tested ({@code RESTAURACION_PROBADA}) as the signed payload
 * describes it. Both are facts: the restore does not rewrite the backup, it adds its own row with the same sha256.
 */
public record EventoDeRespaldo(
        String claveEvento,
        Instant emitidoEn,
        String tipo,
        String origen,
        String archivo,
        long tamanoBytes,
        String sha256,
        String resultado,
        Instant ocurridoEn,
        String registradoPor) {

    public static final Set<String> TIPOS = Set.of("RESPALDO", "RESTAURACION_PROBADA");
    public static final Set<String> RESULTADOS = Set.of("EXITOSO", "FALLIDO");
    private static final Pattern SHA256 = Pattern.compile("^[0-9a-f]{64}$");

    public EventoDeRespaldo {
        Textos.exigir("claveEvento", claveEvento, 120);
        Textos.exigir("origen", origen, 60);
        Textos.exigir("archivo", archivo, 200);
        Textos.exigir("registradoPor", registradoPor, 120);
        if (emitidoEn == null || ocurridoEn == null) {
            throw new ErrorDeDominio("Faltan emitidoEn u ocurridoEn");
        }
        if (!TIPOS.contains(tipo)) {
            throw new ErrorDeDominio("tipo fuera de " + TIPOS);
        }
        if (!RESULTADOS.contains(resultado)) {
            throw new ErrorDeDominio("resultado fuera de " + RESULTADOS);
        }
        if (tamanoBytes < 0) {
            throw new ErrorDeDominio("tamanoBytes no puede ser negativo");
        }
        if (sha256 == null || !SHA256.matcher(sha256).matches()) {
            throw new ErrorDeDominio("sha256 no es un hash SHA-256 en hexadecimal");
        }
    }
}
