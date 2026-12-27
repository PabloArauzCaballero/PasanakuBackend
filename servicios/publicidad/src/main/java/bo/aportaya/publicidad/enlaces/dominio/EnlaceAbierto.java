package bo.aportaya.publicidad.enlaces.dominio;

import java.util.UUID;

/** Lo que hace falta para redirigir un enlace corto y contarlo. */
public record EnlaceAbierto(UUID id, String destino, String sinApp) {}
