package bo.aportaya.plataforma.pruebas;

import com.zaxxer.hikari.HikariDataSource;

/**
 * La conexion de {@link ComoElServicio#conRol(String)} detras del grupo de conexiones que usa el servicio desplegado, para
 * las pruebas en que el grupo cambia el resultado: descarta la conexion que se corta y responde el mismo desde entonces.
 */
public final class GrupoComoElServicio {

    private GrupoComoElServicio() {}

    /** @param alConectar sentencia para cada conexion nueva, o {@code null}. Quien lo pide lo cierra. */
    public static HikariDataSource conRol(String rol, int maximo, String alConectar) {
        var grupo = new HikariDataSource();
        grupo.setDataSource(ComoElServicio.conRol(rol));
        grupo.setMaximumPoolSize(maximo);
        grupo.setConnectionInitSql(alConectar);
        return grupo;
    }
}
