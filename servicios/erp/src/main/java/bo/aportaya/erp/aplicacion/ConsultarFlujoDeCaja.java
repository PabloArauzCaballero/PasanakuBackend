package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.dominio.FlujoDeCaja;
import bo.aportaya.erp.dominio.LibroContable;
import bo.aportaya.erp.infraestructura.PendientesDeCajaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Flujo de caja: tres meses hacia atras segun el mayor y seis hacia adelante segun los vencimientos. */
@Service
public class ConsultarFlujoDeCaja {

    private static final ZoneId BOLIVIA = ZoneId.of("America/La_Paz");
    private static final int MESES_ATRAS = 3;
    private static final int MESES_ADELANTE = 6;
    private static final int REINTENTAR_EN_SEGUNDOS = 60;

    private final Datos datos;
    private final PendientesDeCajaRepositorio pendientes;
    private final LibroContable libro;
    private final Reloj reloj;

    public ConsultarFlujoDeCaja(Datos datos, PendientesDeCajaRepositorio pendientes, LibroContable libro, Reloj reloj) {
        this.datos = datos;
        this.pendientes = pendientes;
        this.libro = libro;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public Salida de(String moneda, ContextoSesion ctx) {
        var hoy = LocalDate.ofInstant(reloj.ahora(), BOLIVIA);
        var banco = libro.bancoPropio(moneda, hoy.minusMonths(MESES_ATRAS - 1).withDayOfMonth(1), hoy)
                .filter(b -> !b.truncado())
                .orElseThrow(() -> new ServicioNoDisponible(
                        CodigoError.de(106, 10),
                        "No se pudo leer el mayor del banco; probá de nuevo en un momento.",
                        REINTENTAR_EN_SEGUNDOS));
        var falta = datos.conContexto(ctx, dsl -> pendientes.pendientes(dsl, moneda));
        return new Salida(
                hoy,
                banco.saldoFinal(),
                FlujoDeCaja.armar(banco.saldoFinal(), banco.movimientos(), falta, hoy, MESES_ADELANTE));
    }

    public record Salida(LocalDate hoy, BigDecimal saldoHoy, FlujoDeCaja.Flujo flujo) {}
}
