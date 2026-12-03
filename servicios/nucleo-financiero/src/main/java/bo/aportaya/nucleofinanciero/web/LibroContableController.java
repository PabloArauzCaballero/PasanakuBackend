package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDelPeriodo;
import bo.aportaya.nucleofinanciero.web.generado.LibroContableApi;
import bo.aportaya.nucleofinanciero.web.generado.modelo.CuentaContableResumida;
import bo.aportaya.nucleofinanciero.web.generado.modelo.CuentasContables;
import bo.aportaya.nucleofinanciero.web.generado.modelo.Dinero;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SaldoDeCuentaContable;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SaldosDelPeriodo;
import bo.aportaya.nucleofinanciero.web.generado.modelo.TotalDelPeriodo;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * Lo que {@code erp} lee del libro (H4.S5.M1): agregados de un periodo y la marca de las cuentas de una plantilla. Antes
 * lo leia de esta base; ahora pregunta por contrato con la identidad {@code SERVICIO_ERP} (ADR-024). Solo
 * identificadores en la traza (regla 90.2.1).
 */
@RestController
public class LibroContableController implements LibroContableApi {

    private static final String SERVICIO = "SERVICIO_ERP";

    private final ConsultarLibroDelPeriodo libro;
    private final SesionDeLaPeticion sesion;

    public LibroContableController(ConsultarLibroDelPeriodo libro, SesionDeLaPeticion sesion) {
        this.libro = libro;
        this.sesion = sesion;
    }

    @Override
    @Permiso(SERVICIO)
    public ResponseEntity<SaldosDelPeriodo> consultarSaldosDelPeriodo(UUID periodoId) {
        Traza.marcarCasoDeUso("CU-100", periodoId.toString());
        var salida = libro.saldos(periodoId, IdentidadDeServicio.como(sesion, SERVICIO));
        var respuesta = new SaldosDelPeriodo();
        respuesta.setPeriodoId(salida.periodoId());
        respuesta.setTotales(salida.totales().stream()
                .map(t -> {
                    var total = new TotalDelPeriodo();
                    total.setDebe(dinero(t.debe(), t.moneda()));
                    total.setHaber(dinero(t.haber(), t.moneda()));
                    return total;
                })
                .toList());
        respuesta.setSaldos(salida.saldos().stream()
                .map(s -> {
                    var saldo = new SaldoDeCuentaContable();
                    saldo.setCodigo(s.codigo());
                    saldo.setTipo(s.tipo());
                    saldo.setSaldo(dinero(s.saldo(), s.moneda()));
                    return saldo;
                })
                .toList());
        return ResponseEntity.ok(respuesta);
    }

    @Override
    @Permiso(SERVICIO)
    public ResponseEntity<CuentasContables> consultarCuentasContables(List<UUID> ids) {
        Traza.marcarCasoDeUso("CU-106", "cuentas-de-plantilla");
        var respuesta = new CuentasContables();
        respuesta.setCuentas(
                libro.cuentas(new LinkedHashSet<>(ids), IdentidadDeServicio.como(sesion, SERVICIO)).stream()
                        .map(c -> {
                            var cuenta = new CuentaContableResumida();
                            cuenta.setId(c.id());
                            cuenta.setCodigo(c.codigo());
                            cuenta.setEsCuentaDeMovimiento(c.esCuentaDeMovimiento());
                            return cuenta;
                        })
                        .toList());
        return ResponseEntity.ok(respuesta);
    }

    /** Cadena con dos decimales y su moneda: un importe no viaja como number ni sin moneda (regla 91.1). */
    private static Dinero dinero(BigDecimal monto, String moneda) {
        var dinero = new Dinero();
        dinero.setMonto(monto.setScale(2, RoundingMode.UNNECESSARY).toPlainString());
        dinero.setMoneda(Dinero.MonedaEnum.fromValue(moneda));
        return dinero;
    }
}
