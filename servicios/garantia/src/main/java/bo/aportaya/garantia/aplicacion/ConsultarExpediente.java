package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import bo.aportaya.garantia.dominio.PrimerDiaSinAviso;
import bo.aportaya.garantia.infraestructura.ConstanciasDeAviso;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedientesSinConstancia;
import bo.aportaya.garantia.infraestructura.ExpedientesSinConstancia.SinAviso;
import bo.aportaya.garantia.infraestructura.LecturaDeExpedientes;
import bo.aportaya.garantia.infraestructura.ReemplazoDeExpedientes;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.CalendarioHabil;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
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
    private final ExpedientesSinConstancia sinConstancia;
    private final Reloj reloj;
    private final int diasDeApelacion;
    private final CalendarioHabil calendario;
    private final ConstanciasDeAviso constancias = new ConstanciasDeAviso();
    private final ReemplazoDeExpedientes reemplazos = new ReemplazoDeExpedientes();

    public ConsultarExpediente(
            Datos datos,
            ExpedienteRepositorio expedientes,
            LecturaDeExpedientes lecturas,
            ExpedientesSinConstancia sinConstancia,
            Reloj reloj,
            @Value("${aportaya.incumplimiento.dias-habiles-de-apelacion}") int diasDeApelacion,
            CalendarioHabil calendario) {
        this.datos = datos;
        this.expedientes = expedientes;
        this.lecturas = lecturas;
        this.sinConstancia = sinConstancia;
        this.reloj = reloj;
        this.diasDeApelacion = diasDeApelacion;
        this.calendario = calendario;
    }

    private static final String TIPO_DE_DATO = "HISTORIAL_PAGOS";

    /**
     * D9 (H7.S5.M2 fila 14): el expediente es mora de una persona; su lectura deja una fila de rastro a nombre de esa
     * persona, en la misma transaccion (por eso ya no es de solo lectura). Sin origen no se lee. Lo que la RLS no deja
     * ver sigue respondiendo «no existe» y no deja rastro: no se leyo el dato de nadie.
     */
    @Transactional
    public Vista expediente(UUID expedienteId, ContextoSesion ctx, String ipOrigen) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var e = expedientes.ver(dsl, expedienteId).orElseThrow(ExpedienteNoEncontrado::new);
            RastroDeLectura.registrar(
                    dsl,
                    ctx.usuarioId(),
                    e.usuarioId(),
                    TIPO_DE_DATO,
                    "CU-25: expediente de incumplimiento (INCUMPLIMIENTO_RESOLVER)",
                    ipOrigen,
                    ahora);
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
                    // El que vale es el que corre desde el aviso (R-GAR-21); null: todavia no corre.
                    constancias.limite(dsl, e.id(), Tipo.DESCARGO_HABILITADO).orElse(null),
                    lecturas.descargoCompleto(dsl, e.id())
                            .map(d -> new Descargo(
                                    d.id(),
                                    d.estado(),
                                    d.argumento(),
                                    d.evidenciasJson(),
                                    d.presentadoEn(),
                                    d.resolucion(),
                                    d.resueltoEn())),
                    lecturas.apelacionDe(dsl, e.id()).map(a -> UnaApelacion.de(a, ctx.usuarioId())),
                    lecturas.evidenciasDe(dsl, e.id()).stream()
                            .map(x -> new Evidencia(
                                    x.id(), x.tipo(), x.descripcion(), x.urlArchivo(), x.hashArchivo(), x.fechaHora()))
                            .toList(),
                    reemplazos.reemplazaA(dsl, e.id()));
        });
    }

    /** D9 (fila 15): una fila de rastro por persona con descargo en la cola, en la misma transaccion. */
    @Transactional
    public Pagina pendientes(int pagina, int limite, ContextoSesion ctx, String ipOrigen) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var leidos = lecturas.descargosPendientes(dsl, limite, (pagina - 1) * limite);
            leidos.stream()
                    .map(d -> d.usuarioId())
                    .distinct()
                    .forEach(persona -> RastroDeLectura.registrar(
                            dsl,
                            ctx.usuarioId(),
                            persona,
                            TIPO_DE_DATO,
                            "CU-25: cola de descargos pendientes (INCUMPLIMIENTO_RESOLVER)",
                            ipOrigen,
                            ahora));
            return new Pagina(
                    leidos.stream()
                            .map(d -> new Pendiente(
                                    d.expedienteId(),
                                    d.codigoExpediente(),
                                    d.tipo(),
                                    d.severidad(),
                                    d.montoInvolucrado(),
                                    d.estadoDelDescargo(),
                                    d.presentadoEn()))
                            .toList(),
                    lecturas.contarDescargosPendientes(dsl));
        });
    }

    /** H3.S6.M2 · las apelaciones que esperan resolucion. Con rastro por persona leida (D9), como la cola de descargos. */
    @Transactional
    public PaginaDeApelaciones apelaciones(int pagina, int limite, ContextoSesion ctx, String ipOrigen) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var leidas = lecturas.apelacionesPendientes(dsl, limite, (pagina - 1) * limite);
            leidas.stream()
                    .map(a -> a.usuarioId())
                    .distinct()
                    .forEach(persona -> RastroDeLectura.registrar(
                            dsl,
                            ctx.usuarioId(),
                            persona,
                            TIPO_DE_DATO,
                            "CU-25: cola de apelaciones pendientes (INCUMPLIMIENTO_RESOLVER)",
                            ipOrigen,
                            ahora));
            return new PaginaDeApelaciones(
                    leidas.stream()
                            .map(a -> UnaApelacion.de(a, ctx.usuarioId()))
                            .toList(),
                    lecturas.contarApelacionesPendientes(dsl));
        });
    }

    public record PaginaDeApelaciones(List<UnaApelacion> items, long total) {}

    /**
     * R-GAR-21 · los que ya cumplieron un dia habil sin que conste el aviso: no se ejecutan solos, los revisa una
     * persona. Con rastro por persona leida (D9), como la cola de descargos.
     */
    @Transactional
    public PaginaSinAviso sinAviso(int pagina, int limite, ContextoSesion ctx, String ipOrigen) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        OffsetDateTime abiertosAntesDe = PrimerDiaSinAviso.abiertosAntesDe(ahora, calendario);
        return datos.conContexto(ctx, dsl -> {
            var items = sinConstancia.paraRevisar(
                    dsl, diasDeApelacion, ahora, abiertosAntesDe, limite, (pagina - 1) * limite);
            items.stream()
                    .map(SinAviso::usuarioId)
                    .distinct()
                    .forEach(persona -> RastroDeLectura.registrar(
                            dsl,
                            ctx.usuarioId(),
                            persona,
                            TIPO_DE_DATO,
                            "CU-25: expedientes sin constancia de aviso (INCUMPLIMIENTO_RESOLVER)",
                            ipOrigen,
                            ahora));
            return new PaginaSinAviso(
                    items.stream()
                            .map(x -> new CasoSinAviso(
                                    x.expedienteId(),
                                    x.codigoExpediente(),
                                    x.avisoQueFalta(),
                                    x.desde(),
                                    x.vencia(),
                                    x.restringida(),
                                    x.frenadoDesde(),
                                    x.frenadoPor(),
                                    x.vecesFrenado()))
                            .toList(),
                    sinConstancia.contarParaRevisar(dsl, diasDeApelacion, ahora, abiertosAntesDe));
        });
    }

    public record PaginaSinAviso(List<CasoSinAviso> items, long total) {}

    /** No trae a la persona: el codigo alcanza para abrirlo. */
    public record CasoSinAviso(
            UUID expedienteId,
            String codigoExpediente,
            String avisoQueFalta,
            OffsetDateTime desde,
            OffsetDateTime vencia,
            boolean restringida,
            Optional<OffsetDateTime> frenadoDesde,
            Optional<String> frenadoPor,
            int vecesFrenado) {}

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
            Optional<UnaApelacion> apelacion,
            List<Evidencia> evidencias,
            Optional<UUID> reemplazaA) {}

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
