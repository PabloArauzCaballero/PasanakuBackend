package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.MiRetiro;
import bo.aportaya.nucleofinanciero.infraestructura.ColaDeRetirosRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.MisRetirosRepositorio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.AccesoDeSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.RolDelSocio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** CU-149 · para el desembolso de prueba: el retiro de un negocio lo termina quien lo puede pedir, su ADMIN. */
@Service
public class RetiroDeUnNegocio {

    private final Datos datos;
    private final TransactionTemplate lectura;
    private final ColaDeRetirosRepositorio cola;
    private final MisRetirosRepositorio retiros;
    private final AccesoDeSocio acceso;

    public RetiroDeUnNegocio(
            Datos datos,
            PlatformTransactionManager transacciones,
            ColaDeRetirosRepositorio cola,
            MisRetirosRepositorio retiros,
            AccesoDeSocio acceso) {
        this.datos = datos;
        this.lectura = new TransactionTemplate(transacciones);
        this.lectura.setReadOnly(true);
        this.cola = cola;
        this.retiros = retiros;
        this.acceso = acceso;
    }

    /**
     * Falso si la orden no es de un negocio. Si lo es, quien pregunta tiene que ser su ADMIN: se le consulta a publicidad, fuera de
     * la transaccion.
     */
    boolean exigirAdmin(UUID ordenId, ContextoSesion ctx) {
        var negocio = lectura.execute(t -> datos.conContexto(ctx, dsl -> cola.negocioDe(dsl, ordenId)));
        negocio.ifPresent(id -> acceso.exigir(id, ctx, Set.of(RolDelSocio.ADMIN), CodigoError.de(149, 2)));
        return negocio.isPresent();
    }

    /** Ya autorizado por {@link #exigirAdmin}: la fila no es de ninguna persona, se lee como sistema. */
    MiRetiro ver(UUID ordenId, ContextoSesion ctx) {
        return lectura.execute(t -> datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> retiros.ver(dsl, ordenId).orElseThrow())));
    }
}
