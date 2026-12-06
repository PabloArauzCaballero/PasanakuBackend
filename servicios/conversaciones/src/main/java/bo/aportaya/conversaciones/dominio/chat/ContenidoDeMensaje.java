package bo.aportaya.conversaciones.dominio.chat;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;

/**
 * R-CHT-02 en la aplicacion: el contenido coincide con el tipo, antes de tocar la base (que lo vuelve a exigir con
 * {@code ck_mensaje_chat_contenido}). Lo incoherente es AP-CU152-02, nunca un 500.
 *
 * <p>Latitud y longitud son decimales exactos de hasta 5 decimales (C10), nunca {@code double}.
 */
public record ContenidoDeMensaje(
        String tipo, String texto, UUID adjuntoId, BigDecimal latitud, BigDecimal longitud, String etiqueta) {

    private static final Set<String> CON_ADJUNTO = Set.of("IMAGEN", "INSTANTANEA", "AUDIO");
    private static final int ESCALA = 5;
    private static final int TEXTO_MAX = 4000;
    private static final int PIE_MAX = 1000;
    private static final int ETIQUETA_MAX = 200;
    private static final int GRADOS_DE_LATITUD = 90;
    private static final int GRADOS_DE_LONGITUD = 180;
    private static final BigDecimal LATITUD_TOPE = BigDecimal.valueOf(GRADOS_DE_LATITUD);
    private static final BigDecimal LONGITUD_TOPE = BigDecimal.valueOf(GRADOS_DE_LONGITUD);

    /** Valida y normaliza (texto sin espacios en los bordes; etiqueta solo con ubicacion). */
    public static ContenidoDeMensaje validar(
            String tipo, String texto, UUID adjuntoId, BigDecimal latitud, BigDecimal longitud, String etiqueta) {
        if (tipo == null) {
            throw ErroresDelChat.contenidoIncoherente("falta el tipo");
        }
        String limpio = texto == null ? null : texto.strip();
        boolean hayTexto = limpio != null && !limpio.isEmpty();
        boolean hayUbicacion = latitud != null || longitud != null || etiqueta != null;
        switch (tipo) {
            case "TEXTO" -> {
                if (!hayTexto || adjuntoId != null || hayUbicacion) {
                    throw ErroresDelChat.contenidoIncoherente("un texto lleva solo texto");
                }
                if (limpio.length() > TEXTO_MAX) {
                    throw ErroresDelChat.contenidoIncoherente("el texto es demasiado largo");
                }
                return new ContenidoDeMensaje(tipo, limpio, null, null, null, null);
            }
            case "IMAGEN", "INSTANTANEA", "AUDIO" -> {
                if (adjuntoId == null || hayUbicacion) {
                    throw ErroresDelChat.contenidoIncoherente("una foto o un audio lleva su adjunto");
                }
                if (hayTexto && limpio.length() > PIE_MAX) {
                    throw ErroresDelChat.contenidoIncoherente("el pie es demasiado largo");
                }
                return new ContenidoDeMensaje(tipo, hayTexto ? limpio : null, adjuntoId, null, null, null);
            }
            case "UBICACION" -> {
                if (latitud == null || longitud == null || hayTexto || adjuntoId != null) {
                    throw ErroresDelChat.contenidoIncoherente("una ubicacion lleva latitud y longitud");
                }
                exigirCoordenada(latitud, LATITUD_TOPE);
                exigirCoordenada(longitud, LONGITUD_TOPE);
                if (etiqueta != null && etiqueta.length() > ETIQUETA_MAX) {
                    throw ErroresDelChat.contenidoIncoherente("la etiqueta es demasiado larga");
                }
                String e = etiqueta == null || etiqueta.isBlank() ? null : etiqueta.strip();
                return new ContenidoDeMensaje(tipo, null, null, latitud.setScale(ESCALA), longitud.setScale(ESCALA), e);
            }
            default -> throw ErroresDelChat.contenidoIncoherente("ese tipo no se envia");
        }
    }

    /** Una coordenada del contrato (cadena) a decimal exacto; ilegible es AP-CU152-02. */
    public static BigDecimal coordenada(String valor) {
        if (valor == null) {
            return null;
        }
        try {
            return new BigDecimal(valor);
        } catch (NumberFormatException e) {
            throw ErroresDelChat.contenidoIncoherente("la coordenada no es un numero");
        }
    }

    public boolean conAdjunto() {
        return CON_ADJUNTO.contains(tipo);
    }

    private static void exigirCoordenada(BigDecimal valor, BigDecimal tope) {
        if (valor.scale() > ESCALA || valor.abs().compareTo(tope) > 0) {
            throw ErroresDelChat.contenidoIncoherente("la ubicacion esta fuera de rango");
        }
    }
}
