package bo.aportaya.nucleofinanciero.dominio;

import java.util.UUID;

/**
 * De quien es una billetera: una persona, un negocio, un grupo, o nadie (plataforma). {@code visible = false} es que la sesion no
 * la puede ver: no se toma por ajena.
 */
public record TitularDeBilletera(boolean visible, UUID usuarioId, UUID socioId, UUID grupoId) {}
