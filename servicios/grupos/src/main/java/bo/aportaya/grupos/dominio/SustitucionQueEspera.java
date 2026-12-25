package bo.aportaya.grupos.dominio;

import java.util.UUID;

/** Un pedido de cambiar al administrador que espera a la segunda persona, con lo que hace falta para decidirlo. */
public record SustitucionQueEspera(
        PedidoDeSustitucion pedido, String grupoNombre, UUID salienteUsuarioId, UUID entranteUsuarioId) {}
