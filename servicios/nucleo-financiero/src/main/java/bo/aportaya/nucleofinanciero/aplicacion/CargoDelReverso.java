package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.ConsumoDeRetirosRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRetiroRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Locale;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Si lo que se reversa era una recarga o un retiro con costo, ese costo tambien se devuelve, y no por una
 * edicion: el contra-asiento de CU-14 es nuevo y el original queda intacto. La devolucion fiscal (nota de
 * credito) es de {@code tarifas}, que la ejecuta al recibir este evento; aca solo se avisa, una vez, y con
 * identificadores. El reverso ocurre una sola vez por transaccion (R-BIL-15), asi que el aviso tambien.
 */
@Component
public class CargoDelReverso {

    private final ReversoRepositorio reversos;
    private final OrdenRetiroRepositorio ordenes;
    private final CuentaBilleteraRepositorio cuentas;
    private final Reloj reloj;
    private final Outbox outbox;
    private final CupoDeRetiro cupo = new CupoDeRetiro();
    private final ConsumoDeRetirosRepositorio retiros = new ConsumoDeRetirosRepositorio();

    public CargoDelReverso(
            ReversoRepositorio reversos,
            OrdenRetiroRepositorio ordenes,
            CuentaBilleteraRepositorio cuentas,
            Reloj reloj,
            Outbox outbox) {
        this.reversos = reversos;
        this.ordenes = ordenes;
        this.cuentas = cuentas;
        this.reloj = reloj;
        this.outbox = outbox;
    }

    /** Lo consumido queda escrito sin este retiro, en el dia y el mes en que se pidio: es lo que se le informa a cumplimiento. */
    private void devolverCupo(DSLContext dsl, UUID ordenId) {
        Datos.comoSistema(dsl, () -> {
            var orden = ordenes.ver(dsl, ordenId).orElseThrow();
            var cuenta = cuentas.bloquear(dsl, orden.cuentaId()).orElseThrow();
            return cupo.anotar(
                    dsl, cuenta, retiros.pedidaEn(dsl, ordenId), reloj.ahora().atOffset(ZoneOffset.UTC));
        });
    }

    void revertir(DSLContext dsl, ReversoRepositorio.Original original, UUID reverso, ContextoSesion ctx) {
        reversos.cargoDe(dsl, original).ifPresent(cargo -> {
            if ("ORDEN_RECARGA".equals(cargo.ordenTipo())) {
                reversos.marcarRecargaReversada(dsl, cargo.ordenId());
            } else {
                reversos.marcarRetiroReversado(dsl, cargo.ordenId());
                devolverCupo(dsl, cargo.ordenId());
            }
            if (cargo.costo().esMayorQue(Dinero.cero(cargo.costo().moneda()))) {
                var carga = new HashMap<String, Object>();
                carga.put("ordenTipo", cargo.ordenTipo());
                carga.put("transaccionReversoId", reverso.toString());
                cargo.cotizacionId().ifPresent(id -> carga.put("cotizacionId", id.toString()));
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "nucleo_financiero.cargo_a_revertir",
                                cargo.ordenTipo().toLowerCase(Locale.ROOT),
                                cargo.ordenId(),
                                carga,
                                UUID.fromString(ctx.traza().id())));
            }
        });
    }
}
