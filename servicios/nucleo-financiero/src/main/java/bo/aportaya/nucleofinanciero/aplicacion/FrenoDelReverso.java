package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.LiberacionDeDevolucionRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Condicion 84 en CU-14: un reverso que sacaria plata de la billetera de un negocio frenado espera. Sale solo, y una vez, con un
 * permiso pedido por una persona y aprobado por otra (R-BIL-65), que nace apagado. El mensaje no dice el motivo.
 */
@Component
public class FrenoDelReverso {

    private final LiberacionDeDevolucionRepositorio permisos;
    private final boolean permisoHabilitado;

    public FrenoDelReverso(
            LiberacionDeDevolucionRepositorio permisos,
            @Value("${aportaya.socios.devolucion-unica.habilitada}") boolean permisoHabilitado) {
        this.permisos = permisos;
        this.permisoHabilitado = permisoHabilitado;
    }

    Set<UUID> negociosDebitados(DSLContext dsl, Optional<ReversoRepositorio.Original> original) {
        return original.stream()
                .flatMap(o -> o.patas().stream())
                .filter(p -> "DEBITO".equals(p.sentidoInverso()))
                .flatMap(p -> permisos.negocioDe(dsl, p.cuentaId()).stream())
                .collect(Collectors.toSet());
    }

    /** Con las billeteras ya bloqueadas y antes de mover nada. Si despues algo falla, el permiso no se gasta. */
    void exigir(DSLContext dsl, ReversoRepositorio.Original original, UUID solicitudId, OffsetDateTime ahora) {
        original.patas().stream()
                .filter(p -> "DEBITO".equals(p.sentidoInverso()))
                .flatMap(p -> permisos.negocioFrenado(dsl, p.cuentaId()).stream())
                .distinct()
                .forEach(negocio -> {
                    if (!permisoHabilitado || !permisos.consumir(dsl, solicitudId, negocio, ahora)) {
                        throw new ErrorDeNegocio(
                                CodigoError.de(14, 15), "Esta devolucion queda en espera. No se movio nada.");
                    }
                });
    }
}
