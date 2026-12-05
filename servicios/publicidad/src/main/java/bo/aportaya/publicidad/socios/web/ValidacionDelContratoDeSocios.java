package bo.aportaya.publicidad.socios.web;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.constraints.Size;
import java.net.URI;
import org.hibernate.validator.HibernateValidatorConfiguration;
import org.springframework.boot.autoconfigure.validation.ValidationConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Brecha L1-B12: {@code publicidad.yaml} 1.4.0 (congelado) declara {@code format: uri} con {@code maxLength} y el
 * generador pone {@code @Size} sobre un {@link URI} ({@code EntradaPerfilDelSocio.logoUrl}). Hibernate Validator no
 * trae un validador de {@code @Size} para {@code URI} y respondia 500 a TODO PATCH del perfil. Se registra uno (el largo
 * del texto de la URI) sin tocar el contrato ni los generados. Es {@link WebMvcConfigurer} para que tambien lo levanten
 * los cortes web de las pruebas. Cuando la orquestadora corrija el generador, esto se retira.
 */
@Configuration(proxyBeanMethods = false)
public class ValidacionDelContratoDeSocios implements WebMvcConfigurer {

    @Bean
    static ValidationConfigurationCustomizer tamanoDeUri() {
        return configuracion -> {
            if (configuracion instanceof HibernateValidatorConfiguration hibernate) {
                var mapeo = hibernate.createConstraintMapping();
                mapeo.constraintDefinition(Size.class)
                        .includeExistingValidators(true)
                        .validatedBy(TamanoDeUri.class);
                hibernate.addMapping(mapeo);
            }
        };
    }

    /** {@code @Size} sobre una URI: el largo de su texto; null es valido (lo decide {@code @NotNull} si aplica). */
    public static class TamanoDeUri implements ConstraintValidator<Size, URI> {

        private int minimo;
        private int maximo;

        @Override
        public void initialize(Size tamano) {
            this.minimo = tamano.min();
            this.maximo = tamano.max();
        }

        @Override
        public boolean isValid(URI valor, ConstraintValidatorContext contexto) {
            if (valor == null) {
                return true;
            }
            int largo = valor.toString().length();
            return largo >= minimo && largo <= maximo;
        }
    }
}
