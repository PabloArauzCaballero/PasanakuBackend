package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.QrInterno.QrEmitido;
import bo.aportaya.nucleofinanciero.dominio.puertos.DirectorioDeNegocios;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * La caja de un local para probar sin portal: emite el QR del negocio configurado en {@code QR_NEGOCIO_DE_PRUEBA_SOCIO}. Ese
 * negocio tiene que existir y estar ACTIVO, y el QR se paga por el camino de siempre.
 *
 * <p>La propiedad no puede estar puesta fuera de un perfil de prueba: el proceso no arranca ({@code GuardiaDeSimulaciones}).
 */
@Service
public class QrDeNegocioDePrueba {

    private final EmitirQrDeNegocio emision;
    private final DirectorioDeNegocios directorio;
    private final Optional<UUID> socio;

    public QrDeNegocioDePrueba(
            EmitirQrDeNegocio emision,
            DirectorioDeNegocios directorio,
            @Value("${aportaya.qr.negocio-de-prueba.socio:}") String socio) {
        this.emision = emision;
        this.directorio = directorio;
        // Un identificador mal escrito no arranca (regla 90.3.4): en silencio, la ruta responderia 404 sin decir por
        // que.
        this.socio = socio.isBlank() ? Optional.empty() : Optional.of(UUID.fromString(socio.strip()));
    }

    /** Falso donde no hay negocio de prueba: ahi la operacion no existe. */
    public boolean disponible() {
        return socio.isPresent();
    }

    public QrEmitido emitir(Optional<Dinero> monto, Optional<String> concepto, ContextoSesion ctx) {
        UUID id = socio.orElseThrow(() -> new IllegalStateException("Sin negocio de prueba."));
        CobroPorQr.exigirHabilitado(directorio, id);
        return emision.emitirAutorizado(id, monto.isPresent() ? "DINAMICO" : "ESTATICO", monto, concepto, ctx);
    }
}
