package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.dominio.NivelDeDiligencia;
import bo.aportaya.cumplimiento.infraestructura.CalificacionRiesgoRepositorio;
import bo.aportaya.cumplimiento.infraestructura.CasoLftRepositorio;
import bo.aportaya.cumplimiento.infraestructura.DeclaracionPepRepositorio;
import bo.aportaya.cumplimiento.infraestructura.DiligenciaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-02 · Segunda revision de una diligencia que la espera (R-UIF-10, cuatro ojos reales): la de un PEP o la de quien Cumplimiento
 * esta revisando.
 *
 * <p>La primera firma la dio otra persona en {@link CU02ElevarDiligencia}; esta es la segunda y
 * sale del token, nunca del cuerpo. Quien aprobo primero no puede dar la segunda: se rechaza aca
 * con un mensaje util y la base lo vuelve a rechazar con {@code ck_ddd_cuatro_ojos} y
 * {@code tg_ddd_pep}; si divergieran, gana la base.
 *
 * <p>Idempotente: repetir la misma confirmacion, de la misma persona, devuelve la diligencia ya
 * completa sin abrir otra calificacion ni publicar otra vez los topes.
 */
@Service
public class CU02ConfirmarSegundaRevision {

    private final Datos datos;
    private final DiligenciaRepositorio diligencias;
    private final CalificacionRiesgoRepositorio calificaciones;
    private final DeclaracionPepRepositorio declaraciones;
    private final CasoLftRepositorio casos;
    private final CU02ElevarDiligencia elevacion;
    private final Reloj reloj;

    public CU02ConfirmarSegundaRevision(
            Datos datos,
            DiligenciaRepositorio diligencias,
            CalificacionRiesgoRepositorio calificaciones,
            DeclaracionPepRepositorio declaraciones,
            CasoLftRepositorio casos,
            CU02ElevarDiligencia elevacion,
            Reloj reloj) {
        this.datos = datos;
        this.diligencias = diligencias;
        this.calificaciones = calificaciones;
        this.declaraciones = declaraciones;
        this.casos = casos;
        this.elevacion = elevacion;
        this.reloj = reloj;
    }

    @Transactional
    public CU02ElevarDiligencia.SalidaDiligencia ejecutar(UUID diligenciaId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var d = diligencias.paraRevisar(dsl, diligenciaId).orElseThrow(RecursoAjeno::new);

            // Reintento de quien ya la dio: misma respuesta, ningun efecto nuevo.
            if ("COMPLETA".equals(d.estado()) && ctx.usuarioId().equals(d.segundaRevisionPor())) {
                return new CU02ElevarDiligencia.SalidaDiligencia(diligenciaId, "COMPLETA", List.of(), List.of());
            }
            if (!"PENDIENTE_2DA".equals(d.estado())) {
                throw new ErrorDeNegocio(CodigoError.de(2, 6), "Esa diligencia no espera una segunda revision.");
            }
            // AP-CU02-05. Cuatro ojos: la segunda revision la da otra persona que quien aprobo primero.
            if (ctx.usuarioId().equals(d.aprobadaPor())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(2, 5),
                        "La segunda revision la da otra persona, distinta de quien aprobo primero.");
            }

            // Se lee para cambiar (candado por persona), igual que la elevacion: R6-10 / R6-12.
            var vigente = calificaciones.vigenteParaCambiar(dsl, d.usuarioId());
            OffsetDateTime ahora =
                    CalificacionRiesgoRepositorio.instanteDeCambio(reloj.ahora().atOffset(ZoneOffset.UTC), vigente);
            boolean esPep = declaraciones.esPepVigente(dsl, d.usuarioId());
            // AP-CU02-07. No dice que hay un caso ni de quien es: el mismo texto que ya ven las otras areas.
            if (casos.enRevision(dsl, d.usuarioId())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(2, 7),
                        "No se puede subir de nivel por ahora: lo esta revisando el equipo correspondiente.");
            }

            diligencias.completarConSegundaRevision(dsl, diligenciaId, ctx.usuarioId(), ahora);
            return elevacion.completarYPublicar(
                    dsl,
                    ctx,
                    d.usuarioId(),
                    diligenciaId,
                    NivelDeDiligencia.valueOf(d.tipo()),
                    esPep,
                    d.aprobadaPor(),
                    ahora);
        });
    }
}
