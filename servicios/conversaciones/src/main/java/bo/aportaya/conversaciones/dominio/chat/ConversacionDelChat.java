package bo.aportaya.conversaciones.dominio.chat;

import bo.aportaya.conversaciones.dominio.Lado;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Una conversacion tal como esta en la base (modelo 17). Inmutable: los cambios se escriben con la precondicion en el
 * UPDATE (regla 96.3.2) y se vuelve a leer.
 */
public record ConversacionDelChat(
        UUID id,
        UUID clienteId,
        UUID socioId,
        UUID publicacionOrigenId,
        String nombreSocio,
        String estado,
        UUID carpetaId,
        OffsetDateTime bloqueadaPorClienteEn,
        OffsetDateTime bloqueadaPorSocioEn,
        long ultimaSecuencia,
        long ultimaVersion,
        OffsetDateTime ultimoMensajeEn,
        OffsetDateTime creadaEn) {

    public boolean bloqueada() {
        return bloqueadaPorClienteEn != null || bloqueadaPorSocioEn != null;
    }

    public boolean bloqueadaPor(Lado lado) {
        return (lado == Lado.CLIENTE ? bloqueadaPorClienteEn : bloqueadaPorSocioEn) != null;
    }

    public Optional<UUID> publicacionOrigen() {
        return Optional.ofNullable(publicacionOrigenId);
    }
}
