package bo.aportaya.notificaciones;

import bo.aportaya.notificaciones.dominio.puertos.AportesParaAvisos;
import bo.aportaya.notificaciones.dominio.puertos.DuenoNoDisponible;
import bo.aportaya.notificaciones.dominio.puertos.EntregasParaAvisos;
import bo.aportaya.notificaciones.dominio.puertos.GruposParaAvisos;
import bo.aportaya.notificaciones.dominio.puertos.SaldoDelMayor;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * DOBLES declarados (regla 65) de los cuatro dueños que consulta notificaciones (D-16): cumplen el contrato de los
 * puertos y se configuran por prueba en correcto, límite o inválido ({@code caido} = el dueño no contesta). NO son los
 * servicios reales: los endpoints todavía no existen en los productores (PLAN · H12).
 */
final class DoblesDeLosDuenos {

    private DoblesDeLosDuenos() {}

    static final class Grupos implements GruposParaAvisos {
        final Map<UUID, Grupo> grupos = new HashMap<>();
        final List<UUID> consultados = new ArrayList<>();
        boolean caido;

        @Override
        public Optional<Grupo> grupo(UUID grupoId, UUID correlacion) {
            consultados.add(grupoId);
            if (caido) {
                throw new DuenoNoDisponible("grupos", "doble caido");
            }
            return Optional.ofNullable(grupos.get(grupoId));
        }
    }

    static final class Entregas implements EntregasParaAvisos {
        final Map<UUID, Entrega> entregas = new HashMap<>();
        boolean caido;

        @Override
        public Optional<Entrega> entrega(UUID entregaId, UUID correlacion) {
            if (caido) {
                throw new DuenoNoDisponible("entregas", "doble caido");
            }
            return Optional.ofNullable(entregas.get(entregaId));
        }
    }

    static final class Mayor implements SaldoDelMayor {
        final Map<UUID, Saldo> saldos = new HashMap<>();

        @Override
        public Optional<Saldo> disponible(UUID usuarioId, String moneda, UUID correlacion) {
            return Optional.ofNullable(saldos.get(usuarioId))
                    .filter(s -> s.moneda().equals(moneda));
        }
    }

    /** Pagina de a {@code limite} sobre la lista, con el cursor (vencimiento, id) del pacto. */
    static final class Aportes implements AportesParaAvisos {
        final List<Obligacion> obligaciones = new ArrayList<>();
        final List<LocalDate[]> pedidos = new ArrayList<>();
        boolean caido;

        @Override
        public Pagina abiertas(LocalDate desde, LocalDate hasta, Cursor despuesDe, int limite, UUID correlacion) {
            pedidos.add(new LocalDate[] {desde, hasta});
            if (caido) {
                throw new DuenoNoDisponible("aportes", "doble caido");
            }
            var enRango = obligaciones.stream()
                    .filter(o -> !o.fechaLimitePago().isBefore(desde)
                            && !o.fechaLimitePago().isAfter(hasta))
                    .sorted(java.util.Comparator.comparing(Obligacion::fechaLimitePago)
                            .thenComparing(Obligacion::obligacionId))
                    .filter(o -> despuesDe == null
                            || o.fechaLimitePago().isAfter(despuesDe.vencimiento())
                            || (o.fechaLimitePago().equals(despuesDe.vencimiento())
                                    && o.obligacionId().compareTo(despuesDe.id()) > 0))
                    .toList();
            var pagina = enRango.stream().limit(limite).toList();
            Cursor siguiente = enRango.size() > limite
                    ? new Cursor(
                            pagina.get(pagina.size() - 1).fechaLimitePago(),
                            pagina.get(pagina.size() - 1).obligacionId())
                    : null;
            return new Pagina(pagina, siguiente);
        }
    }
}
