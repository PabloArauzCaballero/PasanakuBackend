package bo.aportaya.cumplimiento.cribados.infraestructura;

import bo.aportaya.cumplimiento.cribados.dominio.DocumentosEnKyc;
import bo.aportaya.cumplimiento.cribados.dominio.FuentesDelCribado.NoDisponible;
import bo.aportaya.cumplimiento.cribados.dominio.PersonasDeIdentidad;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Sin adaptador hacia identidad o kyc el cribado de personas falla cerrado: queda pendiente, nunca limpio. */
@Configuration(proxyBeanMethods = false)
public class ConfiguracionDeFuentesDelCribado {

    @Bean
    @ConditionalOnMissingBean
    PersonasDeIdentidad personasDeIdentidad() {
        return new PersonasDeIdentidad() {
            @Override
            public boolean configurada() {
                return false;
            }

            @Override
            public List<Persona> despuesDe(Optional<UUID> ultimo, int limite) {
                throw new NoDisponible("identidad sin configurar");
            }

            @Override
            public List<Persona> de(Collection<UUID> usuarioIds) {
                throw new NoDisponible("identidad sin configurar");
            }
        };
    }

    @Bean
    @ConditionalOnMissingBean
    DocumentosEnKyc documentosEnKyc() {
        return new DocumentosEnKyc() {
            @Override
            public boolean configurado() {
                return false;
            }

            @Override
            public List<Coincidencia> coincidencias(List<DocumentoNormalizado> deLasListas) {
                throw new NoDisponible("kyc sin configurar");
            }

            @Override
            public Set<UUID> sinComparar(Collection<UUID> usuarioIds) {
                throw new NoDisponible("kyc sin configurar");
            }
        };
    }
}
