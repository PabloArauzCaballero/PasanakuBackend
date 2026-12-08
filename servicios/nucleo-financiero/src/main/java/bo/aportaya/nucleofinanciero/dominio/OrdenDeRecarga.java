package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.nucleofinanciero.dominio.ConfirmacionDeRecarga.EstadoEnBanco;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * La orden de recarga como regla pura: sin Spring, sin jOOQ y sin E/S. Dada una orden y lo que dice el
 * banco, el desenlace es determinista ({@link #evaluar}). Lo que no cuadra (U3) nunca se acredita: se
 * declara discrepancia.
 */
public record OrdenDeRecarga(
        UUID id,
        UUID cuentaId,
        Dinero bruto,
        Dinero acreditado,
        EstadoDeRecarga estado,
        OffsetDateTime expiraEn,
        Optional<UUID> instrumentoId,
        String medio,
        Optional<UUID> cotizacionId) {

    /** Tolerancia de reloj entre el banco y nosotros: un pago «del futuro» mas alla de esto no es creible. */
    static final long TOLERANCIA_DE_RELOJ_SEGUNDOS = 30;

    public enum Accion {
        ACREDITAR,
        YA_ACREDITADA,
        RECHAZAR,
        SIGUE_PENDIENTE,
        DISCREPANCIA,
        SIN_EFECTO
    }

    public enum TipoDeDiscrepancia {
        MONTO_DISTINTO,
        PAGADO_VENCIDO,
        EXCEDE_SALDO_MAXIMO,
        ESTADO_CONTRADICTORIO,
        RESPUESTA_INVALIDA
    }

    public record Desenlace(Accion accion, Optional<TipoDeDiscrepancia> tipo) {
        static Desenlace de(Accion accion) {
            return new Desenlace(accion, Optional.empty());
        }

        static Desenlace discrepancia(TipoDeDiscrepancia tipo) {
            return new Desenlace(Accion.DISCREPANCIA, Optional.of(tipo));
        }
    }

    /** Lo que la persona pidio; es lo que una misma clave de idempotencia tiene que repetir. */
    public record Solicitud(
            UUID cuentaId,
            Dinero monto,
            Dinero acreditado,
            Optional<UUID> instrumentoId,
            String medio,
            Optional<UUID> cotizacionId) {}

    public OrdenDeRecarga {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(estado, "estado");
        if (bruto.esNegativo() || acreditado.esNegativo() || bruto.esCero()) {
            throw new IllegalArgumentException("El importe de una recarga es positivo.");
        }
    }

    /** Una orden nueva nace PENDIENTE. */
    public static OrdenDeRecarga abrir(UUID id, Solicitud s, OffsetDateTime expiraEn) {
        return new OrdenDeRecarga(
                id,
                s.cuentaId(),
                s.monto(),
                s.acreditado(),
                EstadoDeRecarga.PENDIENTE,
                expiraEn,
                s.instrumentoId(),
                s.medio(),
                s.cotizacionId());
    }

    /** AP-CU10-05: la misma clave con otra solicitud identifica otra cosa; no se devuelve la orden vieja. */
    public void exigirMismaSolicitud(Solicitud s) {
        boolean igual = cuentaId.equals(s.cuentaId())
                && bruto.equals(s.monto())
                && acreditado.equals(s.acreditado())
                && instrumentoId.equals(s.instrumentoId())
                && (medio == null || Objects.equals(medio, s.medio()))
                && cotizacionId.equals(s.cotizacionId());
        if (!igual) {
            throw new ErrorDeNegocio(CodigoError.de(10, 5), "La clave de idempotencia ya identifica otra solicitud.");
        }
    }

    /**
     * Decide que hacer con lo que el banco informo. No hace E/S ni mueve nada.
     *
     * @param saldoActual saldo disponible de la billetera ahora; sirve solo para el tope
     * @param saldoMaximo tope de saldo de la billetera
     */
    public Desenlace evaluar(ConfirmacionDeRecarga c, OffsetDateTime ahora, Dinero saldoActual, Dinero saldoMaximo) {
        if (!id.equals(c.referencia())) {
            return Desenlace.discrepancia(TipoDeDiscrepancia.RESPUESTA_INVALIDA);
        }
        boolean pagado = c.estado() == EstadoEnBanco.PAGADO;
        switch (estado) {
            case ACREDITADA, REVERSADA:
                return pagado ? Desenlace.de(Accion.YA_ACREDITADA) : Desenlace.de(Accion.SIN_EFECTO);
            case EXPIRADA:
                return pagado
                        ? Desenlace.discrepancia(TipoDeDiscrepancia.PAGADO_VENCIDO)
                        : Desenlace.de(Accion.SIN_EFECTO);
            case RECHAZADA:
                return pagado
                        ? Desenlace.discrepancia(TipoDeDiscrepancia.ESTADO_CONTRADICTORIO)
                        : Desenlace.de(Accion.SIN_EFECTO);
            case PENDIENTE:
            default:
                break;
        }
        switch (c.estado()) {
            case PENDIENTE:
                return Desenlace.de(Accion.SIGUE_PENDIENTE);
            case RECHAZADO:
                return Desenlace.de(Accion.RECHAZAR);
            case PAGADO:
            default:
                break;
        }
        Dinero pagadoMonto = c.monto().orElseThrow();
        OffsetDateTime cuando = c.pagadoEn().orElseThrow();
        if (cuando.isAfter(ahora.plusSeconds(TOLERANCIA_DE_RELOJ_SEGUNDOS))) {
            return Desenlace.discrepancia(TipoDeDiscrepancia.RESPUESTA_INVALIDA);
        }
        if (!bruto.equals(pagadoMonto)) {
            return Desenlace.discrepancia(TipoDeDiscrepancia.MONTO_DISTINTO);
        }
        if (expiraEn != null && !cuando.isBefore(expiraEn)) {
            return Desenlace.discrepancia(TipoDeDiscrepancia.PAGADO_VENCIDO);
        }
        if (saldoActual.mas(acreditado).esMayorQue(saldoMaximo)) {
            return Desenlace.discrepancia(TipoDeDiscrepancia.EXCEDE_SALDO_MAXIMO);
        }
        return Desenlace.de(Accion.ACREDITAR);
    }
}
