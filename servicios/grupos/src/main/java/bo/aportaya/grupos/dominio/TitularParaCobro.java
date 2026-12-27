package bo.aportaya.grupos.dominio;

import java.util.UUID;

/** De quien es HOY una participacion y si un periodo de su grupo admite el pago; el grupo y el numero son para el aviso. */
public record TitularParaCobro(UUID usuarioId, boolean periodoAbierto, String grupoNombre, int periodoNumero) {}
