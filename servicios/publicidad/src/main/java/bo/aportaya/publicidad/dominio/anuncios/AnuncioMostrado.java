package bo.aportaya.publicidad.dominio.anuncios;

import java.util.Optional;
import java.util.UUID;

/** Lo que ve la persona. El costo no esta: no es asunto suyo. */
public record AnuncioMostrado(
        UUID impresionId,
        String titulo,
        Optional<String> texto,
        String recurso,
        Optional<UUID> socioId,
        Optional<String> nombreDelSocio) {}
