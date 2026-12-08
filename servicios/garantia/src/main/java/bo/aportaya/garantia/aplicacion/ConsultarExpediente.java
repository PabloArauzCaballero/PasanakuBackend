package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.LecturaDeExpedientes;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-25 (P-12) · lo que Cumplimiento lee antes de resolver un descargo (regla 91.4: no se decide a ciegas).
 *
 * <p>Solo lectura de lo que el modelo ya persiste. El estado sale del historial, no de la columna del registro (esa
 * es el estado al detectar). Corre con el contexto del que pregunta: lo que la RLS no le deja ver responde igual que
 * lo que no existe, para no distinguir «no existe» de «no es tuyo».
 */
@Service
public class ConsultarExpediente {

    private final Datos datos;
    private final ExpedienteRepositorio expedientes;
    private final LecturaDeExpedientes lecturas;

    public ConsultarExpediente(Datos datos, ExpedienteRepositorio expedientes, LecturaDeExpedientes lecturas) {
        this.datos = datos;
        this.expedientes = expedientes;
        this.lecturas = lecturas;
    }

    @Transactional(readOnly = true)
    public Vista expediente(UUID expedienteId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var e = expedientes.ver(dsl, expedienteId).orElseThrow(ExpedienteNoEncontrado::new);
            return new Vista(
                    e.id(),
                    e.codigoExpediente(),
                    e.tipo(),
                    e.severidad(),
                    expedientes.estadoCorriente(dsl, e.id()),
                    e.montoInvolucrado(),
                    e.diasMoraAlDetectar(),
                    e.numeroReincidencia(),
                    e.notificadoEn(),
                    e.fechaLimiteSubsanacion(),
                    lecturas.descargoCompleto(dsl, e.id())
                            .map(d -> new Descargo(
                                    d.id(),
                                    d.estado(),
                                    d.argumento(),
                                    d.evidenciasJson(),
                                    d.presentadoEn(),
                                    d.resolucion(),
                                    d.resueltoEn())),
                    lecturas.evidenciasDe(dsl, e.id()).stream()
                            .map(x -> new Evidencia(
                                    x.id(), x.tipo(), x.descripcion(), x.urlArchivo(), x.hashArchivo(), x.fechaHora()))
                            .toList());
        });
    }

    @Transactional(readOnly = true)
    public Pagina pendientes(int pagina, int limite, ContextoSesion ctx) {
        return datos.conContexto(
                ctx,
                dsl -> new Pagina(
                        lecturas.descargosPendientes(dsl, limite, (pagina - 1) * limite).stream()
                                .map(d -> new Pendiente(
                                        d.expedienteId(),
                                        d.codigoExpediente(),
                                        d.tipo(),
                                        d.severidad(),
                                        d.montoInvolucrado(),
                                        d.estadoDelDescargo(),
                                        d.presentadoEn()))
                                .toList(),
                        lecturas.contarDescargosPendientes(dsl)));
    }

    /** El estado es el CORRIENTE (del historial). No trae al imputado ni al participante. */
    public record Vista(
            UUID expedienteId,
            String codigoExpediente,
            String tipo,
            String severidad,
            String estado,
            Dinero montoInvolucrado,
            int diasMoraAlDetectar,
            int numeroReincidencia,
            OffsetDateTime notificadoEn,
            OffsetDateTime fechaLimiteSubsanacion,
            Optional<Descargo> descargo,
            List<Evidencia> evidencias) {}

    public record Descargo(
            UUID id,
            String estado,
            String argumento,
            String evidenciasJson,
            OffsetDateTime presentadoEn,
            String resolucion,
            OffsetDateTime resueltoEn) {}

    public record Evidencia(
            UUID id,
            String tipo,
            String descripcion,
            String urlArchivo,
            String hashArchivo,
            OffsetDateTime fechaHora) {}

    public record Pendiente(
            UUID expedienteId,
            String codigoExpediente,
            String tipo,
            String severidad,
            Dinero montoInvolucrado,
            String estadoDelDescargo,
            OffsetDateTime presentadoEn) {}

    public record Pagina(List<Pendiente> items, long total) {}

    /** AP-CU25-02 · 404. Tambien cuando la RLS no deja ver el expediente. */
    public static class ExpedienteNoEncontrado extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public ExpedienteNoEncontrado() {
            super(CodigoError.de(25, 2), "Ese expediente no existe.");
        }
    }
}
