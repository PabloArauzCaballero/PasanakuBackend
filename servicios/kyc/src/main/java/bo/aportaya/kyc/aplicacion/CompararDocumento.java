package bo.aportaya.kyc.aplicacion;

import bo.aportaya.kyc.infraestructura.HuellasDeUnaPersonaRepositorio;
import bo.aportaya.kyc.infraestructura.RegistroDeAccesoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado;
import bo.aportaya.plataforma.dominio.HuellasDeDocumento;
import bo.aportaya.plataforma.dominio.HuellasDeDocumento.Huella;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Condicion 190 (CU-145) · si alguno de los documentos declarados de un negocio es de esa persona. Cuentan todos los de la
 * persona, tambien los rechazados y los anteriores: para esta regla alcanza con la sospecha. Se contesta cuanto coincide y nunca
 * cual. El rastro va en la misma transaccion: si no se puede escribir, no se contesta.
 *
 * <p>Sin la clave de las huellas contesta 503: no poder comparar nunca se lee como «no coincide».
 */
@Service
public class CompararDocumento {

    /** {@code SIN_COMPARAR}: ninguno coincide, pero falta algun documento de la persona por comparar. */
    public enum Resultado {
        IGUAL,
        MISMO_NUMERO,
        DISTINTO,
        SIN_COMPARAR
    }

    private static final String JUSTIFICACION = "CU-145: si es parte de un negocio (publicidad). Resultado: ";
    private static final int REINTENTAR_EN_SEGUNDOS = 300;

    private final Datos datos;
    private final HuellasDeUnaPersonaRepositorio repositorio;
    private final RegistroDeAccesoRepositorio rastro;
    private final Reloj reloj;
    private final HuellasDeDocumento huellas;

    public CompararDocumento(
            Datos datos,
            HuellasDeUnaPersonaRepositorio repositorio,
            RegistroDeAccesoRepositorio rastro,
            Reloj reloj,
            @Value("${aportaya.seguridad.clave-huella-documento:}") String clave) {
        this.datos = datos;
        this.repositorio = repositorio;
        this.rastro = rastro;
        this.reloj = reloj;
        this.huellas = new HuellasDeDocumento(clave);
    }

    @Transactional
    public Resultado comparar(UUID usuarioId, List<String> declarados, String ip, ContextoSesion ctx) {
        String claveId = huellas.claveId()
                .orElseThrow(() -> new ServicioNoDisponible(
                        CodigoError.de(143, 17),
                        "En este ambiente todavia no se pueden comparar documentos.",
                        REINTENTAR_EN_SEGUNDOS));
        var buscadas = declarados.stream()
                .map(DocumentoNormalizado::de)
                .map(huellas::de)
                .flatMap(Optional::stream)
                .toList();
        // La politica de fila deja ver el documento a su titular; quien puede preguntar lo decide la guardia de la
        // ruta.
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    var resultado = resultado(buscadas, repositorio.de(dsl, usuarioId), claveId);
                    rastro.registrar(
                            dsl,
                            ctx.usuarioId(),
                            usuarioId,
                            "LECTURA",
                            JUSTIFICACION + resultado,
                            ip,
                            reloj.ahora().atOffset(ZoneOffset.UTC));
                    return resultado;
                }));
    }

    private static Resultado resultado(List<Huella> buscadas, List<Optional<Huella>> tenidas, String claveId) {
        var mejor = Resultado.DISTINTO;
        for (var tenida : tenidas.stream().flatMap(Optional::stream).toList()) {
            for (var buscada : buscadas) {
                switch (tenida.comparar(buscada)) {
                    case IGUAL -> {
                        return Resultado.IGUAL;
                    }
                    case MISMO_NUMERO -> mejor = Resultado.MISMO_NUMERO;
                    case DISTINTO -> {}
                }
            }
        }
        boolean todasComparables = !tenidas.isEmpty()
                && tenidas.stream().allMatch(h -> h.filter(x -> x.claveId().equals(claveId))
                        .isPresent());
        return mejor == Resultado.DISTINTO && !todasComparables ? Resultado.SIN_COMPARAR : mejor;
    }
}
