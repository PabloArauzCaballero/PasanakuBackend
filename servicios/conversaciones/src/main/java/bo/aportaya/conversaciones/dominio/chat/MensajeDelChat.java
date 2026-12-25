package bo.aportaya.conversaciones.dominio.chat;

import bo.aportaya.conversaciones.dominio.Lado;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Un mensaje tal como esta en la base, con la version de su evento MENSAJE_NUEVO. El contenido (texto, ubicacion) es
 * dato de personas: viaja solo hacia los participantes y nunca a un log (regla 90.2.1).
 */
public record MensajeDelChat(
        UUID id,
        UUID conversacionId,
        long secuencia,
        long version,
        UUID autorId,
        Lado lado,
        UUID idCliente,
        String tipo,
        String texto,
        BigDecimal latitud,
        BigDecimal longitud,
        String etiquetaUbicacion,
        String estadoModeracion,
        OffsetDateTime borradoParaTodosEn,
        OffsetDateTime contenidoPurgadoEn,
        OffsetDateTime enviadoEn) {

    /** El estado que ve la persona: fuera de VISIBLE y EN_REVISION el mensaje viaja sin contenido. */
    public String estadoVisible() {
        if (contenidoPurgadoEn != null) {
            return "PURGADO";
        }
        if (borradoParaTodosEn != null) {
            return "BORRADO_PARA_TODOS";
        }
        return estadoModeracion;
    }

    public boolean conContenido() {
        String estado = estadoVisible();
        return "VISIBLE".equals(estado) || "EN_REVISION".equals(estado);
    }

    /** CU-154 2a: no se reacciona a un borrado, retirado, purgado ni de sistema. */
    public boolean reaccionable() {
        return conContenido() && !"SISTEMA".equals(tipo);
    }
}
