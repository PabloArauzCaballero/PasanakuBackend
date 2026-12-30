package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.MesDeBancoPropio;
import bo.aportaya.nucleofinanciero.dominio.MovimientoDeBancoPropio;
import bo.aportaya.nucleofinanciero.infraestructura.BancoPropioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lo que erp lee del banco de la empresa, del mayor. Solo {@code SERVICIO_ERP}. */
@Service
public class ConsultarBancoPropio {

    private final Datos datos;
    private final BancoPropioRepositorio banco;
    private final int maximoDeMovimientos;

    public ConsultarBancoPropio(
            Datos datos,
            BancoPropioRepositorio banco,
            @Value("${aportaya.contabilidad.banco-propio.maximo-de-movimientos}") int maximoDeMovimientos) {
        this.datos = datos;
        this.banco = banco;
        this.maximoDeMovimientos = maximoDeMovimientos;
    }

    @Transactional(readOnly = true)
    public Banco de(String moneda, LocalDate desde, LocalDate hasta, ContextoSesion ctx) {
        ReglasDeEjecucion.exigirServicio(ctx, ConsultarLibroDelPeriodo.SERVICIO_ERP, CodigoError.de(100, 8));
        return datos.conContexto(ctx, dsl -> {
            var filas = banco.movimientos(dsl, moneda, desde, hasta, maximoDeMovimientos + 1);
            return new Banco(
                    banco.saldoAntesDe(dsl, moneda, desde),
                    banco.saldoAntesDe(dsl, moneda, hasta.plusDays(1)),
                    filas.stream().limit(maximoDeMovimientos).toList(),
                    filas.size() > maximoDeMovimientos,
                    banco.porMes(dsl, moneda, desde, hasta));
        });
    }

    public record Banco(
            BigDecimal saldoInicial,
            BigDecimal saldoFinal,
            List<MovimientoDeBancoPropio> movimientos,
            boolean truncado,
            List<MesDeBancoPropio> meses) {}
}
