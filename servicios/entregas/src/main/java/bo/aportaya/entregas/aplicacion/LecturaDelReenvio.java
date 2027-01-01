package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.MotivoDeDevolucion;
import bo.aportaya.entregas.dominio.ReenvioDeEntrega;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio;
import bo.aportaya.entregas.infraestructura.EntregaRepositorio;
import bo.aportaya.entregas.infraestructura.ReenvioRepositorio;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/** Lo que se mira para decidir un reenvio: las ordenes, los avisos del banco y la cuenta a la que saldria la plata. */
final class LecturaDelReenvio {

    private final ReenvioRepositorio reenvios;
    private final EntregaRepositorio entregas;
    private final CuentaDestinoRepositorio cuentas;

    LecturaDelReenvio(ReenvioRepositorio reenvios, EntregaRepositorio entregas, CuentaDestinoRepositorio cuentas) {
        this.reenvios = reenvios;
        this.entregas = entregas;
        this.cuentas = cuentas;
    }

    /** {@code destino} vacio: quien cobra no tiene hoy una cuenta verificada. {@code yaRechazo}: el banco la rechazo antes. */
    record Mirada(
            UUID entregaId,
            EntregaRepositorio.Entrega entrega,
            ReenvioDeEntrega reenvio,
            Optional<CuentaDestinoRepositorio.Cuenta> destino,
            boolean yaRechazo) {}

    Mirada mirar(DSLContext dsl, UUID ordenId, OffsetDateTime ahora) {
        var entregaId =
                reenvios.entregaDe(dsl, ordenId).orElseThrow(() -> new CU28AnularOrden.OrdenNoEncontrada(ordenId));
        return leer(dsl, ordenId, entregaId, ahora, false);
    }

    /** Con candado sobre las ordenes; lo demas se lee despues, en sentencias propias. */
    Mirada bloqueando(DSLContext dsl, UUID ordenId, UUID entregaId, OffsetDateTime ahora) {
        return leer(dsl, ordenId, entregaId, ahora, true);
    }

    private Mirada leer(DSLContext dsl, UUID ordenId, UUID entregaId, OffsetDateTime ahora, boolean conCandado) {
        var ordenes = conCandado ? reenvios.bloquear(dsl, entregaId) : reenvios.ordenes(dsl, entregaId);
        var entrega = entregas.ver(dsl, entregaId).orElseThrow(() -> new CU28AnularOrden.OrdenNoEncontrada(ordenId));
        var destino = entregas.usuarioBeneficiario(dsl, entregaId)
                .flatMap(b -> cuentas.aptaDe(dsl, b, entrega.neto().moneda().name(), ahora));
        var rechazos = destino.map(c -> reenvios.rechazosDeEsaCuenta(dsl, entregaId, c.hash()))
                .orElse(java.util.List.of());
        boolean definitivo = rechazos.stream()
                .filter(Objects::nonNull)
                .anyMatch(MotivoDeDevolucion.impidenLaMismaCuenta()::contains);
        var reenvio = new ReenvioDeEntrega(
                entrega.estado(), ordenes, reenvios.hayAvisoSinConciliar(dsl, entregaId), definitivo);
        return new Mirada(entregaId, entrega, reenvio, destino, !rechazos.isEmpty());
    }
}
