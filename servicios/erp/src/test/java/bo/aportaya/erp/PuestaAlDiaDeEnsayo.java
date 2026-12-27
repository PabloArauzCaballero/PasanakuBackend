package bo.aportaya.erp;

import bo.aportaya.erp.aplicacion.PonerAlDiaElLibro;
import bo.aportaya.erp.infraestructura.HechosPorInformarRepositorio;
import bo.aportaya.erp.infraestructura.HechosPorInformarRepositorio.Pendiente;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.List;
import java.util.Optional;
import org.springframework.transaction.support.TransactionTemplate;

/** En el servicio la transaccion la abre Spring; aca, la prueba, y con el rol del servicio. */
final class PuestaAlDiaDeEnsayo extends PonerAlDiaElLibro {

    private final TransactionTemplate transaccion = BaseDeErp.transaccion;

    PuestaAlDiaDeEnsayo() {
        super(new Datos(BaseDeErp.dsl), new HechosPorInformarRepositorio(), new Outbox("erp"));
    }

    @Override
    public List<Pendiente> sinInformar(Optional<Pendiente> despuesDe, int limite, ContextoSesion ctx) {
        return transaccion.execute(t -> super.sinInformar(despuesDe, limite, ctx));
    }

    @Override
    public boolean informar(Pendiente pendiente, ContextoSesion ctx) {
        return Boolean.TRUE.equals(transaccion.execute(t -> super.informar(pendiente, ctx)));
    }

    @Override
    public int reenviar(int dias, ContextoSesion ctx) {
        return transaccion.execute(t -> super.reenviar(dias, ctx));
    }

    @Override
    public Control controlar(ContextoSesion ctx) {
        return transaccion.execute(t -> super.controlar(ctx));
    }
}
