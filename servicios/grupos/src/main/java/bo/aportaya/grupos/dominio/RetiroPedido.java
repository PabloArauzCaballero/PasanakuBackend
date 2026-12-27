package bo.aportaya.grupos.dominio;

import java.util.UUID;

/** CU-65 · un retiro que ya se pidio: lo que recibe el reintento con la misma clave. */
public record RetiroPedido(UUID solicitudId, String posicion) {}
