package bo.aportaya.cumplimiento;

import bo.aportaya.plataforma.pruebas.web.ControladorDobladoDeIdempotencia;
import bo.aportaya.plataforma.pruebas.web.PruebaDeIdempotenciaPersistida;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.context.annotation.Import;

/** F1.L5.M09 · todas las mutaciones de cumplimiento con `Idempotency-Key` persistida (ver la clase base). */
@Import(ControladorDobladoDeIdempotencia.ConfiguracionDelDoble.class)
// La clave de la cuenta de servicio no tiene valor por omision; vacia = sin cuenta (como en ArranqueTest).
@org.springframework.test.context.TestPropertySource(properties = "CUMPLIMIENTO_SERVICIO_CLAVE=")
class IdempotenciaPersistidaTest extends PruebaDeIdempotenciaPersistida {

    @BeforeAll
    static void umbrales() {
        SemillaDeUmbrales.encenderLosDelMotor(); // sin perfil local ni test, el servicio los exige al arrancar
    }

    @Override
    protected String esquema() {
        return "cumplimiento";
    }
}
