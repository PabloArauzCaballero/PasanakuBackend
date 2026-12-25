package bo.aportaya.inversiones.aplicacion;

import bo.aportaya.inversiones.infraestructura.CatalogoRepositorio.Producto;
import bo.aportaya.inversiones.infraestructura.ConsultaDeOrdenRepositorio.SinRespuesta;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Una orden con plata apartada que el aliado no resolvio, con su antiguedad y el cierre pedido si lo hay. */
public record VistaSinRespuesta(
        UUID ordenId,
        UUID titularId,
        String productoCodigo,
        String tipoDeProducto,
        BigDecimal monto,
        String moneda,
        String estado,
        OffsetDateTime creadaEn,
        long horas,
        int consultas,
        Optional<OffsetDateTime> proximaConsulta,
        Optional<String> ultimoResultado,
        boolean seCierraAMano,
        Optional<VistaDeCierre> cierre) {

    static VistaSinRespuesta de(
            SinRespuesta o, Producto p, long horas, boolean seCierraAMano, Optional<VistaDeCierre> cierre) {
        return new VistaSinRespuesta(
                o.ordenId(),
                o.usuarioId(),
                p.codigo(),
                p.tipo().name(),
                o.monto(),
                o.moneda(),
                o.estado(),
                o.creadaEn(),
                horas,
                o.consultas(),
                o.proximaConsulta(),
                o.ultimoResultado(),
                seCierraAMano,
                cierre);
    }
}
