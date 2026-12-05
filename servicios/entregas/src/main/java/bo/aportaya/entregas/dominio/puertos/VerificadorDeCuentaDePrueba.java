package bo.aportaya.entregas.dominio.puertos;

/**
 * La validacion SIMULADA de una cuenta de cobro, que solo existe en ambientes de prueba (CORR-A H2, D3 de Pablo).
 *
 * <p>No hay verificador real de titularidad (F3.L2.M03): en produccion la cuenta la decide un operador (P-25). En TEST
 * la app tiene que poder recorrer «registro mi cuenta, la valido, la veo enmascarada» sin backoffice; este puerto es el
 * doble de ese verificador. Decide SOLO con el numero enmascarado (los ultimos cuatro digitos): el numero en claro nunca
 * vuelve a salir de la base.
 */
public interface VerificadorDeCuentaDePrueba {

    /** {@code VERIFICADA} o {@code RECHAZADA}. */
    String decidir(String numeroEnmascarado);
}
