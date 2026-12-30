package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.InformeDeAccesos.Seccion;
import bo.aportaya.identidad.dominio.RevisionDeAcceso;
import bo.aportaya.identidad.infraestructura.InformeDeAccesosRepositorio;
import bo.aportaya.identidad.infraestructura.RevisionesDeAccesoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-08 · dejar constancia de una revision de accesos (NIST SP 800-53 AC-6(7)). Los numeros los cuenta el servidor, no quien
 * firma. No revoca ni suspende: eso lo decide una persona, acceso por acceso.
 */
@Service
public class CU08RevisarAccesos {

    private static final int ULTIMAS = 20;

    private final Datos datos;
    private final InformeDeAccesosRepositorio informe;
    private final RevisionesDeAccesoRepositorio revisiones;
    private final Reloj reloj;
    private final Duration sinUso;

    public CU08RevisarAccesos(
            Datos datos,
            InformeDeAccesosRepositorio informe,
            RevisionesDeAccesoRepositorio revisiones,
            Reloj reloj,
            @Value("${identidad.accesos.sin-uso:P30D}") Duration sinUso) {
        this.datos = datos;
        this.informe = informe;
        this.revisiones = revisiones;
        this.reloj = reloj;
        this.sinUso = sinUso;
    }

    public record Resultado(RevisionDeAcceso revision, boolean esNueva) {}

    @Transactional
    public Resultado registrar(Optional<String> observacion, String clave, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        OffsetDateTime corte = ahora.minus(sinUso);
        return datos.conContexto(ctx, dsl -> {
            var nueva = new RevisionDeAcceso(
                    UUID.randomUUID(),
                    ctx.usuarioId(),
                    Optional.empty(),
                    ahora,
                    informe.contar(dsl, Seccion.VIVOS, ahora, ahora, corte),
                    informe.contar(dsl, Seccion.SIN_USO, ahora, ahora, corte),
                    Math.toIntExact(sinUso.toDays()),
                    observacion.map(String::strip).filter(o -> !o.isEmpty()));
            boolean escrita = revisiones.registrar(dsl, nueva, clave);
            var guardada = revisiones
                    .porClave(dsl, clave, ctx.usuarioId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(8, 1), "Esa clave ya se uso."));
            return new Resultado(guardada, escrita);
        });
    }

    @Transactional(readOnly = true)
    public List<RevisionDeAcceso> ultimas(ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> revisiones.ultimas(dsl, ULTIMAS));
    }
}
