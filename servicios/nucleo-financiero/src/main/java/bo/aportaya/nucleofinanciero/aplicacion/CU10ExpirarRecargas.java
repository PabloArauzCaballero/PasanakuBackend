package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.OrdenRecargaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-10 · el vencimiento de las ordenes de recarga que nadie pago (H3.S2.M2).
 *
 * <p>Las ordenes {@code PENDIENTE} cuyo plazo vencio pasan a {@code EXPIRADA}, y cada una publica
 * {@code recarga_expirada} (outbox, en la misma transaccion que el cambio de estado). Idempotente: una orden ya
 * expirada o acreditada no vuelve a coincidir, asi que repetir la corrida no repite el aviso. No mueve saldo.
 */
@Service
public class CU10ExpirarRecargas {

    private static final org.slf4j.Logger BITACORA = org.slf4j.LoggerFactory.getLogger(CU10ExpirarRecargas.class);

    private final Datos datos;
    private final OrdenRecargaRepositorio ordenes;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU10ExpirarRecargas(Datos datos, OrdenRecargaRepositorio ordenes, Outbox outbox, Reloj reloj) {
        this.datos = datos;
        this.ordenes = ordenes;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /** @return cuantas ordenes expiro esta corrida */
    @Transactional
    public int expirarVencidas(ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var vencidas = ordenes.expirarVencidas(dsl, ahora);
            for (var orden : vencidas) {
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "nucleo_financiero.recarga_expirada",
                                "orden_recarga",
                                orden.id(),
                                Map.of(
                                        "cuentaBilleteraId", orden.cuentaId().toString(),
                                        "monto", orden.bruto().toString(),
                                        "moneda", orden.bruto().moneda().name()),
                                UUID.fromString(ctx.traza().id())));
            }
            if (!vencidas.isEmpty()) {
                BITACORA.info("CU-10 · Ordenes de recarga expiradas: {}", vencidas.size());
            }
            return vencidas.size();
        });
    }
}
