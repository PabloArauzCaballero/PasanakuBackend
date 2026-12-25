package bo.aportaya.plataforma.mensajeria.hilos;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.util.List;

/** Lo que un servicio real declara en su {@code application.yml}. */
final class PropiedadesDeEnsayo {

    private PropiedadesDeEnsayo() {}

    static List<String> de(String brokers) {
        var base = BaseDePrueba.contenedor();
        return List.of(
                "spring.datasource.url=" + base.getJdbcUrl(),
                "spring.datasource.username=" + base.getUsername(),
                "spring.datasource.password=" + base.getPassword(),
                "spring.kafka.bootstrap-servers=" + brokers,
                "spring.kafka.consumer.auto-offset-reset=earliest",
                "aportaya.esquema=nucleo_financiero",
                "aportaya.outbox.habilitado=true", // comun-pruebas lo apaga por omision
                "aportaya.outbox.intervalo=PT0.5S",
                "management.endpoint.health.probes.enabled=true");
    }
}
