package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.LiberacionAlVencer;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RetencionesVencidasRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RetencionesVencidasRepositorio.Atrasadas;
import bo.aportaya.nucleofinanciero.infraestructura.RetencionesVencidasRepositorio.Corte;
import bo.aportaya.nucleofinanciero.infraestructura.RetencionesVencidasRepositorio.Vencida;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-13 5a (condicion 250) · el saldo apartado vuelve a la persona cuando vence. Cada retencion va en su propia transaccion, con el
 * cierre y el aviso de siempre ({@link CU13RetenerSaldo#liberarDentroDe}): una que falla no frena a las demas, y repetirlo o
 * correrlo en dos replicas a la vez no libera dos veces.
 */
@Service
public class LiberarRetencionesVencidas {

    private static final Logger BITACORA = LoggerFactory.getLogger(LiberarRetencionesVencidas.class);

    /** Lo acumulado sale de a tandas, no todo de golpe. */
    private static final int POR_CORRIDA = 200;

    private static final int TANDA = 50;
    /** La que vencio recien no es un problema: la corrida siguiente la suelta. */
    private static final Duration ATRASO = Duration.ofMinutes(10);

    /** Lo minimo que espera la de una compra: publicidad reintenta sin limite, y como mucho cada media hora. */
    static final Duration MARGEN_MINIMO = Duration.ofHours(1);

    private final Datos datos;
    private final TransactionTemplate escritura;
    private final TransactionTemplate lectura;
    private final RetencionesVencidasRepositorio vencidas;
    private final CuentaBilleteraRepositorio cuentas;
    private final CU13RetenerSaldo retenciones;
    private final Reloj reloj;
    private final Duration margenDeCompra;
    private final List<String> motivos = LiberacionAlVencer.motivos();

    public LiberarRetencionesVencidas(
            Datos datos,
            PlatformTransactionManager transacciones,
            RetencionesVencidasRepositorio vencidas,
            CuentaBilleteraRepositorio cuentas,
            CU13RetenerSaldo retenciones,
            Reloj reloj,
            @Value("${aportaya.retencion.vencimiento.margen}") Duration margenDeCompra) {
        if (margenDeCompra.compareTo(MARGEN_MINIMO) < 0) {
            throw new IllegalStateException(
                    "aportaya.retencion.vencimiento.margen no puede ser menor que " + MARGEN_MINIMO);
        }
        this.margenDeCompra = margenDeCompra;
        this.datos = datos;
        this.escritura = new TransactionTemplate(transacciones);
        this.lectura = new TransactionTemplate(transacciones);
        this.lectura.setReadOnly(true);
        this.vencidas = vencidas;
        this.cuentas = cuentas;
        this.retenciones = retenciones;
        this.reloj = reloj;
    }

    public Corrida correr(ContextoSesion sistema) {
        Corte corte = corte(Duration.ZERO);
        int liberadas = 0;
        int fallidas = 0;
        Optional<Vencida> ultima = Optional.empty();
        List<Vencida> tanda;
        do {
            Optional<Vencida> desde = ultima;
            tanda = lectura.execute(
                    t -> datos.conContexto(sistema, dsl -> vencidas.siguientes(dsl, corte, motivos, desde, TANDA)));
            for (Vencida v : tanda) {
                ultima = Optional.of(v);
                try {
                    if (Boolean.TRUE.equals(escritura.execute(t -> liberar(v, corte, sistema)))) {
                        liberadas++;
                    }
                } catch (RuntimeException fallo) {
                    // Solo el identificador y la clase del fallo: el mensaje puede traer un importe (regla 90.2.1).
                    fallidas++;
                    BITACORA.warn(
                            "CU-13 vencimiento · retencion {} no se pudo liberar: {}",
                            v.id(),
                            fallo instanceof ErrorDeNegocio e
                                    ? e.codigo().valor()
                                    : fallo.getClass().getSimpleName());
                }
            }
        } while (tanda.size() == TANDA && liberadas < POR_CORRIDA);
        return new Corrida(liberadas, fallidas);
    }

    /** Falso si en el medio se pago, se cancelo, se confirmo la entrega o la libero otra replica. */
    private boolean liberar(Vencida v, Corte corte, ContextoSesion sistema) {
        return datos.conContexto(sistema, dsl -> {
            cuentas.bloquear(dsl, v.cuentaId());
            if (!vencidas.tomar(dsl, v.id(), corte, motivos)) {
                return false;
            }
            retenciones.liberarDentroDe(dsl, v.id(), sistema);
            return true;
        });
    }

    public Atrasadas atrasadas(ContextoSesion sistema) {
        Corte corte = corte(ATRASO);
        return lectura.execute(t -> datos.conContexto(sistema, dsl -> vencidas.contar(dsl, corte, motivos)));
    }

    private Corte corte(Duration atraso) {
        OffsetDateTime hasta = reloj.ahora().atOffset(ZoneOffset.UTC).minus(atraso);
        return new Corte(hasta.minus(margenDeCompra), hasta);
    }

    public record Corrida(int liberadas, int fallidas) {}
}
