package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.AlcanceDeCuenta;
import bo.aportaya.identidad.dominio.puertos.CorreoDeCuenta;
import bo.aportaya.identidad.dominio.puertos.CupoDeCorreos;
import bo.aportaya.identidad.infraestructura.TokensDeCuentaRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Emite la invitacion de un solo uso del operador y la manda a su correo institucional DESPUES del commit
 * (P-1, P-4). Lo usan el alta y el trabajo de recuperacion, dentro de su propia transaccion.
 */
@Service
public class EmisorDeInvitaciones implements InvitadorDeOperador {

    private final TokensDeCuentaRepositorio tokens;
    private final CorreoDeCuenta correo;
    private final BitacoraDeCuenta bitacora;
    private final CupoDeCorreos cupo;
    private final Reloj reloj;
    private final RegistroDeEnvios envios;
    private final String urlDelBackoffice;

    /** The operator invitation link base ({@code URL_BACKOFFICE} in Coolify). */
    static final String PROPIEDAD = "aportaya.acceso.url-backoffice";

    /**
     * {@code entornoDescartable} is {@code aportaya.entorno.descartable}, the only switch that marks a development or test
     * machine (F1.L4.M03). The Spring profile is not used: TEST is a deployed environment and runs with {@code local}.
     */
    public EmisorDeInvitaciones(
            TokensDeCuentaRepositorio tokens,
            CorreoDeCuenta correo,
            BitacoraDeCuenta bitacora,
            CupoDeCorreos cupo,
            Reloj reloj,
            RegistroDeEnvios envios,
            @Value("${aportaya.entorno.descartable:false}") boolean entornoDescartable,
            @Value("${" + PROPIEDAD + ":}") String urlDelBackoffice) {
        this.tokens = tokens;
        this.correo = correo;
        this.bitacora = bitacora;
        this.cupo = cupo;
        this.reloj = reloj;
        this.envios = envios;
        String limpia = validarUrlDelBackoffice(entornoDescartable, urlDelBackoffice);
        this.urlDelBackoffice = limpia.endsWith("/") ? limpia.substring(0, limpia.length() - 1) : limpia;
    }

    /**
     * Fail closed at startup (rule 90.3.4): the URL is always mandatory and absolute; in a deployed environment it must
     * also be https and not the local machine. Otherwise every invitation would carry a broken link, or a one-time
     * credential to a page anyone on the network can alter. Messages name the variable, never echo the value.
     */
    static String validarUrlDelBackoffice(boolean entornoDescartable, String url) {
        String limpia = url == null ? "" : url.trim();
        if (limpia.isEmpty()) {
            throw new IllegalStateException(PROPIEDAD + " (URL_BACKOFFICE) es obligatoria: sin ella la invitacion del"
                    + " operador sale con un enlace roto. Fail closed (regla 90.3.4).");
        }
        if (!(limpia.startsWith("https://") || limpia.startsWith("http://"))) {
            throw new IllegalStateException(PROPIEDAD + " (URL_BACKOFFICE) tiene que ser una URL http(s) absoluta.");
        }
        if (!entornoDescartable && esLocalhost(limpia)) {
            throw new IllegalStateException(PROPIEDAD + " (URL_BACKOFFICE) apunta a localhost en un entorno desplegado:"
                    + " el enlace del operador no llevaria a ningun backoffice. Fail closed (regla 90.3.4).");
        }
        if (!entornoDescartable && !limpia.startsWith("https://")) {
            throw new IllegalStateException(
                    PROPIEDAD + " (URL_BACKOFFICE) tiene que ser https en un entorno desplegado:"
                            + " el enlace lleva una credencial de un solo uso.");
        }
        return limpia;
    }

    /** The host of the URL is the machine itself ({@code localhost}, {@code 127.x}, {@code [::1]}). */
    static boolean esLocalhost(String url) {
        String resto = url.substring(url.indexOf("://") + 3).toLowerCase(Locale.ROOT);
        int fin = resto.length();
        for (char corte : new char[] {'/', '?', '#'}) {
            int i = resto.indexOf(corte);
            if (i >= 0 && i < fin) {
                fin = i;
            }
        }
        String autoridad = resto.substring(0, fin);
        String host = autoridad.substring(autoridad.lastIndexOf('@') + 1);
        if (host.startsWith("[")) {
            return host.startsWith("[::1]");
        }
        int dosPuntos = host.indexOf(':');
        if (dosPuntos >= 0) {
            host = host.substring(0, dosPuntos);
        }
        return host.equals("localhost") || host.endsWith(".localhost") || host.startsWith("127.");
    }

    /**
     * Emite el token y manda el correo al correo institucional DESPUES del commit. Lo llama el alta (P-1)
     * y el trabajo de recuperacion (P-4) dentro de su propia transaccion.
     *
     * @return el id del token emitido (para enlazarlo al expediente); nunca su valor
     */
    public UUID emitirYEnviar(
            DSLContext dsl,
            UUID usuarioId,
            AlcanceDeCuenta alcance,
            BitacoraDeCuenta.Accion accion,
            BitacoraDeCuenta.Actor actor,
            String motivo,
            UUID correlacion,
            String ip,
            String agente) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        String destino = dsl.fetchOptional("SELECT correo FROM identidad.usuario WHERE id = ?", usuarioId)
                .map(fila -> fila.get(0, String.class))
                .filter(c -> c != null && !c.isBlank())
                .orElseThrow(() -> new IllegalStateException(
                        "El operador " + usuarioId + " no tiene un correo institucional registrado"));
        var emitido = tokens.emitir(dsl, usuarioId, alcance, destino, ahora, ip, agente, correlacion);
        bitacora.registrar(
                dsl,
                accion,
                usuarioId,
                actor,
                motivo,
                Map.of("alcance", alcance.name(), "venceEn", emitido.expiraEn().toString()),
                correlacion,
                ahora);
        String enlace = enlace(urlDelBackoffice, emitido.token());
        Duration vigencia = Duration.between(ahora, emitido.expiraEn());
        DespuesDelCommit.ejecutar("invitacion " + alcance, () -> {
            conLugar(cupo.paraInvitar(usuarioId), () -> correo.enviarInvitacion(destino, enlace, alcance, vigencia));
            envios.enviado(emitido.tokenId());
        });
        return emitido.tokenId();
    }

    /**
     * El enlace del correo con la URL base de SU proposito (MKT Ola 2, CU-145): el operador entra por el backoffice
     * ({@code aportaya.acceso.url-backoffice}) y el socio por el portal de socios
     * ({@code aportaya.acceso.url-portal-socios}). El token va en el fragmento: el navegador no lo manda al servidor y
     * no queda en ningun registro de acceso (regla 90.2.2).
     */
    public static String enlace(String urlBase, String token) {
        String base = urlBase.endsWith("/") ? urlBase.substring(0, urlBase.length() - 1) : urlBase;
        return base + "/acceso/invitacion#token=" + token;
    }

    /**
     * Manda una invitacion de SOCIO ya emitida DESPUES del commit (si la transaccion se revierte, no sale nada). Lo usa
     * la invitacion del socio, que emite su propio token ({@code INVITACION_SOCIO}) con la URL del portal, y sale con
     * el texto del portal de socios, no con el del backoffice (R0-H4).
     */
    public void enviarDespuesDelCommit(
            Invitado invitado, String destino, String urlBase, String token, Duration vigencia) {
        String enlace = enlaceDeSocio(urlBase, token);
        DespuesDelCommit.ejecutar(
                "invitacion de socio",
                () -> conLugar(
                        cupo.paraInvitarDeSocio(invitado.usuarioId(), invitado.negocioId()),
                        () -> correo.enviarInvitacionDeSocio(destino, enlace, vigencia)));
    }

    /** A quien se le escribe y que negocio lo pidio; en un reenvio el negocio no viene. */
    public record Invitado(UUID usuarioId, UUID negocioId) {}

    /** Sin lugar en el cupo no se manda y la invitacion queda «sin confirmar»: se reenvia desde la pantalla. */
    private void conLugar(CupoDeCorreos.Lugar lugar, Runnable envio) {
        if (!lugar.hay()) {
            throw new SinLugarParaElCorreo();
        }
        try {
            envio.run();
        } catch (RuntimeException fallo) {
            cupo.devolver(lugar.reserva(), fallo);
            throw fallo;
        }
    }

    /** Su nombre es lo que queda en el registro ({@link DespuesDelCommit}). */
    static final class SinLugarParaElCorreo extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    /**
     * E7 (C7) · el portal de socios abre la invitacion en {@code /invitacion}, no en {@code /acceso/invitacion} como el
     * backoffice: con esa ruta el portal redirigia al ingreso y el token se perdia.
     */
    public static String enlaceDeSocio(String urlBase, String token) {
        String base = urlBase.endsWith("/") ? urlBase.substring(0, urlBase.length() - 1) : urlBase;
        return base + "/invitacion#token=" + token;
    }

    /** E7 (C8) · a quien ya entra con su clave y su segundo factor: un aviso sin credencial, despues del commit. */
    public void avisarAccesoDeSocio(Invitado invitado, String destino, String urlBase) {
        DespuesDelCommit.ejecutar(
                "aviso de acceso de socio",
                () -> conLugar(
                        cupo.paraInvitarDeSocio(invitado.usuarioId(), invitado.negocioId()),
                        () -> correo.enviarAvisoDeSocio(destino, urlBase)));
    }

    @Override
    public void invitar(DSLContext dsl, UUID operadorId, ContextoSesion quienLoDioDeAlta, String motivo) {
        emitirYEnviar(
                dsl,
                operadorId,
                AlcanceDeCuenta.ALTA,
                BitacoraDeCuenta.Accion.INVITACION_EMITIDA,
                new BitacoraDeCuenta.Actor(
                        quienLoDioDeAlta.usuarioId(), quienLoDioDeAlta.rol(), BitacoraDeCuenta.ORIGEN_PANEL),
                motivo,
                UUID.fromString(quienLoDioDeAlta.traza().id()),
                "0.0.0.0",
                "panel-de-administracion");
    }
}
