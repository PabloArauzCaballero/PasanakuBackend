package bo.aportaya.conversaciones.web.tiempo_real;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * El handshake del socket no pasa por un controlador, asi que {@code @Publico} no lo puede abrir: esta cadena cubre
 * SOLO {@link RutaDelSocket#RUTA} (y nada mas: la cadena global sigue denegando por omision todo lo demas).
 *
 * <p>No es una puerta abierta: la autenticacion del canal es el boleto de un uso del primer marco (ADR-071 §3), que se
 * emite con JWT; sin boleto valido el socket se cierra con 4401 o 4408 sin entregar nada. El JWT no puede viajar en el
 * handshake (un navegador no pone cabeceras en un WebSocket y la URL esta prohibida para credenciales, regla 90.2.2).
 */
@Configuration
public class SeguridadDelSocket {

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public SecurityFilterChain cadenaDelSocket(HttpSecurity http) throws Exception {
        return http.securityMatcher(RutaDelSocket.RUTA)
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(rutas -> rutas.anyRequest().permitAll())
                .build();
    }
}
