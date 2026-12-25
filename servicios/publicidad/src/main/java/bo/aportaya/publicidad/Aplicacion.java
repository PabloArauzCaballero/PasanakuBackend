package bo.aportaya.publicidad;

import bo.aportaya.plataforma.archivos.ConfiguracionDeArchivos;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * El punto de arranque de publicidad. No tiene logica: si aparece un if sobre una
 * regla del pasanaku aca, esta mal ubicado — va a aplicacion/.
 *
 * La configuracion se valida al arrancar: si falta una clave, el proceso NO levanta
 * y dice cual (docs/planes/01 §0.7).
 */
// Tiene su propio adaptador (AlmacenDelSocioPorMinio), que admite arrancar sin almacen; de comun-archivos usa solo la
// comprobacion de su cuenta.
@SpringBootApplication(exclude = ConfiguracionDeArchivos.class)
@ConfigurationPropertiesScan
public class Aplicacion {

    public static void main(String[] argumentos) {
        SpringApplication.run(Aplicacion.class, argumentos);
    }
}
