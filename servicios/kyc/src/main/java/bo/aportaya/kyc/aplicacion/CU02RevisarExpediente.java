package bo.aportaya.kyc.aplicacion;

import bo.aportaya.kyc.dominio.ExpedienteDeIdentidad;
import bo.aportaya.kyc.dominio.MotivoDeLectura;
import bo.aportaya.kyc.dominio.puertos.TitularesDeIdentidad;
import bo.aportaya.kyc.dominio.puertos.TitularesDeIdentidad.Titular;
import bo.aportaya.kyc.infraestructura.NivelCompletoRepositorio;
import bo.aportaya.kyc.infraestructura.ResolucionRepositorio;
import bo.aportaya.kyc.infraestructura.RevisionRepositorio;
import bo.aportaya.plataforma.archivos.AlmacenDeArchivos;
import bo.aportaya.plataforma.archivos.ClaveObjeto;
import bo.aportaya.plataforma.archivos.ContenidoAlmacenado;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-02 · el portal de riesgo: mirar el expediente y decidir **a mano**.
 *
 * <p>Traza en la boveda: es el flujo 4 de CU-01 (la verificacion KYC del alta, 4b
 * «revision manual del expediente»), porque la decision fija {@code verificacion_kyc.estado}.
 * El prefijo CU02 de esta familia de clases es historico; por eso sus rechazos son
 * {@code AP-CU01-08..11} y no {@code AP-CU02-*}, que en la boveda son de CU-02 (elevar
 * debida diligencia, servicio cumplimiento) y significan otra cosa.
 *
 * <p>Empieza siendo decision manual a proposito. Un motor automatico que rechaza sin
 * que nadie mire deja a alguien sin cuenta y sin explicacion, y el dia que se
 * equivoca nadie sabe por que. Primero decide una persona y queda registrado quien;
 * automatizarlo despues es facil, y auditarlo hacia atras no.
 *
 * <p>H4.S3.M4: se mudo de identidad. Dos cosas cambian por el corte. (1) El nombre, telefono y correo del titular los
 * da identidad por su API, en UN pedido por lote para toda la cola ({@link TitularesDeIdentidad}, AMB-F10); un
 * expediente cuyo titular identidad no conoce no se muestra, como pasaba con el JOIN. (2) La decision ya no activa la
 * cuenta: escribe la resolucion y emite {@code kyc.verificacion_resuelta} en la misma transaccion, e identidad activa
 * la cuenta al consumirlo. Las validaciones AP-CU01-08..11 y el bloqueo de la fila no cambian.
 */
@Service
public class CU02RevisarExpediente {

    /** Lo que dura el enlace de una foto. Corto: es evidencia personal, no una imagen publica. */
    public static final Duration VIGENCIA_DEL_ENLACE = Duration.ofMinutes(10);

    /** El {@code por que} de cada fila de la bitacora de lectura (≥10 caracteres, {@code ck_acceso_justificacion}). */
    static final String JUSTIFICACION_COLA = "CU-02: cola de verificacion del portal de riesgo";

    static final String JUSTIFICACION_EXPEDIENTE = "CU-02: expediente devuelto al decidir la verificacion";

    static final String JUSTIFICACION_FOTO = "CU-02: foto del expediente en el portal de riesgo, cara ";

    private final LecturasDelExpediente lecturas;
    private final RevisionRepositorio revisiones;
    private final ResolucionRepositorio resoluciones;
    private final NivelCompletoRepositorio pedidos;
    private final AvisoDeVerificacionResuelta aviso;
    private final TitularesDeIdentidad titulares;
    private final AlmacenDeArchivos almacen;
    private final Datos datos;
    private final Reloj reloj;

    public CU02RevisarExpediente(
            LecturasDelExpediente lecturas,
            RevisionRepositorio revisiones,
            ResolucionRepositorio resoluciones,
            NivelCompletoRepositorio pedidos,
            AvisoDeVerificacionResuelta aviso,
            TitularesDeIdentidad titulares,
            AlmacenDeArchivos almacen,
            Datos datos,
            Reloj reloj) {
        this.lecturas = lecturas;
        this.revisiones = revisiones;
        this.resoluciones = resoluciones;
        this.pedidos = pedidos;
        this.aviso = aviso;
        this.titulares = titulares;
        this.almacen = almacen;
        this.datos = datos;
        this.reloj = reloj;
    }

    /**
     * La cola, con los datos de contacto que da identidad. Sin transaccion: la llamada a identidad va afuera.
     *
     * <p>H4.S3.M5 (90.2.7): cada expediente que se MUESTRA deja su fila de {@code BUSQUEDA} en la bitacora de lectura,
     * antes de devolver la cola. Los que no se muestran (titular desconocido para identidad) no se leyeron.
     */
    public List<ExpedienteDeIdentidad> cola(String estado, String ip, ContextoSesion ctx) {
        List<ExpedienteDeIdentidad> expedientes = lecturas.enEstado(estado, ctx);
        if (expedientes.isEmpty()) {
            return expedientes;
        }
        Map<UUID, Titular> deIdentidad = titulares.de(
                expedientes.stream().map(ExpedienteDeIdentidad::usuarioId).toList());
        List<ExpedienteDeIdentidad> cola = expedientes.stream()
                .map(e -> conTitular(e, deIdentidad.get(e.usuarioId())))
                .filter(Objects::nonNull)
                .toList();
        lecturas.registrarLectura(
                ctx.usuarioId(),
                cola.stream().map(ExpedienteDeIdentidad::usuarioId).distinct().toList(),
                "BUSQUEDA",
                JUSTIFICACION_COLA,
                ip,
                ctx);
        return cola;
    }

    /** Un expediente con su titular: lo que devuelve la decision. Deja su fila de {@code LECTURA} (90.2.7). */
    public ExpedienteDeIdentidad expediente(UUID verificacionId, String ip, ContextoSesion ctx) {
        ExpedienteDeIdentidad expediente =
                lecturas.porId(verificacionId, ctx).orElseThrow(() -> new ErrorDeDominio("Ese expediente no existe"));
        ExpedienteDeIdentidad completo = conTitular(
                expediente, titulares.de(List.of(expediente.usuarioId())).get(expediente.usuarioId()));
        if (completo == null) {
            throw new ErrorDeDominio("El titular de ese expediente ya no existe");
        }
        lecturas.registrarLectura(
                ctx.usuarioId(), List.of(completo.usuarioId()), "LECTURA", JUSTIFICACION_EXPEDIENTE, ip, ctx);
        return completo;
    }

    private static ExpedienteDeIdentidad conTitular(ExpedienteDeIdentidad expediente, Titular titular) {
        return titular == null
                ? null
                : expediente
                        .conTitular(titular.nombreCompleto(), titular.telefono(), titular.correo())
                        .conNacimiento(titular.fechaNacimiento(), titular.edad());
    }

    /**
     * Los bytes de una foto, para que los sirva el servicio dueno.
     *
     * <p>El enlace prefirmado de {@link #foto} se firma contra el almacen, y el
     * almacen vive en la red interna: sirve entre servicios y es inservible en un
     * navegador, que no resuelve {@code minio:9000}. Abrir el almacen al mundo para
     * que cargue una imagen seria exactamente lo que el ADR-034 prohibe.
     */
    @Transactional
    public ContenidoAlmacenado contenido(
            UUID verificacionId, String cara, MotivoDeLectura motivo, String ip, ContextoSesion ctx) {
        String clave = claveConRastro(verificacionId, cara, motivo, ip, ctx);
        return almacen.leer(ClaveObjeto.de(clave));
    }

    @Transactional
    public Enlace foto(UUID verificacionId, String cara, MotivoDeLectura motivo, String ip, ContextoSesion ctx) {
        String clave = claveConRastro(verificacionId, cara, motivo, ip, ctx);
        return new Enlace(
                almacen.urlTemporal(ClaveObjeto.de(clave), VIGENCIA_DEL_ENLACE),
                reloj.ahora().atOffset(ZoneOffset.UTC).plus(VIGENCIA_DEL_ENLACE));
    }

    /**
     * La clave de la foto y, en la MISMA transaccion, su fila de {@code LECTURA} en la bitacora (90.2.7): ver la cedula
     * o la cara de alguien es leer su dato personal mas sensible. Si la clave no existe no hubo lectura y no se
     * registra nada (el {@code ErrorDeDominio} de {@link RevisionRepositorio#claveDeFoto} sale antes).
     */
    private String claveConRastro(
            UUID verificacionId, String cara, MotivoDeLectura motivo, String ip, ContextoSesion ctx) {
        String[] clave = new String[1];
        UUID titular = datos.conContexto(ctx, dsl -> {
            clave[0] = revisiones.claveDeFoto(dsl, verificacionId, cara);
            ExpedienteDeIdentidad expediente =
                    revisiones.porId(dsl, verificacionId).orElseThrow();
            // AP-CU01-14: el motivo tiene que ser cierto, o la bitacora explica algo que no paso.
            if (!motivo.correspondeA(expediente)) {
                throw new ErrorDeNegocio(
                        CodigoError.de(1, 14), "Ese expediente ya esta resuelto: elegi para que lo abris.");
            }
            return expediente.usuarioId();
        });
        lecturas.registrarLectura(
                ctx.usuarioId(),
                List.of(titular),
                "LECTURA",
                JUSTIFICACION_FOTO + cara + ". Motivo: " + motivo,
                ip,
                ctx);
        return clave[0];
    }

    @Transactional
    public void resolver(UUID verificacionId, String decision, String motivo, ContextoSesion ctx) {
        boolean aprueba = "APROBAR".equals(decision);
        // Rechazar sin motivo no se admite: a quien le rechazan la cuenta tiene
        // derecho a saber por que, y el motivo es lo que hace revisable la decision.
        if (!aprueba && (motivo == null || motivo.isBlank())) {
            throw new ErrorDeDominio("Para rechazar hay que decir por que");
        }
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        LocalDate hoy = reloj.hoy();
        datos.conContexto(ctx, dsl -> {
            // Las reglas se aplican ACA, no solo en el backoffice: la interfaz nunca es
            // una barrera (regla 95.6.1). Antes un APROBAR por API pasaba sin fotos.
            ExpedienteDeIdentidad expediente = revisiones
                    .paraDecidir(dsl, verificacionId)
                    .orElseThrow(() -> new ErrorDeDominio("Ese expediente no existe"));
            if (!expediente.esperaDecision()) {
                throw new ErrorDeNegocio(CodigoError.de(1, 8), "Ese expediente ya fue resuelto.");
            }
            if (expediente.usuarioId().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(CodigoError.de(1, 22), "Tu propio expediente lo decide otra persona.");
            }
            if (aprueba && !expediente.completo()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(1, 9),
                        "Faltan fotos: no se aprueba un expediente que no se puede mirar entero.");
            }
            if (aprueba && expediente.fechaExpiracionDocumento() == null) {
                throw new ErrorDeNegocio(
                        CodigoError.de(1, 10),
                        "El documento no tiene fecha de vencimiento: no se puede comprobar que este vigente.");
            }
            if (aprueba && !expediente.documentoVigente(hoy)) {
                throw new ErrorDeNegocio(
                        CodigoError.de(1, 11), "El documento esta vencido: no se aprueba con un documento vencido.");
            }
            // La decision y su aviso en la MISMA transaccion (outbox): o quedan las dos, o ninguna.
            var resolucion = resoluciones.resolver(
                    dsl,
                    verificacionId,
                    aprueba ? "APROBADA" : "RECHAZADA",
                    aprueba ? null : motivo,
                    ctx.usuarioId(),
                    ahora);
            aviso.emitir(
                    dsl, resolucion, ctx.usuarioId(), ahora, AvisoDeVerificacionIniciada.correlacionDe(ctx.traza()));
            return null;
        });
    }

    /** Que nivel pide cada expediente de la cola. */
    @Transactional(readOnly = true)
    public Map<UUID, String> niveles(List<ExpedienteDeIdentidad> expedientes, ContextoSesion ctx) {
        List<UUID> ids =
                expedientes.stream().map(ExpedienteDeIdentidad::verificacionId).toList();
        return datos.conContexto(ctx, dsl -> pedidos.niveles(dsl, ids));
    }

    /** Si el documento del expediente vale hoy (fecha de La Paz). Lo muestra la cola. */
    public boolean documentoVigente(ExpedienteDeIdentidad expediente) {
        return expediente.documentoVigente(reloj.hoy());
    }

    public record Enlace(String url, OffsetDateTime vigenteHasta) {}
}
