package bo.aportaya.plataforma.pruebas;

import com.github.dockerjava.api.command.InspectContainerResponse;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.kafka.KafkaContainer;

/**
 * El broker de Kafka de las pruebas, sin la carrera de arranque de Testcontainers.
 *
 * <p>{@code KafkaContainer} arranca el contenedor con «esperá a que EXISTA el guion y ejecutalo», y recien despues le
 * copia el guion. Un archivo existe antes de terminar de escribirse: si el contenedor mira en ese instante, lo ejecuta
 * con la escritura abierta, el nucleo contesta {@code Text file busy} y sale con 126 (testcontainers-java #11682; la
 * orden es la misma en 1.21.4 y en 2.0.5). Aca se espera una marca que se copia cuando el guion ya esta cerrado.
 */
public class KafkaDePrueba extends KafkaContainer {

    private static final String GUION = "/tmp/testcontainers_start.sh";
    private static final String GUION_COMPLETO = "/tmp/testcontainers_start.completo";

    public KafkaDePrueba(String imagen) {
        super(imagen);
        withCommand("sh", "-c", "while [ ! -f " + GUION_COMPLETO + " ]; do sleep 0.1; done; " + GUION);
    }

    @Override
    protected void containerIsStarting(InspectContainerResponse contenedor) {
        super.containerIsStarting(contenedor);
        copyFileToContainer(Transferable.of("completo"), GUION_COMPLETO);
    }
}
