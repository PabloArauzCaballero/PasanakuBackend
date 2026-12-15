package bo.aportaya.auditoria.dominio;

import java.util.UUID;

/** The row a signed platform record ended up pointing to, and whether it was already there (idempotent retry). */
public record RegistroDeOperacion(UUID id, boolean duplicado) {}
