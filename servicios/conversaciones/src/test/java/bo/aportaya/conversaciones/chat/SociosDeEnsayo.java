package bo.aportaya.conversaciones.chat;

import bo.aportaya.conversaciones.dominio.puertos.DependenciaNoDisponible;
import bo.aportaya.conversaciones.dominio.puertos.SociosDelMarketplace;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * DOBLE DECLARADO de {@link SociosDelMarketplace} (publicidad 1.3.0, regla 65) para las pruebas de caso de uso. Tres
 * niveles: correcto (socio ACTIVO con nombre y logo; producto suyo), limite (logo nulo; producto de otro socio) e
 * invalido (socio inexistente = vacio; publicidad caida = {@link DependenciaNoDisponible}). El adaptador HTTP real se
 * prueba aparte contra un servidor HTTP local ({@code SociosDelMarketplacePorHttpTest}). Datos SINTETICOS.
 */
final class SociosDeEnsayo implements SociosDelMarketplace {

    private final Map<UUID, SocioVisible> socios = new HashMap<>();
    private final Map<UUID, UUID> productos = new HashMap<>();
    private final Set<UUID> caidos = new HashSet<>();
    final AtomicInteger llamadas = new AtomicInteger();
    boolean caido;

    UUID socio(String nombre, String logo) {
        UUID id = UUID.randomUUID();
        socios.put(id, new SocioVisible(id, nombre, logo));
        return id;
    }

    UUID producto(UUID socio) {
        UUID id = UUID.randomUUID();
        productos.put(id, socio);
        return id;
    }

    void caer() {
        caido = true;
    }

    @Override
    public Optional<SocioVisible> socioActivo(UUID socioId) {
        llamadas.incrementAndGet();
        if (caido || caidos.contains(socioId)) {
            throw new DependenciaNoDisponible("publicidad", null);
        }
        return Optional.ofNullable(socios.get(socioId));
    }

    @Override
    public boolean publicacionDelSocio(UUID publicacionId, UUID socioId) {
        llamadas.incrementAndGet();
        if (caido) {
            throw new DependenciaNoDisponible("publicidad", null);
        }
        return socioId.equals(productos.get(publicacionId));
    }
}
