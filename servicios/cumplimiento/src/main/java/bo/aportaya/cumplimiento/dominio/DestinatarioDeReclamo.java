package bo.aportaya.cumplimiento.dominio;

import java.util.UUID;

/** A quien avisar de una novedad de un reclamo: la persona y el codigo con que lo ve. Nada mas. */
public record DestinatarioDeReclamo(UUID usuarioId, String codigo) {}
