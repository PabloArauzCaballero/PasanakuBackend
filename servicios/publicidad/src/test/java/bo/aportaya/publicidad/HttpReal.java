package bo.aportaya.publicidad;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;

/**
 * El servicio entero por HTTP DE VERDAD: servidor web, filtros y la base con el rol del servicio. Doble declarado: el
 * emisor del token, que aca es {@code usuario.rol.permiso}.
 */
@TestConfiguration
public class HttpReal {

    public static String token(UUID usuario, String rol, String permiso) {
        return usuario + "." + rol + "." + permiso;
    }

    public static void configurar(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("PUBLICIDAD_SERVICIO_CLAVE", () -> "");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        registro.add("ARCHIVOS_CLAVE", () -> "prueba");
        registro.add("PUBLICIDAD_ENTREGA_PEPPER", () -> "");
    }

    @Bean
    @Primary
    DataSource comoElServicio() {
        return ComoElServicio.conRol("svc_publicidad");
    }

    @Bean
    @Primary
    JwtDecoder decodificadorDePrueba() {
        return token -> {
            String[] p = token.split("\\.");
            return Jwt.withTokenValue(token)
                    .header("alg", "none")
                    .subject(p[0])
                    .claim("rol", p[1])
                    .claim("permisos", List.of(p[2]))
                    .claim("dispositivo", "prueba")
                    .issuedAt(Instant.now())
                    .expiresAt(Instant.now().plusSeconds(600))
                    .build();
        };
    }
}
