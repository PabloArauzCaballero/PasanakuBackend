package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.puertos.CorreoDeVerificacion;
import bo.aportaya.identidad.dominio.puertos.CupoDeCorreos;
import bo.aportaya.identidad.infraestructura.CorreoDelPerfilRepositorio;
import bo.aportaya.identidad.infraestructura.GeneradorDeCodigoDeCorreo;
import bo.aportaya.identidad.infraestructura.TextoDeVerificacion;
import bo.aportaya.identidad.infraestructura.VerificacionCorreoRepositorio;
import bo.aportaya.identidad.infraestructura.VinculoDeCorreoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-09 §6 · la persona agrega o cambia el correo de SU cuenta: vuelve a poner su clave, recibe un codigo en el correo
 * nuevo y lo confirma. Un correo que ya es de otra cuenta recibe la misma respuesta que uno libre y nunca se confirma.
 */
@Service
public class CorreoDelPerfil {

    private static final Logger BITACORA = LoggerFactory.getLogger(CorreoDelPerfil.class);
    /** El «usuario» de las consultas que miran correos de otras cuentas y codigos sin dueno todavia. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000001");

    private final Datos datos;
    private final ReidentificacionPorClave identidad;
    private final CambioDeCorreo cambio;
    private final CorreoDelPerfilRepositorio perfil;
    private final VerificacionCorreoRepositorio verificaciones;
    private final VinculoDeCorreoRepositorio vinculos = new VinculoDeCorreoRepositorio();
    private final ConsumoDelCodigoDeCorreo consumo;
    private final AvisarAlDuenioDelCorreo avisoAlDuenio;
    private final CorreoDeVerificacion envio;
    private final GeneradorDeCodigoDeCorreo codigos;
    private final CupoDeCorreos cupo;
    private final FueraDeLaRespuesta fuera;
    private final TransactionTemplate transaccion;
    private final Reloj reloj;
    private final PisoDeRespuesta piso;
    private final int porDia;

    public CorreoDelPerfil(
            Datos datos,
            ReidentificacionPorClave identidad,
            CambioDeCorreo cambio,
            CorreoDelPerfilRepositorio perfil,
            VerificacionCorreoRepositorio verificaciones,
            ConsumoDelCodigoDeCorreo consumo,
            AvisarAlDuenioDelCorreo avisoAlDuenio,
            CorreoDeVerificacion envio,
            GeneradorDeCodigoDeCorreo codigos,
            CupoDeCorreos cupo,
            FueraDeLaRespuesta fuera,
            TransactionTemplate transaccion,
            Reloj reloj,
            @Value("${aportaya.identidad.sin-enumeracion.piso-ms:0}") long pisoMs,
            @Value("${aportaya.identidad.correo-del-perfil.por-dia:5}") int porDia) {
        this.datos = datos;
        this.identidad = identidad;
        this.cambio = cambio;
        this.perfil = perfil;
        this.verificaciones = verificaciones;
        this.consumo = consumo;
        this.avisoAlDuenio = avisoAlDuenio;
        this.envio = envio;
        this.codigos = codigos;
        this.cupo = cupo;
        this.fuera = fuera;
        this.transaccion = transaccion;
        this.reloj = reloj;
        this.piso = new PisoDeRespuesta(pisoMs);
        this.porDia = porDia;
    }

    public record CodigoPedido(UUID verificacionId, String destinoEnmascarado, OffsetDateTime expiraEn) {}

    public CodigoPedido pedirCodigo(
            String destino, char[] clave, UUID pedido, InvitacionesDeCuenta.Origen origen, ContextoSesion ctx) {
        String correo = normalizar(destino);
        cambio.exigirCuentaPropia(ctx);
        if (!identidad.coincide(clave, ctx, origen)) {
            throw new ErrorDeNegocio(CodigoError.de(9, 1), "La clave actual no coincide.");
        }
        if (cambio.verificadoDe(ctx).filter(correo::equalsIgnoreCase).isPresent()) {
            throw new ErrorDeNegocio(CodigoError.de(9, 17), "Ese ya es el correo de tu cuenta.");
        }
        long inicio = piso.iniciar();
        try {
            return mandar(correo, pedido, origen, ctx);
        } finally {
            piso.completar(inicio);
        }
    }

    // El contexto se usa desde otro hilo: es un valor, no la sesion del pedido.
    private CodigoPedido mandar(String correo, UUID pedido, InvitacionesDeCuenta.Origen origen, ContextoSesion ctx) {
        ContextoSesion sistema = ContextoSesion.deSistema(PROCESO, ctx.traza());
        OffsetDateTime ahora = ahora();
        String clave = CorreoDelPerfilRepositorio.clave(ctx.usuarioId(), pedido);
        var preparada = transaccion.execute(t -> datos.conContexto(sistema, dsl -> {
            dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "correo-perfil:" + ctx.usuarioId());
            if (perfil.pedidosDesde(dsl, ctx.usuarioId(), clave, ahora.minusDays(1)) >= porDia) {
                throw new ErrorDeNegocio(CodigoError.de(9, 16), "Ya pediste muchos codigos hoy. Proba manana.");
            }
            return verificaciones.prepararConClave(correo, clave, origen.ip(), origen.agente(), ahora, sistema, null);
        }));
        var salida = preparada.salida();
        if (preparada.nueva()) {
            transaccion.executeWithoutResult(
                    t -> verificaciones.marcarEnviada(salida.verificacionId(), ahora, sistema));
            // Libre o de otra cuenta, se responde ya: lo que difiere entre los dos pasa despues, en otro hilo.
            fuera.ejecutar("codigo del correo del perfil", () -> {
                try {
                    boolean ajeno = transaccion.execute(t ->
                            datos.conContexto(sistema, dsl -> vinculos.esDeOtraCuenta(dsl, correo, ctx.usuarioId())));
                    if (ajeno) {
                        avisoAlDuenio.avisar(correo, sistema);
                    } else if (codigos.seEnviaPorCorreo()) {
                        envio.enviarCodigo(correo, preparada.codigo(), Duration.between(ahora, salida.expiraEn()));
                    }
                } catch (RuntimeException fallo) {
                    cupo.devolver(preparada.reserva(), fallo);
                    throw fallo;
                }
            });
        }
        return new CodigoPedido(salida.verificacionId(), salida.destinoEnmascarado(), salida.expiraEn());
    }

    /** Repetirlo con el correo ya cambiado no cambia nada. Devuelve el destino enmascarado. */
    public String confirmar(
            UUID verificacionId,
            String destino,
            String codigo,
            InvitacionesDeCuenta.Origen origen,
            ContextoSesion ctx) {
        String correo = normalizar(destino);
        ContextoSesion sistema = ContextoSesion.deSistema(PROCESO, ctx.traza());
        cambio.exigirCuentaPropia(ctx);
        if (!esSuyo(verificacionId, ctx.usuarioId(), sistema)) {
            throw new ErrorDeNegocio(CodigoError.de(1, 9), "El codigo no existe.");
        }
        if (cambio.verificadoDe(ctx).filter(correo::equalsIgnoreCase).isPresent()) {
            return TextoDeVerificacion.enmascarar(correo);
        }
        // Un codigo malo cuenta su intento aunque responda con error: va en su propia transaccion.
        consumo.ejecutar(verificacionId, correo, codigo, origen.ip(), origen.agente(), sistema);
        cambio.aplicar(verificacionId, correo, ctx).ifPresent(this::avisarAlAnterior);
        return TextoDeVerificacion.enmascarar(correo);
    }

    private boolean esSuyo(UUID verificacionId, UUID persona, ContextoSesion sistema) {
        return transaccion.execute(
                t -> datos.conContexto(sistema, dsl -> perfil.esDeEstaCuenta(dsl, verificacionId, persona)));
    }

    /** Despues del cambio: si el aviso no sale, el cambio queda igual y no se registra la casilla. */
    private void avisarAlAnterior(String anterior) {
        try {
            envio.avisarCorreoCambiado(anterior);
        } catch (RuntimeException fallo) {
            BITACORA.warn(
                    "el aviso al correo anterior no salio ({})",
                    fallo.getClass().getSimpleName());
        }
    }

    private static String normalizar(String correo) {
        return correo.strip().toLowerCase(Locale.ROOT);
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
