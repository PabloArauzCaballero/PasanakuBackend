package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.aplicacion.CoberturaAutomatica.CuotaImpaga;
import bo.aportaya.garantia.aplicacion.CoberturaAutomatica.Resultado;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora;
import bo.aportaya.garantia.infraestructura.VencidasSinCubrirRepositorio;
import bo.aportaya.garantia.infraestructura.VencidasSinCubrirRepositorio.Candidata;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * ADR-056 A3 · quien llama a {@link CoberturaAutomatica}: recorre las cuotas impagas, pregunta a {@code aportes} cuanto se
 * debe HOY y si la gracia ya paso, y cubre. Sin respuesta, con un pago en curso o sin saldo pendiente no cubre nada. Una
 * que falla no frena a las demas.
 */
@Service
@ConditionalOnProperty(name = "aportaya.modelo-a.habilitado", havingValue = "true")
public class CoberturaDeLasVencidas {

    private static final Logger LOG = LoggerFactory.getLogger(CoberturaDeLasVencidas.class);
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000f8");
    private static final int TANDA = 200;

    public record Vuelta(int revisadas, int cubiertas, int fallidas) {}

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final VencidasSinCubrirRepositorio vencidas;
    private final ObligacionesEnMora obligaciones;
    private final CoberturaAutomatica cobertura;
    private final Reloj reloj;

    public CoberturaDeLasVencidas(
            Datos datos,
            TransactionTemplate transaccion,
            VencidasSinCubrirRepositorio vencidas,
            ObligacionesEnMora obligaciones,
            CoberturaAutomatica cobertura,
            Reloj reloj) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.vencidas = vencidas;
        this.obligaciones = obligaciones;
        this.cobertura = cobertura;
        this.reloj = reloj;
    }

    public Vuelta cubrirTodas() {
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        UUID ultimo = new UUID(0L, 0L);
        int revisadas = 0;
        int cubiertas = 0;
        int fallidas = 0;
        while (true) {
            UUID desde = ultimo;
            var tanda = transaccion.execute(t -> datos.conContexto(ctx, dsl -> vencidas.despuesDe(dsl, desde, TANDA)));
            for (Candidata c : tanda) {
                revisadas++;
                ultimo = c.registroId();
                try {
                    cubiertas += cubrir(c) ? 1 : 0;
                } catch (RuntimeException fallo) {
                    fallidas++;
                    LOG.warn(
                            "no se pudo cubrir el expediente {}: {}",
                            c.registroId(),
                            fallo.getClass().getSimpleName());
                }
            }
            if (tanda.size() < TANDA) {
                return new Vuelta(revisadas, cubiertas, fallidas);
            }
        }
    }

    private boolean cubrir(Candidata c) {
        var lectura = obligaciones.de(c.obligacionId()).lectura().orElse(null);
        if (lectura == null
                || lectura.pagoEnProceso()
                || !lectura.estaEnMora(reloj.hoy())
                || !lectura.grupoId().equals(c.grupoId())
                || !lectura.participanteId().equals(c.participanteId())) {
            return false;
        }
        return cobertura.cubrir(new CuotaImpaga(
                        c.grupoId(),
                        c.registroId(),
                        c.obligacionId(),
                        c.periodoId(),
                        c.participanteId(),
                        c.usuarioId(),
                        lectura.saldoPendiente(),
                        lectura.finDeGracia(),
                        UUID.randomUUID()))
                == Resultado.CUBIERTA;
    }
}
