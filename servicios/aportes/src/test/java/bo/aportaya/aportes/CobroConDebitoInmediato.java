package bo.aportaya.aportes;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.CU21ConfirmarAporte;
import bo.aportaya.aportes.aplicacion.CU21ConfirmarAporte.AporteAplicado;
import bo.aportaya.aportes.aplicacion.MoraDeCuotasVencidas;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoEnProcesoRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.UUID;

/**
 * DOBLE declarado (regla 65): {@code nucleo-financiero} debita y contesta al instante, dentro de la misma transaccion. Para
 * las pruebas de lo que pasa DESPUES de una cuota pagada con saldo (reembolso, reversa, mora, recaudo). La confirmacion es el
 * codigo real. Lo que pasa mientras no contesta lo prueban {@code CU21PagoEnProcesoTest} y {@code CU21ConfirmarAporteTest}.
 */
class CobroConDebitoInmediato extends CU21CobrarAporte {

    private final Datos datos;
    private final ObligacionRepositorio obligaciones;
    private final PagoRepositorio pagos;
    private final CU21ConfirmarAporte confirmar;

    CobroConDebitoInmediato(
            Datos datos,
            ObligacionRepositorio obligaciones,
            PagoRepositorio pagos,
            Outbox outbox,
            MoraDeCuotasVencidas mora,
            Reloj reloj) {
        super(datos, obligaciones, pagos, outbox, mora, reloj);
        this.datos = datos;
        this.obligaciones = obligaciones;
        this.pagos = pagos;
        this.confirmar = confirmacion(datos, obligaciones, pagos, outbox, mora, reloj);
    }

    static CU21ConfirmarAporte confirmacion(
            Datos datos,
            ObligacionRepositorio obligaciones,
            PagoRepositorio pagos,
            Outbox outbox,
            MoraDeCuotasVencidas mora,
            Reloj reloj) {
        return new CU21ConfirmarAporte(
                datos,
                pagos,
                new PagoEnProcesoRepositorio(),
                obligaciones,
                new Consumidos("aportes"),
                new AuditoriaRepositorio(),
                mora,
                outbox,
                reloj);
    }

    @Override
    public SalidaCobro acreditar(EntradaCobro entrada, ContextoSesion ctx) {
        var pedido = super.acreditar(entrada, ctx);
        if (!PagoEnProcesoRepositorio.EN_PROCESO.equals(pedido.estadoPago())) {
            return pedido;
        }
        confirmar.procesar(new AporteAplicado(
                UUID.randomUUID(), UUID.fromString(ctx.traza().id()), pedido.pagoId(), pedido.obligacionId()));
        return datos.conContexto(ctx, dsl -> {
            var cuota = obligaciones.ver(dsl, pedido.obligacionId()).orElseThrow();
            return new SalidaCobro(
                    pedido.pagoId(),
                    pedido.obligacionId(),
                    cuota.estado(),
                    cuota.saldo().pendiente(),
                    pedido.esNuevo(),
                    pagos.ver(dsl, pedido.pagoId()).orElseThrow().estado());
        });
    }
}
