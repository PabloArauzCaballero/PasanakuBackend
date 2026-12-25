package bo.aportaya.identidad;

import bo.aportaya.identidad.dominio.puertos.CupoDeCorreos;
import java.util.UUID;

/** DOBLE de {@link CupoDeCorreos}: siempre hay lugar. El contador real se prueba en {@code CupoDeCorreosRepositorioTest}. */
public final class CupoLibre implements CupoDeCorreos {

    @Override
    public Lugar paraIngresar(UUID usuarioId, String ip) {
        return Lugar.reservado(UUID.randomUUID());
    }

    @Override
    public Lugar paraConfirmarDinero(UUID usuarioId) {
        return Lugar.reservado(UUID.randomUUID());
    }

    @Override
    public Lugar paraInvitar(UUID usuarioId) {
        return Lugar.reservado(UUID.randomUUID());
    }

    @Override
    public Lugar paraInvitarDeSocio(UUID usuarioId, UUID negocioId) {
        return Lugar.reservado(UUID.randomUUID());
    }

    @Override
    public void devolver(UUID reserva, RuntimeException fallo) {
        // Nada que devolver.
    }
}
