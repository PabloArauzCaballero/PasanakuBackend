package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.AporteAlFondo;
import bo.aportaya.garantia.dominio.puertos.SaldoDelFondoEnElMayor;
import bo.aportaya.garantia.infraestructura.ParametrosDelModeloA;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * F3.S3.M1 · cuanto de la cuota va al fondo segun el nivel de puntualidad (parametro del registro, sin valor por
 * defecto) y cuanto tiene el fondo segun el mayor (puerto; vacio = no se pudo verificar, nunca cero).
 */
@Service
@ConditionalOnProperty(name = "aportaya.modelo-a.habilitado", havingValue = "true")
public class AporteAlFondoDelModeloA {

    private final ParametrosDelModeloA parametros;
    private final SaldoDelFondoEnElMayor mayor;

    public AporteAlFondoDelModeloA(ParametrosDelModeloA parametros, SaldoDelFondoEnElMayor mayor) {
        this.parametros = parametros;
        this.mayor = mayor;
    }

    /** Un nivel sin porcentaje registrado se rechaza: no se inventa un valor financiero (regla 97.5.4). */
    public AporteAlFondo calcular(String nivel, Dinero cuota) {
        BigDecimal porcentaje = parametros.porcentajeDelFondoPorNivel().get(nivel);
        if (porcentaje == null) {
            throw new ErrorDeDominio("No hay porcentaje del fondo registrado para el nivel «" + nivel + "».");
        }
        return AporteAlFondo.de(cuota, porcentaje);
    }

    /** El saldo del fondo, leido del mayor. Sin respuesta del mayor no hay saldo: se rechaza, no se asume. */
    public Dinero saldoDelFondo(UUID grupoId, bo.aportaya.plataforma.dominio.Moneda moneda) {
        return mayor.saldoDelFondo(grupoId, moneda)
                .orElseThrow(() -> new ErrorDeDominio("El mayor no pudo informar el saldo del fondo: no se verifica."));
    }
}
