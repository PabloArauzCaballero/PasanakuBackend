package bo.aportaya.nucleofinanciero.socios.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CerrarClave;
import bo.aportaya.nucleofinanciero.dominio.CierreDeClave;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Condicion 194 · que paso con un retiro del negocio que no contesto ({@link CerrarClave}). Con el permiso de pedirlo, que se pregunta
 * fuera de la transaccion (invariante 6). No mira la bandera: apagarla no puede dejar a nadie sin saber.
 */
@Service
public class CerrarClaveDeRetiro {

    private final Datos datos;
    private final TransactionTemplate lectura;
    private final AccesoDeSocio acceso;
    private final CuentaBilleteraRepositorio cuentas;
    private final CerrarClave claves;

    public CerrarClaveDeRetiro(
            Datos datos,
            PlatformTransactionManager transacciones,
            AccesoDeSocio acceso,
            CuentaBilleteraRepositorio cuentas,
            CerrarClave claves) {
        this.datos = datos;
        this.lectura = new TransactionTemplate(transacciones);
        this.lectura.setReadOnly(true);
        this.acceso = acceso;
        this.cuentas = cuentas;
        this.claves = claves;
    }

    public CierreDeClave cerrar(UUID socioId, String clave, ContextoSesion ctx) {
        acceso.exigir(socioId, ctx, CU149CuentaDelNegocioDeSocio.SOLO_ADMIN, CodigoError.de(149, 2));
        UUID cuenta = lectura.execute(t -> datos.conContexto(ctx, dsl -> cuentas.deSocio(dsl, socioId, Moneda.BOB)
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(11, 1), "Ese negocio todavia no tiene saldo: no pudo pedir ningun retiro."))));
        return claves.deRetiroDeNegocio(cuenta, clave, ctx);
    }
}
