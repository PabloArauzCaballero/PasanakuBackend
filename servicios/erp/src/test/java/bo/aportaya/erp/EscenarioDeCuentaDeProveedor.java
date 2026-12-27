package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU102CuentaDeProveedor;
import bo.aportaya.erp.dominio.CuentaBancaria;
import bo.aportaya.erp.infraestructura.CuentasDeProveedorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;

/** Lo que comparten las pruebas de la cuenta bancaria de un proveedor (R-CTB-60), con {@code svc_erp}. Valores sinteticos. */
abstract class EscenarioDeCuentaDeProveedor extends EscenarioDeAnulacion {

    protected static final String LLAVE = "llave-de-prueba-de-cuentas-de-proveedor-0001";
    protected static final String NUMERO = "10009998887777";
    protected static final CuentaBancaria.Datos BANCO =
            new CuentaBancaria.Datos("Banco de Prueba", "CORRIENTE", "BOB", "Alta de la cuenta");

    protected final CU102CuentaDeProveedor cuentas = caso(LLAVE, "PT24H");

    protected static CU102CuentaDeProveedor caso(String llave, String espera) {
        return new CU102CuentaDeProveedor(
                new Datos(dsl), new CuentasDeProveedorRepositorio(), Reloj.delSistema(), llave, 1, espera);
    }

    protected static <T> T conSuRol(Callable<T> accion) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_erp");
            try {
                return accion.call();
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
    }

    protected UUID proponer(String numero, ContextoSesion quien) {
        return conSuRol(() -> cuentas.proponer(proveedor, BANCO, numero, quien));
    }

    protected void responder(UUID cuenta, boolean confirmar, ContextoSesion quien) {
        conSuRol(() -> {
            cuentas.resolver(proveedor, cuenta, confirmar, quien);
            return null;
        });
    }

    protected List<CuentaBancaria> lista(ContextoSesion quien) {
        return conSuRol(() -> cuentas.consultar(proveedor, quien));
    }

    protected void pasoLaEspera(UUID cuenta) {
        transaccionDelDueno.executeWithoutResult(t -> {
            dslFixtura.execute("SET LOCAL session_replication_role = replica");
            dslFixtura.execute(
                    """
                    UPDATE erp.resolucion_de_cuenta_de_proveedor
                       SET resuelta_en = resuelta_en - interval '25 hours', pagable_desde = pagable_desde - interval '25 hours'
                     WHERE cuenta_de_proveedor_id = ?
                    """,
                    cuenta);
        });
    }

    protected static void rechazaCon(String codigo, ThrowingCallable accion) {
        assertThatThrownBy(accion).isInstanceOf(ErrorDeNegocio.class).satisfies(e -> assertThat(
                        ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo(codigo));
    }
}
