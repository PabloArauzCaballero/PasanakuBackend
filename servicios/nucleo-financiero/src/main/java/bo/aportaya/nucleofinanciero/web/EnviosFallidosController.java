package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.plataforma.mensajeria.EnviosFallidos;
import bo.aportaya.plataforma.mensajeria.PaginaDeEnviosFallidos;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** CU-191 · Los envios fallidos de este servicio. La consulta es la de plataforma, sobre su propio esquema. */
@RestController
public class EnviosFallidosController implements bo.aportaya.nucleofinanciero.web.generado.EnviosFallidosApi {

    private final EnviosFallidos envios;

    public EnviosFallidosController(EnviosFallidos envios) {
        this.envios = envios;
    }

    @Override
    @Permiso("TABLERO_SISTEMAS_VER")
    public ResponseEntity<PaginaDeEnviosFallidos> listarEnviosFallidos(UUID despuesDe, Integer limite) {
        Traza.marcarCasoDeUso("CU-191", "envios-fallidos");
        return ResponseEntity.ok(envios.pagina(despuesDe, limite == null ? 20 : limite));
    }
}
