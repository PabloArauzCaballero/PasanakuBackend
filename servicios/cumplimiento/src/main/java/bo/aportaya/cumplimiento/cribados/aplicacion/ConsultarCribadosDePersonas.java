package bo.aportaya.cumplimiento.cribados.aplicacion;

import bo.aportaya.cumplimiento.cribados.dominio.Cotejo;
import bo.aportaya.cumplimiento.cribados.dominio.CribadoDePersona;
import bo.aportaya.cumplimiento.cribados.dominio.CribadoDePersona.ConLaLista;
import bo.aportaya.cumplimiento.cribados.dominio.CribadoDePersona.Detalle;
import bo.aportaya.cumplimiento.cribados.dominio.CribadoDePersona.Situacion;
import bo.aportaya.cumplimiento.cribados.dominio.DocumentosEnKyc;
import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas;
import bo.aportaya.cumplimiento.cribados.dominio.FuentesDelCribado;
import bo.aportaya.cumplimiento.cribados.dominio.NombreNormalizado;
import bo.aportaya.cumplimiento.cribados.dominio.PersonasDeIdentidad;
import bo.aportaya.cumplimiento.cribados.dominio.PersonasDeIdentidad.Persona;
import bo.aportaya.cumplimiento.cribados.infraestructura.BitacoraDeCribados;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosDePersonasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado.Comparacion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-06 · la pantalla donde Cumplimiento resuelve una coincidencia. Con que coincide no se guarda: se vuelve a comparar al
 * abrir el detalle, fuera de la transaccion. Si una fuente no contesta, se dice que no se pudo comparar; nunca que no hay
 * coincidencias. Cada cribado visto deja rastro (regla 90.2.7).
 */
@Service
public class ConsultarCribadosDePersonas {

    static final CodigoError CURSOR_INCOMPLETO = CodigoError.de(143, 16);

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final CribadosDePersonasRepositorio cribados;
    private final BitacoraDeCribados bitacora;
    private final FuenteDeListas listas;
    private final PersonasDeIdentidad identidad;
    private final DocumentosEnKyc kyc;
    private final Reloj reloj;
    private final double umbralDeSimilitud;

    @SuppressWarnings("checkstyle:ParameterNumber")
    public ConsultarCribadosDePersonas(
            Datos datos,
            TransactionTemplate transaccion,
            CribadosDePersonasRepositorio cribados,
            BitacoraDeCribados bitacora,
            FuenteDeListas listas,
            PersonasDeIdentidad identidad,
            DocumentosEnKyc kyc,
            Reloj reloj,
            @Value("${cumplimiento.cribado.umbral-similitud}") double umbralDeSimilitud) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.cribados = cribados;
        this.bitacora = bitacora;
        this.listas = listas;
        this.identidad = identidad;
        this.kyc = kyc;
        this.reloj = reloj;
        this.umbralDeSimilitud = umbralDeSimilitud;
    }

    public List<CribadoDePersona> bandeja(
            Situacion situacion,
            Optional<OffsetDateTime> despuesDe,
            Optional<UUID> despuesDeId,
            int limite,
            ContextoSesion ctx) {
        if (despuesDe.isPresent() != despuesDeId.isPresent()) {
            throw new ErrorDeNegocio(CURSOR_INCOMPLETO, "El cursor va completo: la fecha y el identificador.");
        }
        return enBase(ctx, dsl -> {
            var vistos = cribados.bandeja(dsl, situacion, despuesDe, despuesDeId, limite);
            vistos.forEach(c -> bitacora.lectura(dsl, c.cribadoId(), ctx, ahora()));
            return vistos;
        });
    }

    /** Vacio si no existe, o si es de quien pregunta o de alguien con quien tiene parte. */
    public Optional<Detalle> detalle(UUID cribadoId, boolean puedeDecidir, ContextoSesion ctx) {
        Optional<CribadoDePersona> visto = enBase(ctx, dsl -> {
            var c = cribados.ver(dsl, cribadoId);
            c.ifPresent(x -> bitacora.lectura(dsl, cribadoId, ctx, ahora()));
            return c;
        });
        return visto.map(c -> {
            Optional<Persona> persona = siContesta(() -> identidad.de(List.of(c.usuarioId())))
                    .flatMap(p -> p.stream().findFirst());
            boolean abierto = c.situacion() != Situacion.CERRADO && "PERSONA_NATURAL".equals(c.tipo());
            return new Detalle(
                    c,
                    persona.map(Persona::nombreCompleto),
                    persona.filter(p -> abierto).flatMap(p -> siContesta(() -> comparar(p))),
                    puedeDecidir && c.situacion() == Situacion.POR_RESOLVER,
                    puedeDecidir
                            && c.situacion() == Situacion.POR_LIBERAR
                            && c.resueltoPor().filter(ctx.usuarioId()::equals).isEmpty());
        });
    }

    private List<ConLaLista> comparar(Persona p) {
        Cotejo.Instantanea vigentes = listas.vigentes();
        Map<Integer, Comparacion> documentos = new HashMap<>();
        kyc
                .coincidencias(vigentes.registros().stream()
                        .map(Cotejo.Registro::documento)
                        .toList())
                .stream()
                .filter(x -> x.usuarioId().equals(p.usuarioId()))
                .forEach(x -> documentos.put(x.posicion(), x.comparacion()));
        return Cotejo.coincidentes(
                        NombreNormalizado.de(p.nombreCompleto()),
                        i -> documentos.getOrDefault(i, Comparacion.DISTINTO),
                        p.nacimiento().orElse(null),
                        vigentes,
                        umbralDeSimilitud)
                .stream()
                .map(x -> new ConLaLista(
                        x.registro().nombre().valor(),
                        x.documento(),
                        p.nacimiento()
                                .flatMap(n -> Optional.ofNullable(x.registro().nacimiento())
                                        .map(n::equals)),
                        x.fuerza()))
                .toList();
    }

    private static <T> Optional<T> siContesta(Supplier<T> pregunta) {
        try {
            return Optional.of(pregunta.get());
        } catch (FuentesDelCribado.NoDisponible | FuenteDeListas.ListasNoDisponibles e) {
            return Optional.empty();
        }
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    private <T> T enBase(ContextoSesion ctx, java.util.function.Function<org.jooq.DSLContext, T> trabajo) {
        return transaccion.execute(t -> datos.conContexto(ctx, trabajo::apply));
    }
}
