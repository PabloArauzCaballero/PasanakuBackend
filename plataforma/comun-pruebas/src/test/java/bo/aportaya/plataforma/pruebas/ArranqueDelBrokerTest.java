package bo.aportaya.plataforma.pruebas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.dockerjava.api.command.InspectContainerResponse;
import com.github.dockerjava.api.exception.NotFoundException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.kafka.KafkaContainer;

/** El broker de las pruebas: no ejecuta su guion a medio copiar, y uno que fallo no deja restos. */
class ArranqueDelBrokerTest {

    private static final String IMAGEN = "apache/kafka:3.8.1";

    @Test
    @DisplayName("limite: mirando sin pausa mientras se copia el guion, el broker arranca igual")
    void noEjecutaElGuionAMedias() {
        // Sin la pausa de 0,1 s la ventana deja de ser casualidad: con el `KafkaContainer` de la biblioteca, este mismo
        // ensayo sale con 126 y «Text file busy».
        KafkaContainer broker = new KafkaDePrueba(IMAGEN);
        String[] orden = broker.getCommandParts();
        assertThat(orden[2]).contains("sleep 0.1");
        orden[2] = orden[2].replace("sleep 0.1", ":");
        broker.setCommandParts(orden);
        try {
            broker.start();
            assertThat(broker.isRunning()).isTrue();
        } finally {
            broker.stop();
        }
    }

    @Test
    @DisplayName(
            "invalido: si el guion no se pudo copiar no se copia la marca, no queda contenedor suelto y otro broker arranca")
    void unFalloNoSeHereda() {
        List<String> copiados = new ArrayList<>();
        List<String> contenedores = new ArrayList<>();
        KafkaContainer roto = new KafkaDePrueba(IMAGEN) {
            @Override
            protected void containerIsStarting(InspectContainerResponse contenedor) {
                contenedores.add(contenedor.getId());
                super.containerIsStarting(contenedor);
            }

            @Override
            public void copyFileToContainer(Transferable contenido, String destino) {
                copiados.add(destino);
                throw new IllegalStateException("copia cortada a proposito");
            }
        };

        assertThatThrownBy(roto::start).hasStackTraceContaining("copia cortada a proposito");

        assertThat(copiados).containsOnly("/tmp/testcontainers_start.sh");
        var docker = DockerClientFactory.lazyClient();
        assertThat(contenedores).isNotEmpty().allSatisfy(id -> assertThatThrownBy(
                        () -> docker.inspectContainerCmd(id).exec())
                .isInstanceOf(NotFoundException.class));
        assertThat(BaseDePrueba.kafka().isRunning()).isTrue();
    }
}
