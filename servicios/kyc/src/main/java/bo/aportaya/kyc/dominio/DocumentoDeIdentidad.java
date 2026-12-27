package bo.aportaya.kyc.dominio;

import bo.aportaya.plataforma.dominio.DocumentoNormalizado;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.HuellasDeDocumento;
import bo.aportaya.plataforma.dominio.HuellasDeDocumento.Huella;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.Objects;

/**
 * El documento del titular: **cifrado para guardarlo, hasheado para buscarlo**.
 *
 * <p>H4.S3.M4: copia de la de identidad (identidad conserva la suya para el alta). kyc la usa para
 * {@code iniciarVerificacion} y para el cotejo de titularidad; la pimienta es la MISMA, porque los hashes ya
 * guardados se calcularon con ella.
 *
 * <p>El numero nunca viaja ni se guarda en claro. El hash con pimienta permite
 * responder «¿este documento ya esta registrado?» sin poder reconstruirlo, que es
 * exactamente lo que hace falta para detectar duplicados sin crear un padron de
 * documentos legible por quien acceda a la base.
 */
public record DocumentoDeIdentidad(
        Tipo tipo,
        String hashNumero,
        String paisEmision,
        String lugarExpedicion,
        LocalDate fechaExpiracion,
        Huella huella) {

    /** Las nueve extensiones del carnet boliviano: el departamento que lo emitio. */
    public static final java.util.Set<String> EXTENSIONES =
            java.util.Set.of("LP", "SC", "CB", "OR", "PT", "TJ", "CH", "BE", "PD");

    public DocumentoDeIdentidad {
        Objects.requireNonNull(tipo, "tipo");
        Objects.requireNonNull(paisEmision, "pais de emision");
        if (hashNumero == null || hashNumero.length() != 64) {
            throw new ErrorDeDominio("El hash del documento tiene 64 caracteres o no es un hash");
        }
        // El numero de CI se repite entre departamentos: sin la extension, dos
        // personas distintas comparten documento y la segunda no puede abrir cuenta.
        if (tipo == Tipo.CI && lugarExpedicion == null) {
            throw new ErrorDeDominio("Un carnet boliviano necesita su lugar de expedicion");
        }
        if (lugarExpedicion != null && !EXTENSIONES.contains(lugarExpedicion)) {
            throw new ErrorDeDominio("Ese lugar de expedicion no es un departamento de Bolivia");
        }
        // Un pasaporte ya es unico por numero; una extension ahi solo confunde.
        if (tipo != Tipo.CI && lugarExpedicion != null) {
            throw new ErrorDeDominio("Solo el carnet de identidad lleva lugar de expedicion");
        }
    }

    /** Sin huella: no se pudo calcular, y el documento queda sin comparar en el cribado (condicion 125). */
    public DocumentoDeIdentidad(
            Tipo tipo, String hashNumero, String paisEmision, String lugarExpedicion, LocalDate fechaExpiracion) {
        this(tipo, hashNumero, paisEmision, lugarExpedicion, fechaExpiracion, null);
    }

    /** El mismo documento con la huella de su numero, que solo se conoce al recibirlo. */
    public DocumentoDeIdentidad conHuella(HuellasDeDocumento huellas, String numero) {
        return new DocumentoDeIdentidad(
                tipo,
                hashNumero,
                paisEmision,
                lugarExpedicion,
                fechaExpiracion,
                huellas.de(DocumentoNormalizado.de(numero, lugarExpedicion, null))
                        .orElse(null));
    }

    /** Sin fecha de vencimiento: los usos anteriores a que el alta la pidiera. */
    public DocumentoDeIdentidad(Tipo tipo, String hashNumero, String paisEmision, String lugarExpedicion) {
        this(tipo, hashNumero, paisEmision, lugarExpedicion, null);
    }

    public static DocumentoDeIdentidad de(
            Tipo tipo, String numero, String pimienta, String paisEmision, String lugarExpedicion) {
        return de(tipo, numero, pimienta, paisEmision, lugarExpedicion, null);
    }

    public static DocumentoDeIdentidad de(
            Tipo tipo,
            String numero,
            String pimienta,
            String paisEmision,
            String lugarExpedicion,
            LocalDate fechaExpiracion) {
        return new DocumentoDeIdentidad(
                tipo, hashear(numero + pimienta), paisEmision, lugarExpedicion, fechaExpiracion);
    }

    /**
     * Vencido el dia DESPUES de su fecha de vencimiento: el ultimo dia todavia vale. Sin
     * fecha no se puede afirmar que este vencido (el alta lo valida aparte).
     */
    public boolean vencidoAl(LocalDate hoy) {
        return fechaExpiracion != null && fechaExpiracion.isBefore(hoy);
    }

    /** El hash del numero, sin construir el documento: lo usa el cotejo de titularidad. */
    public static String hashDeNumero(String numero, String pimienta) {
        return hashear(numero + pimienta);
    }

    private static String hashear(String texto) {
        try {
            byte[] digestion = MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8));
            StringBuilder hexadecimal = new StringBuilder(digestion.length * 2);
            for (byte b : digestion) {
                hexadecimal.append("%02x".formatted(b));
            }
            return hexadecimal.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 tiene que existir en cualquier JVM", e);
        }
    }

    /** Los del modelo. `CEX` del caso de uso es `CARNET_EXTRANJERIA` en el `.puml`. */
    public enum Tipo {
        CI,
        CARNET_EXTRANJERIA,
        PASAPORTE
    }
}
