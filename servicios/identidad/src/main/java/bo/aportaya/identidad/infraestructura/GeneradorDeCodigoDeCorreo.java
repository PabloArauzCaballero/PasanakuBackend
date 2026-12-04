package bo.aportaya.identidad.infraestructura;

/**
 * De donde sale el codigo de seis digitos que confirma el correo del alta.
 *
 * <p>En produccion es siempre {@link CodigoDeCorreoAleatorio}. Solo en los perfiles {@code local} y {@code test}
 * (TEST corre con {@code local}, ver {@code despliegue/TEST.md}) y solo si el entorno define
 * {@code aportaya.verificacion-correo.codigo-fijo}, es {@link CodigoDeCorreoFijo}: decision de Pablo del
 * 2026-12-04 (P2) para probar el alta en TEST con cualquier correo. Ver {@link ConfiguracionDeCodigoDeCorreo}.
 */
public interface GeneradorDeCodigoDeCorreo {

    /** Un codigo nuevo de seis digitos. Nunca se loguea ni se devuelve en una respuesta: solo viaja por correo. */
    String nuevo();
}
