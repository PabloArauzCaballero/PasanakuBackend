package bo.aportaya.nucleofinanciero.socios.web;

import bo.aportaya.nucleofinanciero.socios.aplicacion.ConsultarBilleteraDeSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.MovimientoDeSocio;
import bo.aportaya.nucleofinanciero.web.generado.modelo.BilleteraDeSocio;
import bo.aportaya.nucleofinanciero.web.generado.modelo.Dinero;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeMovimientosDeSocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Del caso de uso al contrato 1.10.0 de {@code /billeteras-de-socio}. Importes siempre como cadena con dos decimales y
 * su moneda (regla 91.1.2); {@code RoundingMode.UNNECESSARY}: si el libro trajera un tercer decimal, se rompe aca en vez
 * de redondearlo en silencio.
 */
public final class RespuestasDeSocio {

    private RespuestasDeSocio() {}

    public static Dinero dinero(bo.aportaya.plataforma.dominio.Dinero valor) {
        return dinero(valor.monto(), valor.moneda());
    }

    static Dinero dinero(BigDecimal monto, Moneda moneda) {
        var salida = new Dinero();
        salida.setMonto(monto.setScale(2, RoundingMode.UNNECESSARY).toPlainString());
        salida.setMoneda(Dinero.MonedaEnum.fromValue(moneda.name()));
        return salida;
    }

    public static BilleteraDeSocio billetera(ConsultarBilleteraDeSocio.Billetera b) {
        var r = new BilleteraDeSocio();
        r.setSocioId(b.socioId());
        r.setCuentaBilleteraId(b.cuentaBilleteraId().orElse(null));
        r.setMoneda(BilleteraDeSocio.MonedaEnum.fromValue(b.moneda().name()));
        r.setDisponible(dinero(b.saldo().disponible()));
        r.setPorLiberar(dinero(b.saldo().porLiberar()));
        r.setEnRetiro(dinero(b.saldo().enRetiro()));
        r.setRetirosHabilitados(b.retirosHabilitados());
        r.setCalculadoEn(b.calculadoEn());
        return r;
    }

    public static PaginaDeMovimientosDeSocio movimientos(ConsultarBilleteraDeSocio.Pagina pagina, Moneda moneda) {
        var r = new PaginaDeMovimientosDeSocio();
        r.setItems(pagina.items().stream().map(m -> movimiento(m, moneda)).toList());
        r.setProximoCursor(pagina.proximoCursor().orElse(null));
        return r;
    }

    static bo.aportaya.nucleofinanciero.web.generado.modelo.MovimientoDeSocio movimiento(
            MovimientoDeSocio m, Moneda moneda) {
        var r = new bo.aportaya.nucleofinanciero.web.generado.modelo.MovimientoDeSocio();
        r.setMovimientoId(m.id());
        r.setTipo(tipo(m.tipoDeTransaccion()));
        BigDecimal signado =
                "CREDITO".equals(m.sentido()) ? m.monto() : m.monto().negate();
        r.setImporte(dinero(signado, moneda));
        r.setSaldoDespues(dinero(m.saldoPosterior(), moneda));
        r.setCompraId(m.compraId().orElse(null));
        r.setOrdenRetiroId("RETIRO".equals(m.tipoDeTransaccion()) ? m.origenId() : null);
        r.setCreadoEn(m.registradoEn());
        return r;
    }

    /** El tipo de la transaccion del libro, en el vocabulario del portal. Lo que no es venta, retiro ni reversa es ajuste. */
    static bo.aportaya.nucleofinanciero.web.generado.modelo.MovimientoDeSocio.TipoEnum tipo(String deLaTransaccion) {
        return switch (deLaTransaccion) {
            case "COMPRA_A_ALIADO" ->
                bo.aportaya.nucleofinanciero.web.generado.modelo.MovimientoDeSocio.TipoEnum.VENTA_LIBERADA;
            case "RETIRO" -> bo.aportaya.nucleofinanciero.web.generado.modelo.MovimientoDeSocio.TipoEnum.RETIRO;
            case "REVERSO" -> bo.aportaya.nucleofinanciero.web.generado.modelo.MovimientoDeSocio.TipoEnum.REVERSA;
            default -> bo.aportaya.nucleofinanciero.web.generado.modelo.MovimientoDeSocio.TipoEnum.AJUSTE;
        };
    }

    public static bo.aportaya.nucleofinanciero.web.generado.modelo.CuentaBancariaDeSocio cuenta(
            bo.aportaya.nucleofinanciero.socios.dominio.CuentaDelNegocio c) {
        var r = new bo.aportaya.nucleofinanciero.web.generado.modelo.CuentaBancariaDeSocio();
        r.setInstrumentoId(c.id());
        r.setEntidadFinanciera(c.entidadFinanciera());
        r.setEnmascarado(c.enmascarado());
        r.setTitularNombre(c.titularNombre());
        r.setMoneda(bo.aportaya.nucleofinanciero.web.generado.modelo.CuentaBancariaDeSocio.MonedaEnum.fromValue(
                c.moneda().strip()));
        r.setEstadoVerificacion(
                bo.aportaya.nucleofinanciero.web.generado.modelo.CuentaBancariaDeSocio.EstadoVerificacionEnum.fromValue(
                        c.estadoVerificacion()));
        r.setBloqueadoHasta(c.bloqueadoHasta().orElse(null));
        r.setVerificadoEn(c.verificadoEn().orElse(null));
        return r;
    }
}
