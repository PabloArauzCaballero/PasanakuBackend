package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.dominio.LigaduraDeCuenta;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio.Cuenta;
import bo.aportaya.entregas.infraestructura.PedidoDeRevision;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.text.Normalizer;
import java.util.Locale;

/**
 * CU-18 · la cuenta se busca por su numero, pero es la misma solo si tambien coinciden el banco, el tipo y la moneda. Con otros datos no
 * se devuelve la que ya esta ni se cambia: la plata iria a un banco distinto del que la persona ve. La excepcion es una RECHAZADA, que
 * no recibe plata: volver a registrarla con otros datos es corregirla, y va a revision.
 */
final class CuentaYaRegistrada {

    private CuentaYaRegistrada() {}

    static boolean rechazada(Cuenta previa) {
        return "RECHAZADA".equals(previa.estadoVerificacion());
    }

    /**
     * AP-CU18-18: la revision se pide con lo que la persona confirmo para ESTE rechazo. Si la rechazaron entre que se preparo y se
     * registra, la confirmacion era de otra cosa, o no la hubo.
     */
    static void exigirConfirmada(Cuenta rechazada, String claveConfirmada) {
        if (!LigaduraDeCuenta.claveDeRevision(rechazada.verificacionRef()).equals(claveConfirmada)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(18, 18),
                    "La cuenta cambio mientras la registrabas. Volve a confirmarla. No se cambio nada.");
        }
    }

    /** AP-CU18-19, salvo que este rechazada. */
    static void exigirMismosDatosOCorregible(Cuenta previa, EntradaRegistro entrada) {
        if (!rechazada(previa)) {
            exigirMismosDatos(previa, entrada);
        }
    }

    /** AP-CU18-19. */
    static void exigirMismosDatos(Cuenta previa, EntradaRegistro entrada) {
        if (!mismosDatos(previa, entrada)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(18, 19),
                    "Ya registraste ese numero con otro banco, tipo de cuenta o moneda. No se cambio nada: usa los datos que"
                            + " registraste u otra cuenta. Si la rechazamos, vas a poder corregirla.");
        }
    }

    /** Con que datos queda: los registrados si son los mismos (no se reescriben por una mayuscula); si no, los corregidos. */
    static PedidoDeRevision.Datos conQueDatos(Cuenta previa, EntradaRegistro entrada) {
        return mismosDatos(previa, entrada)
                ? PedidoDeRevision.Datos.de(previa)
                : new PedidoDeRevision.Datos(entrada.entidadFinanciera(), entrada.tipoCuenta(), entrada.moneda());
    }

    private static boolean mismosDatos(Cuenta previa, EntradaRegistro entrada) {
        return comparable(previa.entidad()).equals(comparable(entrada.entidadFinanciera()))
                && previa.tipo().equals(entrada.tipoCuenta())
                && previa.moneda().equals(entrada.moneda());
    }

    /** El banco se escribe a mano: mayusculas, tildes, letras de ancho completo y espacios, tambien el duro, no lo hacen otro. */
    private static String comparable(String banco) {
        String plano = Normalizer.normalize(banco, Normalizer.Form.NFKC);
        return Normalizer.normalize(plano, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .strip()
                .replaceAll("\\s+", " ");
    }
}
