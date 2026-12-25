package bo.aportaya.notificaciones.infraestructura.clientes;

import static bo.aportaya.notificaciones.infraestructura.clientes.LecturaDelPacto.requerido;

import bo.aportaya.notificaciones.dominio.puertos.EntregasParaAvisos;
import bo.aportaya.notificaciones.dominio.puertos.RespuestaFueraDeContrato;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.Optional;
import java.util.UUID;

/**
 * D-16 · {@code GET /entregas/{entregaId}/aviso} (pacto
 * {@code contratos/pactos/entregas-notificaciones-entrega-consulta.json}). ENDPOINT FALTANTE en entregas: verificado
 * contra un doble ({@code EntregasParaAvisosPorHttpTest}).
 */
public final class EntregasParaAvisosPorHttp implements EntregasParaAvisos {

    static final String RUTA = "/entregas/{entregaId}/aviso";
    private static final String DESTINO = "entregas";

    private final ClienteDelDueno entregas;

    public EntregasParaAvisosPorHttp(ClienteDelDueno entregas) {
        this.entregas = entregas;
    }

    @Override
    public Optional<Entrega> entrega(UUID entregaId, UUID correlacion) {
        return entregas.consultar(RUTA, Respuesta.class, correlacion, entregaId).map(r -> r.aEntrega(entregaId));
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Respuesta(UUID entregaId, UUID grupoId, UUID usuarioId, Integer turno, LecturaDelPacto.Importe neto) {

        Entrega aEntrega(UUID pedida) {
            if (!pedida.equals(requerido(entregaId, DESTINO, "entregaId"))) {
                throw new RespuestaFueraDeContrato(DESTINO, "contesto otra entrega");
            }
            int numero = requerido(turno, DESTINO, "turno");
            if (numero < 1) {
                throw new RespuestaFueraDeContrato(DESTINO, "turno menor que 1");
            }
            var importe = LecturaDelPacto.importe(neto, DESTINO, "neto");
            return new Entrega(
                    entregaId,
                    requerido(grupoId, DESTINO, "grupoId"),
                    requerido(usuarioId, DESTINO, "usuarioId"),
                    numero,
                    importe.monto(),
                    importe.moneda());
        }
    }
}
