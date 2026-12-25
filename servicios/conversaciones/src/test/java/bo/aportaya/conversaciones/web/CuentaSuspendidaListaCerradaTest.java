package bo.aportaya.conversaciones.web;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.web.seguridad.PermitidoEnRestriccion;
import java.util.Arrays;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.web.bind.annotation.RestController;

/**
 * CU-134 (D-6) · las operaciones de este servicio que puede usar una cuenta suspendida, una por una. Todas de soporte. Abrir otra obliga a
 * escribirla aca: la guardia le niega con AP-SEG-02 toda la que no este.
 */
class CuentaSuspendidaListaCerradaTest {

    @Test
    @DisplayName("limite: la lista de lo que puede hacer una cuenta suspendida es exactamente esta")
    void listaCerrada() throws ClassNotFoundException {
        // Con el perfil de pruebas: asi se ven tambien los controladores que solo existen ahi.
        var entorno = new StandardEnvironment();
        entorno.setActiveProfiles("test");
        var buscador = new ClassPathScanningCandidateComponentProvider(false, entorno);
        buscador.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        var controladores = buscador.findCandidateComponents("bo.aportaya.conversaciones");
        assertThat(controladores).isNotEmpty();

        var abiertas = new TreeSet<String>();
        for (var c : controladores) {
            Class<?> clase = Class.forName(c.getBeanClassName());
            assertThat(clase.isAnnotationPresent(PermitidoEnRestriccion.class))
                    .as("nunca un controlador entero: %s", clase.getSimpleName())
                    .isFalse();
            Arrays.stream(clase.getMethods())
                    .filter(m -> m.isAnnotationPresent(PermitidoEnRestriccion.class))
                    .forEach(m -> abiertas.add(m.getName()));
        }

        assertThat(abiertas)
                .containsExactlyInAnyOrder(
                        "abrirTicket",
                        "consultarAtencion",
                        "emitirBoletoDeSoporte",
                        "escribirEnMiTicket",
                        "listarMensajesDeMiTicket",
                        "listarMisTickets",
                        "marcarLeidoMiTicket",
                        "verAdjuntoDeMiTicket",
                        "verMiTicket");
    }
}
