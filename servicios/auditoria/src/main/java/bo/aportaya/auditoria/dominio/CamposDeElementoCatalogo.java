package bo.aportaya.auditoria.dominio;

/**
 * L12 · The editable fields of an operational catalog element. {@code codigo} only matters on creation: it is the
 * identifier other systems use, so it is never edited afterwards.
 */
public record CamposDeElementoCatalogo(
        String codigo, String nombre, String descripcion, int orden, boolean activo) {}
