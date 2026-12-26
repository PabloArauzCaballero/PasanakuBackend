package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.aplicacion.ResueltoAFavor.Origen;
import bo.aportaya.garantia.infraestructura.AtrasosDesestimadosRepositorio;
import bo.aportaya.garantia.infraestructura.AtrasosDesestimadosRepositorio.SinAvisar;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Publica {@code garantia.atraso_desestimado} de los descargos y apelaciones que se aceptaron antes de que existiera ese
 * aviso: a esas personas se les seguia cobrando el recargo. Una transaccion por expediente; la marca impide el segundo aviso.
 */
@Service
public class AvisarAtrasosDesestimados {

    private static final Logger LOG = LoggerFactory.getLogger(AvisarAtrasosDesestimados.class);
    private static final UUID DESDE_EL_PRINCIPIO = new UUID(0, 0);
    private static final int TANDA = 200;

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final AtrasosDesestimadosRepositorio desestimados;
    private final ExpedienteRepositorio expedientes;
    private final ResueltoAFavor aFavor;

    public AvisarAtrasosDesestimados(
            Datos datos,
            TransactionTemplate transaccion,
            AtrasosDesestimadosRepositorio desestimados,
            ExpedienteRepositorio expedientes,
            Outbox outbox) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.desestimados = desestimados;
        this.expedientes = expedientes;
        this.aFavor = new ResueltoAFavor(outbox);
    }

    /** Cuantos se avisaron en esta vuelta. */
    public int correr(ContextoSesion ctx) {
        int avisados = 0;
        UUID ultimo = DESDE_EL_PRINCIPIO;
        List<SinAvisar> pagina;
        do {
            UUID desde = ultimo;
            pagina = transaccion.execute(t -> datos.conContexto(ctx, dsl -> desestimados.sinAvisar(dsl, desde, TANDA)));
            for (SinAvisar s : pagina) {
                ultimo = s.expedienteId();
                try {
                    avisados += transaccion.execute(t -> datos.conContexto(ctx, dsl -> {
                                var e = expedientes
                                        .bloquear(dsl, s.expedienteId())
                                        .orElseThrow();
                                return aFavor.avisar(dsl, e, s.porDescargo() ? Origen.DESCARGO : Origen.APELACION, ctx);
                            }))
                            ? 1
                            : 0;
                } catch (RuntimeException fallo) {
                    LOG.warn(
                            "expediente {}: no se pudo avisar que se desestimo ({})",
                            s.expedienteId(),
                            fallo.getClass().getSimpleName());
                }
            }
        } while (pagina.size() == TANDA);
        return avisados;
    }
}
