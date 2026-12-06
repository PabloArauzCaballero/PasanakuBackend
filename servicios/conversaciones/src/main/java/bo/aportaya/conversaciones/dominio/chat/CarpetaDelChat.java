package bo.aportaya.conversaciones.dominio.chat;

import java.util.UUID;

/** Una carpeta de la bandeja del socio (CU-155), con las conversaciones no leidas para quien pregunta. */
public record CarpetaDelChat(UUID id, UUID socioId, String nombre, int orden, boolean activa, int noLeidas) {}
