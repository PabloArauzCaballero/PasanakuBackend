package bo.aportaya.grupos.dominio;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Una invitacion enviada y sin vencer, con lo justo para reconocerla y anularla. */
public record InvitacionVigente(
        UUID id,
        String telefono,
        String nombreSugerido,
        String canal,
        OffsetDateTime enviadaEn,
        OffsetDateTime expiraEn) {}
