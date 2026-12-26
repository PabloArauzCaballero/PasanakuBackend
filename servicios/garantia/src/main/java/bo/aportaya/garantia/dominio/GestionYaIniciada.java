package bo.aportaya.garantia.dominio;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Un reemplazo o una disolucion que ya se inicio: que es, en que quedo y desde cuando. Sin personas ni importes. */
public record GestionYaIniciada(UUID id, String estado, OffsetDateTime fecha) {}
