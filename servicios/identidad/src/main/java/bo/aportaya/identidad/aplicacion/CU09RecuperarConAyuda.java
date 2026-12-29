package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.CierreDeRecuperacionesRepositorio;
import bo.aportaya.identidad.infraestructura.ClaveOlvidadaRepositorio;
import bo.aportaya.identidad.infraestructura.ClaveOlvidadaRepositorio.Politica;
import bo.aportaya.identidad.infraestructura.PersonaQueRecuperaRepositorio;
import bo.aportaya.identidad.infraestructura.ProteccionDeVerificacionCorreo;
import bo.aportaya.identidad.infraestructura.RecuperacionAsistidaRepositorio;
import bo.aportaya.identidad.infraestructura.RecuperacionAsistidaRepositorio.Pedido;
import bo.aportaya.identidad.infraestructura.SecretoDeInvitacion;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.archivos.ContenidoEntrante;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-09 §4b · quien perdio el telefono o el correo pide su cuenta sin haber ingresado: confirma un correo nuevo, manda las
 * fotos y espera. Nada de esto cambia la cuenta ni la frena: eso recien pasa con dos firmas del equipo, la espera cumplida y
 * el codigo que sale al correo nuevo.
 *
 * <p>El recorrido es el mismo exista o no la cuenta: el pedido se guarda igual, sin persona, y vence solo. Las cuentas
 * del personal y las de servicio no se recuperan por esta via: su pedido sigue ese mismo recorrido.
 */
@Service
public class CU09RecuperarConAyuda {

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final UsuarioRepositorio usuarios;
    private final RecuperacionAsistidaRepositorio pedidos;
    private final ClaveOlvidadaRepositorio codigos;
    private final CodigoDeRecuperacionAsistida codigoFinal;
    private final ProteccionDeVerificacionCorreo proteccion;
    private final SecretoDeInvitacion secretos;
    private final CorreoDelPedidoAsistido correo;
    private final SubidaDeFotoAsistida subidas;
    private final Reloj reloj;
    private final TopesDeRecuperacionAsistida topes;
    private final CierreDeRecuperacionesRepositorio cierres;
    private final PersonaQueRecuperaRepositorio personas;
    private final Duration memoriaDelFreno;
    private final Duration vigenciaDelPedido;
    private final PisoDeRespuesta piso;
    private final SecureRandom azar = new SecureRandom();

    public CU09RecuperarConAyuda(
            Datos datos,
            TransactionTemplate transaccion,
            UsuarioRepositorio usuarios,
            RecuperacionAsistidaRepositorio pedidos,
            ClaveOlvidadaRepositorio codigos,
            CodigoDeRecuperacionAsistida codigoFinal,
            ProteccionDeVerificacionCorreo proteccion,
            SecretoDeInvitacion secretos,
            CorreoDelPedidoAsistido correo,
            SubidaDeFotoAsistida subidas,
            Reloj reloj,
            TopesDeRecuperacionAsistida topes,
            CierreDeRecuperacionesRepositorio cierres,
            PersonaQueRecuperaRepositorio personas,
            @Value("${aportaya.acceso.recuperacion.memoria-del-freno:P90D}") Duration memoriaDelFreno,
            @Value("${aportaya.acceso.recuperacion.vigencia-del-pedido:P7D}") Duration vigenciaDelPedido,
            @Value("${aportaya.identidad.sin-enumeracion.piso-ms:0}") long pisoMs) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.usuarios = usuarios;
        this.pedidos = pedidos;
        this.codigos = codigos;
        this.codigoFinal = codigoFinal;
        this.proteccion = proteccion;
        this.secretos = secretos;
        this.correo = correo;
        this.subidas = subidas;
        this.reloj = reloj;
        this.topes = topes;
        this.cierres = cierres;
        this.personas = personas;
        this.memoriaDelFreno = memoriaDelFreno;
        this.vigenciaDelPedido = vigenciaDelPedido;
        this.piso = new PisoDeRespuesta(pisoMs);
    }

    public record Solicitud(
            UUID pedidoId,
            String identificador,
            String correoNuevo,
            boolean perdioAutenticador,
            String huellaDispositivo) {
        @Override
        public String toString() {
            return "Solicitud[pedidoId=" + pedidoId + "]";
        }
    }

    /** En que esta el pedido, para quien lo hizo. */
    public record Estado(
            String estado,
            java.util.Set<String> fotos,
            OffsetDateTime habilitadaDesde,
            OffsetDateTime resuelvenAntesDe,
            Integer comprobacionesQueFaltan) {}

    public CU09PedirClaveOlvidada.Recibido solicitar(Solicitud s, InvitacionesDeCuenta.Origen origen) {
        long inicio = piso.iniciar();
        try {
            ContextoSesion ctx = sistema(origen);
            OffsetDateTime ahora = ahora();
            Politica politica = enTransaccion(ctx, dsl -> codigos.politica(dsl, ahora));
            String destino = proteccion.normalizar(s.correoNuevo());
            String codigo = nuevoCodigo(politica.digitos());
            String delIdentificador = secretos.firmar(
                    "recuperacion-asistida-identificador",
                    s.identificador().strip().toLowerCase(java.util.Locale.ROOT));
            String delAparato = s.huellaDispositivo() == null
                    ? null
                    : secretos.firmar("recuperacion-asistida-aparato", s.huellaDispositivo());
            Optional<UUID> lugar = enTransaccion(ctx, dsl -> {
                if (topes.superados(dsl, destino, origen.ip(), delIdentificador, delAparato, ahora)) {
                    return Optional.<UUID>empty();
                }
                boolean creado = pedidos.crear(
                        dsl,
                        new RecuperacionAsistidaRepositorio.Nuevo(
                                s.pedidoId(),
                                cuentaDe(dsl, s.identificador())
                                        // Cerrada por el equipo: el recorrido es el de una cuenta que no existe.
                                        .filter(cuenta -> !cierres.viaCerrada(dsl, cuenta))
                                        .filter(cuenta -> !esDelPersonal(dsl, cuenta))
                                        .orElse(null),
                                destino,
                                huella("correo-nuevo", s.pedidoId(), codigo),
                                ahora.plusSeconds(politica.vigenciaSegundos()),
                                origen.ip(),
                                s.perdioAutenticador(),
                                delIdentificador,
                                delAparato),
                        ahora);
                return creado ? correo.lugar(dsl, origen.ip()) : Optional.<UUID>empty();
            });
            lugar.ifPresent(reserva ->
                    correo.mandar(destino, codigo, Duration.ofSeconds(politica.vigenciaSegundos()), reserva));
            return new CU09PedirClaveOlvidada.Recibido(
                    politica.vigenciaSegundos(), politica.esperaEntrePedidosSegundos());
        } finally {
            piso.completar(inicio);
        }
    }

    /** @return la credencial del pedido, o vacio si el codigo no sirve (el intento queda contado) */
    public Optional<String> confirmarCorreo(UUID id, String codigo, InvitacionesDeCuenta.Origen origen) {
        OffsetDateTime ahora = ahora();
        return enTransaccion(sistema(origen), dsl -> {
            Pedido p = pedidos.paraActualizar(dsl, id).orElse(null);
            int maximo = codigos.politica(dsl, ahora).intentos();
            if (p == null
                    || !("CORREO_POR_CONFIRMAR".equals(p.estado()) || "FOTOS_PENDIENTES".equals(p.estado()))
                    || !p.codigoExpiraEn().isAfter(ahora)
                    || p.codigoIntentos() >= maximo) {
                return Optional.empty();
            }
            if (!iguales(p.hashCodigo(), huella("correo-nuevo", id, codigo))) {
                pedidos.contarFallo(dsl, id);
                return Optional.empty();
            }
            // Repetirlo da otra credencial y la anterior deja de servir: solo sirve la ultima que recibio el telefono.
            String credencial = secretos.nonce();
            pedidos.confirmarCorreo(dsl, id, huella("credencial", id, credencial));
            return Optional.of(credencial);
        });
    }

    public Estado subirFoto(
            UUID id, String credencial, String cara, ContenidoEntrante foto, InvitacionesDeCuenta.Origen origen) {
        subidas.subir(id, cara, foto, sistema(origen), dsl -> suyo(pedidos.ver(dsl, id), credencial));
        return consultar(id, credencial, origen);
    }

    public Estado enviar(UUID id, String credencial, InvitacionesDeCuenta.Origen origen) {
        return enTransaccion(sistema(origen), dsl -> {
            Pedido p = suyo(pedidos.paraActualizar(dsl, id), credencial);
            if ("FOTOS_PENDIENTES".equals(p.estado())
                    && !pedidos.enviar(dsl, id, ahora(), ahora().minus(memoriaDelFreno))) {
                throw new ErrorDeNegocio(
                        CodigoError.de(9, 16), "Faltan fotos: tu documento por los dos lados y tu cara.");
            }
            return estado(pedidos.ver(dsl, id).orElseThrow());
        });
    }

    public Estado consultar(UUID id, String credencial, InvitacionesDeCuenta.Origen origen) {
        return enTransaccion(sistema(origen), dsl -> estado(suyo(pedidos.ver(dsl, id), credencial)));
    }

    /** Con las dos firmas y la espera cumplida: el codigo sale al correo nuevo. */
    public CodigoDeRecuperacionAsistida.Emitido pedirCodigoFinal(
            UUID id, String credencial, InvitacionesDeCuenta.Origen origen) {
        ContextoSesion ctx = sistema(origen);
        var emitido = enTransaccion(ctx, dsl -> {
            // Primero la persona y despues el expediente, como al frenar y al confirmar: al reves se trababan entre si.
            codigoFinal.serializar(dsl, suyo(pedidos.ver(dsl, id), credencial));
            Pedido p = suyo(pedidos.paraActualizar(dsl, id), credencial);
            if (!"LISTA".equals(estado(p).estado())) {
                throw pedidoInvalido();
            }
            return codigoFinal.emitir(dsl, p, origen, ctx, ahora());
        });
        codigoFinal.mandar(emitido);
        return emitido;
    }

    /** Lo que ve quien pide: los pasos internos del equipo se muestran como «en revision». */
    private Estado estado(Pedido p) {
        boolean cumplida = p.esperaHasta() != null && !p.esperaHasta().isAfter(ahora());
        String visible =
                switch (p.estado()) {
                    case "EN_REVISION", "VERIFICADA" -> p.enVivoDesde() != null ? "EN_VIVO" : "EN_REVISION";
                    case "APROBADA", "EMITIDA" -> cumplida ? "LISTA" : "EN_ESPERA";
                    default -> p.estado();
                };
        boolean enVivo = "EN_VIVO".equals(visible);
        return new Estado(
                visible,
                p.fotos(),
                p.esperaHasta(),
                enVivo ? p.enVivoDesde().plus(vigenciaDelPedido) : null,
                enVivo ? ("VERIFICADA".equals(p.estado()) ? 1 : 2) : null);
    }

    private Pedido suyo(Optional<Pedido> pedido, String credencial) {
        return pedido.filter(p -> p.hashCredencial() != null
                        && iguales(p.hashCredencial(), huella("credencial", p.id(), credencial)))
                .orElseThrow(CU09RecuperarConAyuda::pedidoInvalido);
    }

    private Optional<UUID> cuentaDe(DSLContext dsl, String identificador) {
        return identificador.indexOf('@') >= 0
                ? usuarios.porCorreo(dsl, identificador)
                : usuarios.porTelefono(dsl, identificador);
    }

    private boolean esDelPersonal(DSLContext dsl, UUID cuenta) {
        return usuarios.perfilDe(dsl, cuenta).esOperador() || personas.esPersonalInternoODeServicio(dsl, cuenta);
    }

    private String huella(String proposito, UUID id, String valor) {
        return secretos.firmar("recuperacion-asistida-" + proposito, id + ":" + valor);
    }

    private static boolean iguales(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.US_ASCII), b.getBytes(StandardCharsets.US_ASCII));
    }

    private String nuevoCodigo(int digitos) {
        StringBuilder codigo = new StringBuilder(digitos);
        for (int i = 0; i < digitos; i++) {
            codigo.append(azar.nextInt(10));
        }
        return codigo.toString();
    }

    private <T> T enTransaccion(ContextoSesion ctx, Function<DSLContext, T> acto) {
        return transaccion.execute(estado -> datos.conContexto(ctx, acto));
    }

    private static ContextoSesion sistema(InvitacionesDeCuenta.Origen origen) {
        return ContextoSesion.deSistema(CU09PedirClaveOlvidada.PROCESO, origen.traza());
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    /** Uno solo para credencial ajena, pedido inexistente y paso que no corresponde. */
    static ErrorDeNegocio pedidoInvalido() {
        return new ErrorDeNegocio(CodigoError.de(9, 15), "Ese pedido ya no sirve. Empeza uno nuevo.");
    }
}
