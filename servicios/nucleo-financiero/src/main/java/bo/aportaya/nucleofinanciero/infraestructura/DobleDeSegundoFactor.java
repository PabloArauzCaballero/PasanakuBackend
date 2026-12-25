package bo.aportaya.nucleofinanciero.infraestructura;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.env.Profiles;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * Cual de los dos {@code SegundoFactor} existe: el doble SOLO en un perfil de prueba y con {@code
 * aportaya.mfa.doble-local=true}; en todo lo demas, el validador real.
 *
 * <p>Antes la frontera era solo el perfil: en {@code local} (el de TEST) sin la bandera quedaba un doble que denegaba
 * siempre y ningun retiro pasaba ni con la evidencia correcta.
 */
class DobleDeSegundoFactor implements Condition {

    @Override
    public boolean matches(ConditionContext contexto, AnnotatedTypeMetadata metadatos) {
        var entorno = contexto.getEnvironment();
        return entorno.acceptsProfiles(Profiles.of(PerfilDePrueba.SI))
                && entorno.getProperty("aportaya.mfa.doble-local", Boolean.class, false);
    }

    /** La negacion exacta: nunca los dos, nunca ninguno. */
    static class Apagado extends DobleDeSegundoFactor {
        @Override
        public boolean matches(ConditionContext contexto, AnnotatedTypeMetadata metadatos) {
            return !super.matches(contexto, metadatos);
        }
    }
}
