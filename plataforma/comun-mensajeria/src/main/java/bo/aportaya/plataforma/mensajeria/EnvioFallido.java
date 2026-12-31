package bo.aportaya.plataforma.mensajeria;

import java.time.OffsetDateTime;
import java.util.UUID;

/** CU-191 · Un envio que todavia no salio, sin el contenido del evento ni el texto del error. */
public record EnvioFallido(UUID eventoId, String tipo, OffsetDateTime ocurridoEn, int intentos, String motivo) {}
