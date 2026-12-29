package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.dominio.CodigoSecreto;
import bo.aportaya.publicidad.infraestructura.CodigosDeEntregaRepositorio;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio.Compra;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * CU-167 · el codigo de un solo uso de una entrega: emitirlo y verificarlo. Corre DENTRO de la transaccion de
 * {@link CU139ComprarAAliado}, con la compra bloqueada: emitir, contar intentos y usar no se cruzan.
 *
 * <p>La vigencia y los intentos son politica ({@code aportaya.publicidad.entrega.*}) dentro de lo que admite NIST SP
 * 800-63B-4 §3.1.3 (10 minutos). Sin el secreto configurado el servicio arranca y esto falla cerrado (503): no se emite
 * un codigo que no se pueda proteger, ni se confirma una entrega sin codigo.
 */
@Component
public class CU167EntregarConCodigo {

    private static final Logger BITACORA = LoggerFactory.getLogger(CU167EntregarConCodigo.class);
    private static final Duration VIGENCIA_MAXIMA = Duration.ofMinutes(10);

    private final CodigosDeEntregaRepositorio codigos;
    private final Optional<CodigoSecreto> secreto;
    private final Duration vigencia;
    private final int intentosMaximos;

    public CU167EntregarConCodigo(
            CodigosDeEntregaRepositorio codigos,
            @Value("${aportaya.publicidad.entrega.pepper}") String pepper,
            @Value("${aportaya.publicidad.entrega.vigencia}") Duration vigencia,
            @Value("${aportaya.publicidad.entrega.intentos}") int intentosMaximos) {
        if (vigencia.isNegative() || vigencia.isZero() || vigencia.compareTo(VIGENCIA_MAXIMA) > 0) {
            throw new IllegalStateException(
                    "aportaya.publicidad.entrega.vigencia tiene que estar entre 0 y 10 minutos");
        }
        if (intentosMaximos < 1 || intentosMaximos > 10) {
            throw new IllegalStateException("aportaya.publicidad.entrega.intentos tiene que estar entre 1 y 10");
        }
        this.codigos = codigos;
        this.vigencia = vigencia;
        this.intentosMaximos = intentosMaximos;
        this.secreto = pepper == null || pepper.isBlank() ? Optional.empty() : Optional.of(new CodigoSecreto(pepper));
        if (this.secreto.isEmpty()) {
            BITACORA.warn(
                    "CU-167 sin secreto (PUBLICIDAD_ENTREGA_PEPPER): no se emiten ni se verifican codigos de entrega");
        }
    }

    /** El codigo nuevo de una compra RETENIDA; anula el anterior. El texto del codigo solo existe en esta respuesta. */
    CodigoEmitido emitir(DSLContext dsl, Compra compra, OffsetDateTime ahora) {
        CodigoSecreto cifra = secreto.orElseThrow(CodigoNoDisponible::new);
        OffsetDateTime vence = compra.expiraEn()
                // Con un reclamo abierto la retencion esta quieta en el nucleo: el vencimiento no recorta el codigo.
                .filter(limite -> limite.isBefore(ahora.plus(vigencia)) && !ReclamoAlEntregar.abierto(dsl, compra.id()))
                .orElse(ahora.plus(vigencia));
        if (!"RETENIDA".equals(compra.estado()) || !vence.isAfter(ahora)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(167, 1), "Esta compra no tiene una entrega pendiente: no hace falta un codigo.");
        }
        String codigo = CodigoSecreto.nuevo();
        codigos.emitir(dsl, compra.id(), cifra.huella(compra.id(), codigo), ahora, vence);
        return new CodigoEmitido(
                compra.id(), codigo, CodigoSecreto.contenidoQr(compra.id(), codigo), vence, intentosMaximos);
    }

    /**
     * Usa el codigo si es el correcto. Si no, devuelve el rechazo SIN lanzarlo: quien llama confirma la transaccion para
     * que el intento quede contado, y recien despues lo lanza.
     */
    Optional<ErrorDeNegocio> usar(DSLContext dsl, UUID compraId, String entrada, OffsetDateTime ahora) {
        CodigoSecreto cifra = secreto.orElseThrow(CodigoNoDisponible::new);
        var vigente = codigos.vigente(dsl, compraId).filter(c -> c.venceEn().isAfter(ahora));
        if (vigente.isEmpty()) {
            return Optional.of(new ErrorDeNegocio(
                    CodigoError.de(167, 3), "Ese codigo ya no sirve. Pedile a quien compro que genere otro."));
        }
        var c = vigente.get();
        if (c.intentos() >= intentosMaximos) {
            return Optional.of(bloqueado());
        }
        boolean correcto = CodigoSecreto.leer(entrada, compraId)
                .map(codigo -> cifra.coincide(c.huella(), compraId, codigo))
                .orElse(false);
        if (!correcto) {
            codigos.contarIntento(dsl, c.id());
            int restantes = intentosMaximos - c.intentos() - 1;
            BITACORA.info("compra {}: codigo de entrega incorrecto, quedan {} intentos", compraId, restantes);
            return Optional.of(
                    restantes == 0
                            ? bloqueado()
                            : new ErrorDeNegocio(
                                    CodigoError.de(167, 2),
                                    "El codigo no coincide.",
                                    Map.of("campo", "codigo", "intentosRestantes", restantes)));
        }
        if (!codigos.usar(dsl, c.id(), ahora)) {
            throw new IllegalStateException("el codigo cambio con la compra bloqueada");
        }
        return Optional.empty();
    }

    private static ErrorDeNegocio bloqueado() {
        return new ErrorDeNegocio(
                CodigoError.de(167, 4), "Se agotaron los intentos. Pedile a quien compro que genere otro codigo.");
    }

    public record CodigoEmitido(
            UUID compraId, String codigo, String contenidoQr, OffsetDateTime venceEn, int intentos) {

        /** Nunca el codigo: un log de este record no puede entregarlo (regla 90.2.1). */
        @Override
        public String toString() {
            return "CodigoEmitido[compraId=" + compraId + "]";
        }
    }

    /** 503: falta la configuracion; falla cerrado. */
    public static final class CodigoNoDisponible extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public CodigoNoDisponible() {
            super(CodigoError.de(167, 5), "Las entregas con codigo no estan disponibles en este momento.");
        }
    }
}
