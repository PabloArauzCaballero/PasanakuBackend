package bo.aportaya.plataforma.web.seguridad;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;

/**
 * Una ruta {@link Publico} no depende de la sesion, asi que un {@code Authorization} que no sirve no la rechaza.
 *
 * <p>Por omision el servidor de recursos de Spring valida CUALQUIER {@code Bearer} que llegue, tambien en las rutas
 * abiertas: un token vencido, revocado o de otra instalacion que un cliente dejo puesto convertia el alta
 * ({@code PUT .../borrador}, CU-01) o el ingreso ({@code POST /sesiones}, CU-04) en un {@code 401} sin salida, justo
 * donde la persona todavia no tiene sesion que presentar (H10.S2.M2). Aca, en una ruta abierta, un token que no
 * decodifica se trata como si no hubiera venido: la peticion sigue anonima.
 *
 * <p>Lo que NO cambia: en una ruta cerrada el token malo sigue siendo {@code 401}; en una abierta, un token VALIDO se
 * conserva (hay rutas abiertas que aceptan «el token de alta o la sesion propia»); y la ruta abierta sigue sin poder
 * leer identidad de un token que no verifico.
 */
public class BearerQueNoTumbaLasRutasAbiertas implements BearerTokenResolver {

    private final BearerTokenResolver base = new DefaultBearerTokenResolver();
    private final LoQueEstaAbierto abierto;
    private final JwtDecoder decodificador;

    public BearerQueNoTumbaLasRutasAbiertas(LoQueEstaAbierto abierto, JwtDecoder decodificador) {
        this.abierto = abierto;
        this.decodificador = decodificador;
    }

    @Override
    public String resolve(HttpServletRequest peticion) {
        boolean esAbierta = abierto.abierta(peticion);
        String token;
        try {
            token = base.resolve(peticion);
        } catch (OAuth2AuthenticationException malFormado) {
            // «Bearer » sin nada, o dos cabeceras: en una ruta cerrada sigue siendo 401 (se relanza).
            if (esAbierta) {
                return null;
            }
            throw malFormado;
        }
        if (token == null || !esAbierta) {
            return token;
        }
        try {
            decodificador.decode(token);
            return token;
        } catch (JwtException inservible) {
            return null;
        }
    }
}
