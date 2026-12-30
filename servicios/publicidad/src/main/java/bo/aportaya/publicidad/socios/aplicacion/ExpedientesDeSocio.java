package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad;
import bo.aportaya.publicidad.socios.dominio.BeneficiarioFinal;
import bo.aportaya.publicidad.socios.dominio.ControlEnListas;
import bo.aportaya.publicidad.socios.dominio.CuentaDelNegocio;
import bo.aportaya.publicidad.socios.dominio.CuentaDelNegocio.Cuenta;
import bo.aportaya.publicidad.socios.dominio.Cursor;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Documento;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Ficha;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Resumen;
import bo.aportaya.publicidad.socios.dominio.FaltantesDelExpediente;
import bo.aportaya.publicidad.socios.dominio.PaqueteDeSocio;
import bo.aportaya.publicidad.socios.dominio.PasoDelAlta;
import bo.aportaya.publicidad.socios.infraestructura.CargaDelExpedienteRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.ControlesEnListasRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.ExpedienteKybRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.PaquetesDeSocioRepositorio;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * CU-143 · la lectura del expediente (bandeja y ficha) para el backoffice. La ficha pregunta a nucleo por la cuenta del
 * negocio; si nucleo no responde, la ficha se muestra igual sin la cuenta y con {@code CUENTA_BANCARIA_VERIFICADA} entre
 * los faltantes (degradacion declarada, regla 98.2.4): mirar no decide nada, aprobar si vuelve a preguntar.
 *
 * <p>En la bandeja, {@code faltantes} es lo que se sabe SIN llamar a nucleo (documentos, representante, KYC, cribado):
 * un expediente APROBADO cuenta 0. La cuenta se mira al abrir la ficha (decision L1-A5 del REPORTE).
 */
@Service
public class ExpedientesDeSocio {

    private static final Set<String> ESTADOS = Set.of("BORRADOR", "EN_REVISION", "OBSERVADO", "APROBADO", "RECHAZADO");

    private final TransaccionDeSocios tx;
    private final ExpedienteKybRepositorio expedientes;
    private final CargaDelExpedienteRepositorio carga;
    private final ControlesEnListasRepositorio controles;
    private final PaquetesDeSocioRepositorio paquetes;
    private final AccesosDeIdentidad identidad;
    private final CuentaDelNegocio cuentas;
    private final ConfiguracionDeSocios config;

    public ExpedientesDeSocio(
            TransaccionDeSocios tx,
            ExpedienteKybRepositorio expedientes,
            CargaDelExpedienteRepositorio carga,
            ControlesEnListasRepositorio controles,
            PaquetesDeSocioRepositorio paquetes,
            AccesosDeIdentidad identidad,
            CuentaDelNegocio cuentas,
            ConfiguracionDeSocios config) {
        this.tx = tx;
        this.expedientes = expedientes;
        this.carga = carga;
        this.controles = controles;
        this.paquetes = paquetes;
        this.identidad = identidad;
        this.cuentas = cuentas;
        this.config = config;
    }

    public record Vista(
            Ficha ficha,
            List<Documento> documentos,
            Optional<Cuenta> cuenta,
            List<String> faltantes,
            boolean abiertoPorMi,
            boolean cargadoPorMi,
            Optional<String> nombreDelRepresentante,
            Optional<Boolean> verificacionPendiente,
            List<BeneficiarioFinal> beneficiarios,
            String umbralDeParticipacion,
            Optional<PaqueteDeSocio.Vigente> paquete,
            String pasoActual,
            boolean listasSimuladas,
            List<ControlEnListas> controles) {}

    public record Fila(Resumen resumen, int faltantes) {}

    public record Pagina(List<Fila> filas, Optional<String> proximoCursor) {}

    /**
     * D9 (H7.S5.M2 fila 24): abrir la ficha identifica al representante legal; deja UNA fila de rastro sobre esa
     * persona ANTES de mostrar nada (la llamada a nucleo de {@link #ver} va fuera de la transaccion, regla 98.3), y
     * sin origen de la peticion no se lee. {@link #ver} sigue siendo la vista que arman las demas operaciones.
     * El rastro se escribe como sistema: un operador del area comercial no es un rol privilegiado para la politica de fila y
     * abrir la ficha fallaba (E3, F4). Quien consulto sigue siendo la persona de la sesion.
     */
    public Vista consultar(UUID socioId, String permiso, ContextoSesion ctx, String ipOrigen) {
        tx.comoSistema(ctx, dsl -> {
            Ficha f = expedientes.ficha(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado);
            if (f.representanteLegalId() != null) {
                RastroDeLectura.registrar(
                        dsl,
                        ctx.usuarioId(),
                        f.representanteLegalId(),
                        "FICHA_PARTICIPANTE",
                        "CU-143: ficha del expediente KYB (" + permiso + ")",
                        ipOrigen,
                        java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC));
            }
            return null;
        });
        return ver(socioId, ctx);
    }

    public Vista ver(UUID socioId, ContextoSesion ctx) {
        Cuenta cuenta = cuentas.deSocio(socioId);
        Optional<Cuenta> leida =
                cuenta.desenlace() == CuentaDelNegocio.Desenlace.LEIDA ? Optional.of(cuenta) : Optional.empty();
        Vista vista = tx.en(ctx, dsl -> {
            Ficha f = expedientes.ficha(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado);
            var paquete = paquetes.vigente(dsl, socioId);
            List<String> faltan = "APROBADO".equals(f.estado())
                    ? List.of()
                    : faltantes(dsl, f, leida.map(Cuenta::estadoVerificacion).orElse(null));
            return new Vista(
                    f,
                    expedientes.documentos(dsl, socioId),
                    leida,
                    faltan,
                    f.abiertoPor().equals(ctx.usuarioId()),
                    f.abiertoPor().equals(ctx.usuarioId()) || carga.cargo(dsl, socioId, ctx.usuarioId()),
                    Optional.empty(),
                    Optional.empty(),
                    carga.beneficiarios(dsl, socioId),
                    config.umbralDeParticipacion().toPlainString(),
                    paquete,
                    PasoDelAlta.de(f.estado(), faltan, paquete),
                    carga.conListasSimuladas(dsl, socioId),
                    controles.conHallazgo(dsl, socioId));
        });
        return conNombre(vista);
    }

    /**
     * El nombre y el nivel del representante los tiene identidad; si no responde, la ficha se muestra igual sin ellos.
     * Quien ya representa a un negocio con un nivel menor al exigido no pierde el acceso: queda marcado como pendiente.
     */
    private Vista conNombre(Vista v) {
        UUID representante = v.ficha().representanteLegalId();
        if (representante == null) {
            return v;
        }
        var persona = identidad.consultar(List.of(representante)).flatMap(ps -> ps.stream()
                .findFirst());
        return new Vista(
                v.ficha(),
                v.documentos(),
                v.cuenta(),
                v.faltantes(),
                v.abiertoPorMi(),
                v.cargadoPorMi(),
                persona.map(AccesosDeIdentidad.Persona::nombreCorto),
                persona.map(x -> !config.kycAlcanza(x.nivelKyc())),
                v.beneficiarios(),
                v.umbralDeParticipacion(),
                v.paquete(),
                v.pasoActual(),
                v.listasSimuladas(),
                v.controles());
    }

    /** Si quien representa al negocio alcanza HOY el nivel exigido. Sin respuesta de identidad no se decide (503). */
    boolean representanteAlcanza(UUID representante) {
        return identidad
                .consultar(List.of(representante))
                .orElseThrow(CU143AltaDeSocioConKyb::dependenciaCaida)
                .stream()
                .anyMatch(p -> config.kycAlcanza(p.nivelKyc()));
    }

    public Pagina listar(String estado, Integer limite, String cursor, ContextoSesion ctx) {
        if (estado != null && !ESTADOS.contains(estado)) {
            throw new ErrorDeSocio(400, "AP-VAL-01", "Estado desconocido.", java.util.Map.of("campo", "estado"));
        }
        int n = Cursor.limite(limite, 20, 100);
        Optional<Cursor> desde = Cursor.leer(cursor);
        return tx.en(ctx, dsl -> {
            List<Resumen> filas = expedientes.listar(
                    dsl,
                    estado,
                    desde.map(Cursor::marca).orElse(null),
                    desde.map(Cursor::id).orElse(null),
                    n + 1);
            List<Fila> pagina = filas.stream()
                    .limit(n)
                    .map(r -> new Fila(r, "APROBADO".equals(r.estado()) ? 0 : faltantesLocales(dsl, r.socioId())))
                    .toList();
            Optional<String> proximo = filas.size() > n
                    ? Optional.of(new Cursor(
                                    filas.get(n - 1).creadoEn(),
                                    filas.get(n - 1).expedienteId())
                            .codificar())
                    : Optional.empty();
            return new Pagina(pagina, proximo);
        });
    }

    /** Los faltantes contra la configuracion, con la verificacion de cuenta que informo nucleo (null = sin saber). */
    List<String> faltantes(DSLContext dsl, Ficha f, String verificacionDeCuenta) {
        Set<String> vigentes = new HashSet<>();
        for (Documento d : expedientes.documentos(dsl, f.socioId())) {
            if ("VIGENTE".equals(d.estado())) {
                vigentes.add(d.tipo());
            }
        }
        List<BeneficiarioFinal> beneficiarios = carga.beneficiarios(dsl, f.socioId());
        return FaltantesDelExpediente.de(
                new FaltantesDelExpediente.Estado(
                        vigentes,
                        f.representanteLegalId() != null,
                        f.kycAprobado(),
                        // Un resultado de listas inventadas no respalda nada fuera de TEST: es como no tener cribado.
                        config.admiteListasSimuladas() || !carga.conListasSimuladas(dsl, f.socioId())
                                ? f.resultadoCribado()
                                : null,
                        verificacionDeCuenta,
                        beneficiarios.size(),
                        beneficiarios.stream().allMatch(BeneficiarioFinal::cribadoLimpio),
                        controles.conHallazgo(dsl, f.socioId()),
                        controles.frenado(dsl, f.socioId())),
                config.documentosObligatorios());
    }

    private int faltantesLocales(DSLContext dsl, UUID socioId) {
        Ficha f = expedientes.ficha(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado);
        return faltantes(dsl, f, "VERIFICADO").size();
    }
}
