package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio.Cuenta;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.text.Normalizer;
import java.util.Locale;

/**
 * CU-18 · la cuenta se busca por su numero, pero es la misma solo si tambien coinciden el banco, el tipo y la moneda. Con otros datos no
 * se devuelve la que ya esta ni se cambia: la plata iria a un banco distinto del que la persona ve.
 */
final class CuentaYaRegistrada {

    private CuentaYaRegistrada() {}

    /** AP-CU18-19. */
    static void exigirMismosDatos(Cuenta previa, EntradaRegistro entrada) {
        if (!comparable(previa.entidad()).equals(comparable(entrada.entidadFinanciera()))
                || !previa.tipo().equals(entrada.tipoCuenta())
                || !previa.moneda().equals(entrada.moneda())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(18, 19),
                    "Ya registraste ese numero con otro banco, tipo de cuenta o moneda. No se cambio nada: revisa los datos.");
        }
    }

    /** El banco se escribe a mano: mayusculas, tildes y espacios no lo hacen otro. */
    private static String comparable(String banco) {
        return Normalizer.normalize(banco, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .strip()
                .replaceAll("\\s+", " ");
    }
}
