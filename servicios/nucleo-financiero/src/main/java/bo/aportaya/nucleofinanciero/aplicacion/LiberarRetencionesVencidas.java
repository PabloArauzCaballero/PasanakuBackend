package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.LiberacionAlVencer;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RetencionesVencidasRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RetencionesVencidasRepositorio.Atrasadas;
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
    static final int TOPE = 200;

    private static final int TANDA = 50;
    private static final Duration MARGEN = Duration.ofMinutes(10);

    private final Datos datos;
    private final TransactionTemplate escritura;
    private final TransactionTemplate lectura;
    private final RetencionesVencidasRepositorio vencidas;
    private final CuentaBilleteraRepositorio cuentas;
    private final CU13RetenerSaldo retenciones;
    private final Reloj reloj;
    private final List<String> motivos = LiberacionAlVencer.motivos();

    public LiberarRetencionesVencidas(
            Datos datos,
            PlatformTransactionManager transacciones,
            RetencionesVencidasRepositorio vencidas,
            CuentaBilleteraRepositorio cuentas,
            CU13RetenerSaldo retenciones,
            Reloj reloj) {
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
        OffsetDateTime ahora = ahora();
        int liberadas = 0;
        int fallidas = 0;
        Optional<Vencida> ultima = Optional.empty();
        List<Vencida> tanda;
        do {
            Optional<Vencida> desde = ultima;
            tanda = lectura.execute(
                    t -> datos.conContexto(sistema, dsl -> vencidas.siguientes(dsl, ahora, motivos, desde, TANDA)));
            for (Vencida v : tanda) {
                ultima = Optional.of(v);
                try {
                    if (Boolean.TRUE.equals(escritura.execute(t -> liberar(v, ahora, sistema)))) {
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
        } while (tanda.size() == TANDA && liberadas < TOPE);
        return new Corrida(liberadas, fallidas);
    }

    /** Falso si en el medio se pago, se cancelo, se confirmo la entrega o la libero otra replica. */
    private boolean liberar(Vencida v, OffsetDateTime ahora, ContextoSesion sistema) {
        return datos.conContexto(sistema, dsl -> {
            cuentas.bloquear(dsl, v.cuentaId());
            if (!vencidas.tomar(dsl, v.id(), ahora, motivos)) {
                return false;
            }
            retenciones.liberarDentroDe(dsl, v.id(), sistema);
            return true;
        });
    }

    public Atrasadas atrasadas(ContextoSesion sistema) {
        OffsetDateTime antesDe = ahora().minus(MARGEN);
        return lectura.execute(t -> datos.conContexto(sistema, dsl -> vencidas.contar(dsl, antesDe, motivos)));
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    public record Corrida(int liberadas, int fallidas) {}
}
