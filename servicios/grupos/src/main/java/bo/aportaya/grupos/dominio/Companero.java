package bo.aportaya.grupos.dominio;

import java.util.UUID;

/**
 * Un companero de grupo a quien se le quiere transferir (condicion 159), con lo que quien pregunta ya ve de el.
 *
 * @param grupo el que comparten; null si quien pregunta no lo ve.
 */
public record Companero(UUID usuarioId, String nombreEnElGrupo, String grupo) {}
