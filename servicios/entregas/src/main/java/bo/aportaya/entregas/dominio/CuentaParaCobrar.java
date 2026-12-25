package bo.aportaya.entregas.dominio;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Condicion 170 · si la persona tiene una cuenta con la que cobrar su turno y, si no, que le falta. Mira SOLO sus cuentas: si
 * ademas hay otra razon para que la entrega espere, ni se consulta ni se insinua (acordado con cumplimiento de datos, E18).
 */
public record CuentaParaCobrar(Causa causa, Optional<OffsetDateTime> saleDesde) {

    public enum Causa {
        /** Hay una cuenta verificada y fuera de la espera de seguridad: no hay nada que avisar. */
        APTA,
        /** Verificada, pero todavia en la espera de seguridad: la persona no tiene que hacer nada. */
        EN_ESPERA,
        /** La cargo y todavia no esta verificada. */
        SIN_VERIFICAR,
        /** No cargo ninguna, o todas fueron rechazadas. */
        FALTA
    }

    /** Lo que se mira de cada cuenta de esa persona en la moneda del turno. */
    public record Cuenta(String estado, Optional<OffsetDateTime> bloqueadaHasta) {}

    public static CuentaParaCobrar de(List<Cuenta> cuentas, OffsetDateTime ahora) {
        var verificadas =
                cuentas.stream().filter(c -> "VERIFICADA".equals(c.estado())).toList();
        if (verificadas.stream()
                .anyMatch(c -> c.bloqueadaHasta().filter(h -> h.isAfter(ahora)).isEmpty())) {
            return new CuentaParaCobrar(Causa.APTA, Optional.empty());
        }
        var primera =
                verificadas.stream().flatMap(c -> c.bloqueadaHasta().stream()).min(OffsetDateTime::compareTo);
        if (primera.isPresent()) {
            return new CuentaParaCobrar(Causa.EN_ESPERA, primera);
        }
        boolean cargada = cuentas.stream().anyMatch(c -> !"RECHAZADA".equals(c.estado()));
        return new CuentaParaCobrar(cargada ? Causa.SIN_VERIFICAR : Causa.FALTA, Optional.empty());
    }

    /**
     * Que aviso toca hoy, si toca alguno. Cada momento sale una vez.
     *
     * @param pozoListo el pozo ya esta completo y la entrega espera
     * @param vence el ultimo dia para pagar la cuota de ese periodo: desde ahi el pozo puede estar completo
     */
    public Optional<Momento> momento(
            Enviados enviados, boolean pozoListo, Optional<LocalDate> vence, LocalDate hoy, Plazos plazos) {
        if (causa == Causa.APTA) {
            return Optional.empty();
        }
        if (pozoListo) {
            if (enviados.retenido().isEmpty()) {
                return Optional.of(Momento.RETENIDO);
            }
            boolean toca = !enviados.recordatorio()
                    && !enviados.retenido()
                            .get()
                            .plusDays(plazos.recordatorio())
                            .isAfter(hoy);
            // A quien no tiene que hacer nada no se le insiste.
            return toca && causa == Causa.FALTA ? Optional.of(Momento.RECORDATORIO) : Optional.empty();
        }
        if (enviados.antes() || vence.isEmpty()) {
            return Optional.empty();
        }
        boolean cerca = !hoy.isBefore(vence.get().minusDays(plazos.antes())) && !hoy.isAfter(vence.get());
        return cerca && llegaTarde(vence.get()) ? Optional.of(Momento.ANTES) : Optional.empty();
    }

    /** Antes del turno solo se avisa lo que lo va a demorar. */
    private boolean llegaTarde(LocalDate vence) {
        return switch (causa) {
            case FALTA -> true;
            case EN_ESPERA ->
                saleDesde
                        .orElseThrow()
                        .atZoneSameInstant(bo.aportaya.plataforma.dominio.Reloj.ZONA)
                        .toLocalDate()
                        .isAfter(vence);
            default -> false;
        };
    }

    public enum Momento {
        ANTES,
        RETENIDO,
        RECORDATORIO
    }

    /** Dias antes del vencimiento y dias entre el aviso y su unico recordatorio. */
    public record Plazos(int antes, int recordatorio) {
        public Plazos {
            if (antes < 1 || recordatorio < 1) {
                throw new IllegalStateException("Los plazos del aviso de cuenta de cobro son de un dia o mas");
            }
        }
    }

    public record Enviados(boolean antes, Optional<LocalDate> retenido, boolean recordatorio) {}
}
