package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.infraestructura.LecturaDeEntregasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lo RECIBIDO por cada participante de un grupo (CU-67 de {@code garantia}, dec8, decision de Pablo 2026-12-10).
 * «Recibido» = la entrega NETA efectivamente entregada (D23): ver {@link LecturaDeEntregasRepositorio#recibidoPorParticipante}.
 * Solo la identidad de servicio {@code SERVICIO_GARANTIA} (o el propio backend).
 */
@Service
public class ConsultarRecibidoDelGrupo {

    static final String SERVICIO_GARANTIA = "SERVICIO_GARANTIA";

    private final Datos datos;
    private final LecturaDeEntregasRepositorio lecturas;

    public ConsultarRecibidoDelGrupo(Datos datos, LecturaDeEntregasRepositorio lecturas) {
        this.datos = datos;
        this.lecturas = lecturas;
    }

    @Transactional(readOnly = true)
    public List<EnUnaMoneda> de(UUID grupoId, ContextoSesion ctx) {
        if (!ctx.esSistema() && !SERVICIO_GARANTIA.equals(ctx.rol())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(67, 22), "Esta operacion solo la ejecuta el servicio " + SERVICIO_GARANTIA + ".");
        }
        var filas = datos.conContexto(ctx, dsl -> lecturas.recibidoPorParticipante(dsl, grupoId));
        var porMoneda = new java.util.TreeMap<String, List<DeUnParticipante>>();
        for (var f : filas) {
            porMoneda
                    .computeIfAbsent(f.moneda(), m -> new java.util.ArrayList<>())
                    .add(f);
        }
        return porMoneda.entrySet().stream()
                .map(e -> new EnUnaMoneda(
                        e.getKey(),
                        e.getValue().stream().map(DeUnParticipante::recibido).reduce(BigDecimal.ZERO, BigDecimal::add),
                        List.copyOf(e.getValue())))
                .toList();
    }

    public record EnUnaMoneda(String moneda, BigDecimal total, List<DeUnParticipante> porParticipante) {}

    public record DeUnParticipante(String moneda, UUID participanteId, BigDecimal recibido) {}
}
