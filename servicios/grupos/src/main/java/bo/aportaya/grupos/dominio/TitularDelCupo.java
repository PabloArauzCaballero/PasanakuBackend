package bo.aportaya.grupos.dominio;

import java.util.UUID;

/** De quien es un participante, en que grupo, y si hoy lo integra al dia (lo pregunta garantia, CU-25 y CU-66). */
public record TitularDelCupo(UUID usuarioId, UUID grupoId, boolean vigente) {}
