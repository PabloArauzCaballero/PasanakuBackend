package bo.aportaya.kyc.aplicacion;

import bo.aportaya.kyc.infraestructura.HuellasRepositorio;
import bo.aportaya.kyc.infraestructura.RegistroDeAccesoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado.Comparacion;
import bo.aportaya.plataforma.dominio.HuellasDeDocumento;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Condicion 125 (CU-143) · que personas tienen un documento de las listas. Lo pregunta cumplimiento: manda los documentos de
 * las listas y recibe identificadores; el documento de una persona no sale de aca. Cada persona devuelta deja su rastro de lectura
 * en la misma transaccion: si no se puede escribir, no se contesta.
 *
 * <p>Sin la clave de las huellas contesta 503: no poder comparar nunca se lee como «sin coincidencias».
 */
@Service
public class CompararDocumentosDeListas {

    private static final Logger BITACORA = LoggerFactory.getLogger(CompararDocumentosDeListas.class);
    private static final String JUSTIFICACION = "CU-143: el documento coincide con una lista (cumplimiento)";
    private static final String SIN_COMPARAR = "CU-143: si su documento se puede comparar (cumplimiento)";
    private static final int REINTENTAR_EN_SEGUNDOS = 300;

    public record Coincidencia(int posicion, UUID usuarioId, Comparacion comparacion) {}

    private final Datos datos;
    private final HuellasRepositorio repositorio;
    private final RegistroDeAccesoRepositorio rastro;
    private final Reloj reloj;
    private final HuellasDeDocumento huellas;

    public CompararDocumentosDeListas(
            Datos datos,
            HuellasRepositorio repositorio,
            RegistroDeAccesoRepositorio rastro,
            Reloj reloj,
            @Value("${aportaya.seguridad.clave-huella-documento:}") String clave) {
        this.datos = datos;
        this.repositorio = repositorio;
        this.rastro = rastro;
        this.reloj = reloj;
        this.huellas = new HuellasDeDocumento(clave);
        if (!huellas.disponibles()) {
            BITACORA.warn("Falta DOCUMENTO_HUELLA_CLAVE: los documentos nuevos quedan sin comparar en el cribado");
        }
    }

    @Transactional
    public List<Coincidencia> coincidencias(List<DocumentoNormalizado> deLasListas, String ip, ContextoSesion ctx) {
        String claveId = claveOFalla();
        var buscadas = deLasListas.stream().map(huellas::de).toList();
        var numeros = buscadas.stream()
                .flatMap(Optional::stream)
                .map(HuellasDeDocumento.Huella::numero)
                .distinct()
                .toList();
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return comoSistema(ctx, dsl -> {
            var tenidas = repositorio.conNumero(dsl, claveId, numeros);
            List<Coincidencia> encontradas = new ArrayList<>();
            for (int i = 0; i < buscadas.size(); i++) {
                for (var persona : tenidas) {
                    var comparacion =
                            buscadas.get(i).map(persona.huella()::comparar).orElse(Comparacion.DISTINTO);
                    if (comparacion != Comparacion.DISTINTO) {
                        encontradas.add(new Coincidencia(i, persona.usuarioId(), comparacion));
                    }
                }
            }
            Set<UUID> leidas = new LinkedHashSet<>();
            encontradas.forEach(c -> leidas.add(c.usuarioId()));
            leidas.forEach(u -> rastro.registrar(dsl, ctx.usuarioId(), u, "LECTURA", JUSTIFICACION, ip, ahora));
            return encontradas;
        });
    }

    /** De esas personas, las que no tienen un documento que se pueda comparar: no se las puede dar por limpias. */
    @Transactional
    public Set<UUID> sinComparar(Collection<UUID> usuarioIds, String ip, ContextoSesion ctx) {
        String claveId = claveOFalla();
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return comoSistema(ctx, dsl -> {
            Set<UUID> faltan = new LinkedHashSet<>(usuarioIds);
            faltan.removeAll(repositorio.comparables(dsl, claveId, usuarioIds));
            faltan.forEach(u -> rastro.registrar(dsl, ctx.usuarioId(), u, "LECTURA", SIN_COMPARAR, ip, ahora));
            return faltan;
        });
    }

    private String claveOFalla() {
        return huellas.claveId()
                .orElseThrow(() -> new ServicioNoDisponible(
                        CodigoError.de(143, 17),
                        "En este ambiente todavia no se pueden comparar documentos.",
                        REINTENTAR_EN_SEGUNDOS));
    }

    /** La politica de fila deja ver el documento a su titular; quien puede preguntar lo decide la guardia de la ruta. */
    private <T> T comoSistema(ContextoSesion ctx, java.util.function.Function<org.jooq.DSLContext, T> lectura) {
        return datos.conContexto(ctx, dsl -> Datos.comoSistema(dsl, () -> lectura.apply(dsl)));
    }
}
