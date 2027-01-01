package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.aplicacion.LecturaDelReenvio.Mirada;
import bo.aportaya.entregas.dominio.ReenvioDeEntrega;
import bo.aportaya.entregas.dominio.ReenvioDeEntrega.ConstanciaPedida;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Lo que se exige antes de escribir un pedido o una aprobacion; cada negativa sale con su codigo. */
final class ExigenciasDelReenvio {

    private ExigenciasDelReenvio() {}

    static void exigirAprobable(ReenvioDeEntrega reenvio, UUID ordenId, UUID pedidoId, UUID quien) {
        var pedido = reenvio.orden(ordenId).orElseThrow().pedido();
        if (pedido == null || !pedido.id().equals(pedidoId)) {
            throw new ReenvioRechazado.PedidoCambiado();
        }
        if (!reenvio.puedeAprobar(quien, pedido)) {
            throw new ReenvioRechazado.MismaPersona();
        }
        if (reenvio.orden(ordenId).orElseThrow().aprobadoPor() != null) {
            throw new ReenvioRechazado.PedidoCambiado();
        }
        exigirSinImpedimento(reenvio, ordenId);
        if (!reenvio.todasDocumentadas()) {
            throw new ReenvioRechazado.ConstanciaInvalida();
        }
    }

    static void exigirSinImpedimento(ReenvioDeEntrega reenvio, UUID ordenId) {
        reenvio.impedimento(ordenId).ifPresent(i -> {
            throw new ReenvioRechazado.NoReenviable(i);
        });
    }

    static void exigirEscrita(boolean escrita) {
        if (!escrita) {
            throw new ReenvioRechazado.PedidoCambiado();
        }
    }

    static Map<UUID, ConstanciaPedida> porOrden(List<ConstanciaPedida> constancias) {
        if (constancias.stream().map(ConstanciaPedida::ordenId).distinct().count() != constancias.size()) {
            throw new ReenvioRechazado.ConstanciaInvalida();
        }
        return constancias.stream().collect(Collectors.toMap(ConstanciaPedida::ordenId, Function.identity()));
    }

    /** La plata sale a la cuenta que vio quien aprueba; si cambio entre tanto, tiene que volver a mirar. */
    static void exigirLaCuentaMirada(Mirada mirada, UUID cuentaDestinoId) {
        var vigente = mirada.destino().map(c -> c.id()).orElse(null);
        if (!cuentaDestinoId.equals(vigente)) {
            throw new ReenvioRechazado.PedidoCambiado();
        }
    }
}
