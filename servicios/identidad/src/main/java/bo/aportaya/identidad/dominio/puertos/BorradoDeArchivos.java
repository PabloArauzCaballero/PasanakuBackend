package bo.aportaya.identidad.dominio.puertos;

/**
 * Borra TODAS las versiones de un archivo y comprueba que no quede ninguna. Repetirlo no falla. Si no puede, lanza: no hay
 * constancia sin esto. {@code AlmacenDeArchivos} solo da de baja, asi que la implementacion real es de plataforma.
 */
public interface BorradoDeArchivos {

    void borrarTodasLasVersiones(String clave);
}
