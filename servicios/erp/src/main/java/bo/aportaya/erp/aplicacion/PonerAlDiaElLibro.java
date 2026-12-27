package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.dominio.HechoContable;
import bo.aportaya.erp.infraestructura.HechosPorInformarRepositorio;
import bo.aportaya.erp.infraestructura.HechosPorInformarRepositorio.Falta;
import bo.aportaya.erp.infraestructura.HechosPorInformarRepositorio.Pendiente;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Informa al libro lo aprobado, pagado, abierto y cobrado antes de que el ERP informara (ADR-096), y cuenta lo que falta.
 * Se puede repetir: mira que falta y agrega solo eso, y la base no deja informar dos veces el mismo hecho (R-CTB-53).
 */
@Service
public class PonerAlDiaElLibro {

    private final Datos datos;
    private final HechosPorInformarRepositorio hechos;
    private final Outbox outbox;

    public PonerAlDiaElLibro(Datos datos, HechosPorInformarRepositorio hechos, Outbox outbox) {
        this.datos = datos;
        this.hechos = hechos;
        this.outbox = outbox;
    }

    @Transactional(readOnly = true)
    public List<Pendiente> sinInformar(Optional<Pendiente> despuesDe, int limite, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> hechos.sinInformar(dsl, despuesDe, limite));
    }

    /** Un documento por transaccion: uno que falla no arrastra a los demas. {@code false} si ya no corresponde. */
    @Transactional
    public boolean informar(Pendiente pendiente, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var vigente = hechos.bloqueado(dsl, pendiente).filter(p -> p.fecha().isPresent());
            vigente.ifPresent(p -> InformarAlLibro.informar(
                    outbox,
                    dsl,
                    new HechoContable(
                            p.hecho(),
                            p.id(),
                            p.fecha().orElseThrow(),
                            Moneda.valueOf(p.moneda()),
                            Map.of(HechoContable.TOTAL, p.monto()),
                            p.centroCostoId(),
                            p.cuentaGastoId(),
                            p.procedencia()),
                    ctx));
            return vigente.isPresent();
        });
    }

    /** Lo publicado hace {@code dias} o mas que el libro no asento vuelve a salir, antes de que el tema lo descarte. */
    @Transactional
    public int reenviar(int dias, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> hechos.reenviar(dsl, dias));
    }

    @Transactional(readOnly = true)
    public Control controlar(ContextoSesion ctx) {
        return datos.conContexto(
                ctx,
                dsl -> new Control(
                        hechos.cuantosSinInformar(dsl), hechos.sinAsiento(dsl), hechos.revertidosEnElLibro(dsl)));
    }

    public record Control(List<Falta> sinInformar, List<Falta> sinAsiento, List<Falta> revertidosEnElLibro) {}
}
