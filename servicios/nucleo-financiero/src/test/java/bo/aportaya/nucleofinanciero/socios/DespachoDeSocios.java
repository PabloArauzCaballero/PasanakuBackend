package bo.aportaya.nucleofinanciero.socios;

import bo.aportaya.nucleofinanciero.aplicacion.CU11InstruirRetiro;
import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.FrenoDelNegocio;
import bo.aportaya.nucleofinanciero.aplicacion.RetirosConProveedor;
import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRetiros;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRetiroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.TransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

/** El despacho armado como en produccion, para las pruebas del retiro de un negocio. */
final class DespachoDeSocios {

    private DespachoDeSocios() {}

    /** El despacho con sus transacciones, como lo arma Spring. */
    static RetirosConProveedor despacho(CU11RetirarSaldo retiros, ProveedorDeRetiros banco, FrenoDelNegocio frenos) {
        return new RetirosConProveedor(
                transaccional(new CU11InstruirRetiro(
                        new Datos(BaseDeSocios.dsl), new OrdenRetiroRepositorio(), frenos, Reloj.delSistema())),
                transaccional(retiros),
                banco,
                null,
                frenos);
    }

    @SuppressWarnings("unchecked")
    private static <T> T transaccional(T casoDeUso) {
        var fabrica = new ProxyFactory(casoDeUso);
        fabrica.setProxyTargetClass(true);
        fabrica.addAdvice(new TransactionInterceptor(
                (TransactionManager) BaseDeSocios.transaccion.getTransactionManager(),
                new AnnotationTransactionAttributeSource()));
        return (T) fabrica.getProxy();
    }
}
