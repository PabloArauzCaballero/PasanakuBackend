package bo.aportaya.nucleofinanciero.socios;

import bo.aportaya.nucleofinanciero.aplicacion.CU11InstruirRetiro;
import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.FrenoDelNegocio;
import bo.aportaya.nucleofinanciero.aplicacion.LiberarRetiros;
import bo.aportaya.nucleofinanciero.aplicacion.RegistrarDiscrepancia;
import bo.aportaya.nucleofinanciero.aplicacion.RetirosConProveedor;
import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRetiros;
import bo.aportaya.nucleofinanciero.infraestructura.DiscrepanciaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRetiroRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RetirosPendientesRepositorio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.BanderaDeRetirosDeSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.VinculosDelNegocio.Vinculo;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.TransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

/** El despacho armado como en produccion, para las pruebas del retiro de un negocio. */
final class DespachoDeSocios {

    private DespachoDeSocios() {}

    static RetirosConProveedor despacho(CU11RetirarSaldo retiros, ProveedorDeRetiros banco, FrenoDelNegocio frenos) {
        return despacho(retiros, banco, frenos, new BanderaDeRetirosDeSocio(true, "2026-01-01T00:00:00-04:00"));
    }

    /** El despacho con sus transacciones, como lo arma Spring. */
    static RetirosConProveedor despacho(
            CU11RetirarSaldo retiros,
            ProveedorDeRetiros banco,
            FrenoDelNegocio frenos,
            BanderaDeRetirosDeSocio bandera) {
        return new RetirosConProveedor(
                transaccional(new CU11InstruirRetiro(
                        new Datos(BaseDeSocios.dsl),
                        new OrdenRetiroRepositorio(),
                        frenos,
                        new LiberarRetiros(
                                new Datos(BaseDeSocios.dsl),
                                BaseDeSocios.transaccion.getTransactionManager(),
                                new RetirosPendientesRepositorio(),
                                bandera,
                                (negocio, persona) -> Vinculo.NO_SE_SABE,
                                null),
                        Reloj.delSistema())),
                transaccional(retiros),
                banco,
                transaccional(new RegistrarDiscrepancia(
                        new Datos(BaseDeSocios.dsl),
                        new DiscrepanciaRepositorio(),
                        new Outbox("nucleo_financiero"),
                        Reloj.delSistema())),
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
