package bo.aportaya.publicidad;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import javax.sql.DataSource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * Las dos conexiones de las pruebas de integracion. {@link #servicio()} es la del codigo bajo prueba y corre con el rol
 * REAL de produccion ({@code svc_publicidad}): las politicas de fila y los GRANT valen igual que desplegado. Con el dueno
 * de la base (superusuario) no rigen, y por eso nadie vio que un participante no podia comprar (E3, hallazgo F3).
 * {@link #dueno()} es solo para sembrar fixturas y mirar el resultado.
 */
public final class ComoElServicio {

    private ComoElServicio() {}

    public static DataSource servicio() {
        var c = BaseDePrueba.contenedor();
        String url = c.getJdbcUrl();
        String union = url.contains("?") ? "&" : "?";
        return new DriverManagerDataSource(
                url + union + "options=-c%20role=svc_publicidad", c.getUsername(), c.getPassword());
    }

    public static DataSource dueno() {
        var c = BaseDePrueba.contenedor();
        return new DriverManagerDataSource(c.getJdbcUrl(), c.getUsername(), c.getPassword());
    }
}
