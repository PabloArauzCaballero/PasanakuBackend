package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.puertos.CorreoDeVerificacion;
import bo.aportaya.identidad.infraestructura.ClaveOlvidadaRepositorio;
import bo.aportaya.identidad.infraestructura.ClaveOlvidadaRepositorio.Politica;
import bo.aportaya.identidad.infraestructura.ProteccionDeVerificacionCorreo;
import bo.aportaya.identidad.infraestructura.RecuperacionAsistidaRepositorio;
import bo.aportaya.identidad.infraestructura.RecuperacionAsistidaRepositorio.Pedido;
import bo.aportaya.identidad.infraestructura.SecretoDeInvitacion;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.archivos.AlmacenDeArchivos;
import bo.aportaya.plataforma.archivos.AmbitoArchivo;
import bo.aportaya.plataforma.archivos.ContenidoEntrante;
import bo.aportaya.plataforma.archivos.DestinoDeObjeto;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-09 §4b · quien perdio el telefono o el correo pide su cuenta sin haber ingresado: confirma un correo nuevo, manda las
 * fotos y espera. Nada de esto cambia la cuenta ni la frena: eso recien pasa con dos firmas del equipo, la espera cumplida y
 * el codigo que sale al correo nuevo.
 *
 * <p>El recorrido es el mismo exista o no la cuenta: el pedido se guarda igual, sin persona, y vence solo.
 */
@Service
public class CU09RecuperarConAyuda {

    private static final Logger LOG = LoggerFactory.getLogger(CU09RecuperarConAyuda.class);

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final UsuarioRepositorio usuarios;
    private final RecuperacionAsistidaRepositorio pedidos;
    private final ClaveOlvidadaRepositorio codigos;
    private final CodigoDeRecuperacionAsistida codigoFinal;
    private final ProteccionDeVerificacionCorreo proteccion;
    private final SecretoDeInvitacion secretos;
    private final CorreoDeVerificacion correo;
    private final AlmacenDeArchivos almacen;
    private final Reloj reloj;
    private final int pedidosPorDia;
    private final int subidasPorPedido;
    private final int pedidosPorOrigen;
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
            CorreoDeVerificacion correo,
            AlmacenDeArchivos almacen,
            Reloj reloj,
            @Value("${aportaya.acceso.recuperacion.asistidas-por-correo-y-dia:3}") int pedidosPorDia,
            @Value("${aportaya.acceso.recuperacion.fotos-por-pedido:12}") int subidasPorPedido,
            @Value("${aportaya.acceso.recuperacion.asistidas-por-origen-y-dia:30}") int pedidosPorOrigen,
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
        this.almacen = almacen;
        this.reloj = reloj;
        this.pedidosPorDia = pedidosPorDia;
        this.subidasPorPedido = subidasPorPedido;
        this.pedidosPorOrigen = pedidosPorOrigen;
        this.piso = new PisoDeRespuesta(pisoMs);
    }

    public record Solicitud(UUID pedidoId, String identificador, String correoNuevo, boolean perdioAutenticador) {
        @Override
        public String toString() {
            return "Solicitud[pedidoId=" + pedidoId + "]";
        }
    }

    /** En que esta el pedido, para quien lo hizo. */
    public record Estado(String estado, java.util.Set<String> fotos, OffsetDateTime habilitadaDesde) {}

    public CU09PedirClaveOlvidada.Recibido solicitar(Solicitud s, InvitacionesDeCuenta.Origen origen) {
        long inicio = piso.iniciar();
        try {
            ContextoSesion ctx = sistema(origen);
            OffsetDateTime ahora = ahora();
            Politica politica = enTransaccion(ctx, dsl -> codigos.politica(dsl, ahora));
            String destino = proteccion.normalizar(s.correoNuevo());
            String codigo = nuevoCodigo(politica.digitos());
            boolean creado = enTransaccion(ctx, dsl -> {
                if (pedidos.pedidosDelDiaA(dsl, destino, ahora) >= pedidosPorDia
                        || pedidos.pedidosDelDiaDesde(dsl, origen.ip(), ahora) >= pedidosPorOrigen) {
                    return false;
                }
                return pedidos.crear(
                        dsl,
                        new RecuperacionAsistidaRepositorio.Nuevo(
                                s.pedidoId(),
                                cuentaDe(dsl, s.identificador()).orElse(null),
                                destino,
                                huella("correo-nuevo", s.pedidoId(), codigo),
                                ahora.plusSeconds(politica.vigenciaSegundos()),
                                origen.ip(),
                                s.perdioAutenticador()),
                        ahora);
            });
            if (creado) {
                mandar(destino, codigo, Duration.ofSeconds(politica.vigenciaSegundos()));
            }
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

    /** Primero el archivo y despues la fila: si la base falla queda un objeto suelto, nunca una fila que no abre. */
    public Estado subirFoto(
            UUID id, String credencial, String cara, ContenidoEntrante foto, InvitacionesDeCuenta.Origen origen) {
        ContextoSesion ctx = sistema(origen);
        // La subida se cuenta y se confirma en la base antes de tocar el almacen.
        Optional<String> anterior = enTransaccion(ctx, dsl -> {
            suyo(pedidos.ver(dsl, id), credencial);
            if (!pedidos.reservarSubida(dsl, id, subidasPorPedido)) {
                throw pedidoInvalido();
            }
            return pedidos.claveDe(dsl, id, cara);
        });
        var guardado = almacen.guardar(
                foto,
                AmbitoArchivo.IDENTIDAD,
                DestinoDeObjeto.deExpediente(id, "recuperacion-" + cara.toLowerCase(java.util.Locale.ROOT)));
        Estado estado = enTransaccion(ctx, dsl -> {
            if (!pedidos.anotarFoto(dsl, id, cara, guardado.clave().toString())) {
                throw pedidoInvalido();
            }
            return estado(pedidos.ver(dsl, id).orElseThrow());
        });
        anterior.ifPresent(clave -> almacen.marcarDeBaja(
                bo.aportaya.plataforma.archivos.ClaveObjeto.de(clave), "reemplazada por otra foto del mismo pedido"));
        return estado;
    }

    public Estado enviar(UUID id, String credencial, InvitacionesDeCuenta.Origen origen) {
        return enTransaccion(sistema(origen), dsl -> {
            Pedido p = suyo(pedidos.paraActualizar(dsl, id), credencial);
            if ("FOTOS_PENDIENTES".equals(p.estado()) && !pedidos.enviar(dsl, id, ahora())) {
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
                    case "VERIFICADA" -> "EN_REVISION";
                    case "APROBADA", "EMITIDA" -> cumplida ? "LISTA" : "EN_ESPERA";
                    default -> p.estado();
                };
        return new Estado(visible, p.fotos(), p.esperaHasta());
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

    /** Sale siempre, exista o no la cuenta: que falle el proveedor no cambia la respuesta. */
    private void mandar(String destino, String codigo, Duration vigencia) {
        try {
            correo.enviarCodigoDeRecuperacionAsistida(destino, codigo, vigencia);
        } catch (RuntimeException fallo) {
            LOG.warn(
                    "recuperacion asistida: no salio el codigo ({})",
                    fallo.getClass().getSimpleName());
        }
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
