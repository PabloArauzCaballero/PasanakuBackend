package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.ActoDeGobierno;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.CierreDeRecuperacionesRepositorio;
import bo.aportaya.identidad.infraestructura.CredencialRepositorio;
import bo.aportaya.identidad.infraestructura.FirmasDeRecuperacionRepositorio;
import bo.aportaya.identidad.infraestructura.FirmasDeRecuperacionRepositorio.ParaDecidir;
import bo.aportaya.identidad.infraestructura.RetencionPorRecuperacionRepositorio;
import bo.aportaya.identidad.web.generado.modelo.RecuperacionAsistida;
import bo.aportaya.identidad.web.generado.modelo.SalidaRecuperacionesAsistidas;
import bo.aportaya.plataforma.archivos.AlmacenDeArchivos;
import bo.aportaya.plataforma.archivos.ClaveObjeto;
import bo.aportaya.plataforma.archivos.ContenidoAlmacenado;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-09 §4b · el lado del equipo: una persona compara las fotos con el expediente y verifica; OTRA aprueba, y ahi empieza la
 * espera con el aviso a la duena. Ninguna de las dos puede ser la duena. Lo exigen este caso y la base (R-SEG-30).
 */
@Service
public class CU09DecidirRecuperacionAsistida {

    private final Datos datos;
    private final FirmasDeRecuperacionRepositorio firmas;
    private final RastroDeRecuperacionAsistida rastro;
    private final ReglasDeGobierno reglas;
    private final AccesoRepositorio accesos;
    private final CredencialRepositorio credenciales;
    private final CierreDeRecuperacionesRepositorio cierres;
    private final RetencionPorRecuperacionRepositorio retencion;
    private final AlmacenDeArchivos almacen;
    private final Reloj reloj;
    private final Duration espera;

    public CU09DecidirRecuperacionAsistida(
            Datos datos,
            FirmasDeRecuperacionRepositorio firmas,
            RastroDeRecuperacionAsistida rastro,
            ReglasDeGobierno reglas,
            AccesoRepositorio accesos,
            CredencialRepositorio credenciales,
            CierreDeRecuperacionesRepositorio cierres,
            RetencionPorRecuperacionRepositorio retencion,
            AlmacenDeArchivos almacen,
            Reloj reloj,
            @Value("${aportaya.acceso.recuperacion.enfriamiento:PT24H}") Duration espera) {
        this.datos = datos;
        this.firmas = firmas;
        this.rastro = rastro;
        this.reglas = reglas;
        this.accesos = accesos;
        this.credenciales = credenciales;
        this.cierres = cierres;
        this.retencion = retencion;
        this.almacen = almacen;
        this.reloj = reloj;
        this.espera = espera;
    }

    @Transactional
    public SalidaRecuperacionesAsistidas listar(
            String estado, int limite, OffsetDateTime antesDe, UUID antesDeId, ContextoSesion ctx, String ip) {
        List<RecuperacionAsistida> filas = comoEquipo(ctx, dsl -> {
            var leidas = firmas.listar(dsl, estado, limite + 1, antesDe, antesDeId);
            leidas.stream()
                    .map(RecuperacionAsistida::getUsuarioId)
                    .distinct()
                    .forEach(persona -> RastroDeLectura.registrar(
                            dsl,
                            ctx.usuarioId(),
                            persona,
                            "FICHA_PARTICIPANTE",
                            "CU-09: bandeja de recuperaciones asistidas",
                            ip,
                            ahora()));
            return leidas;
        });
        List<RecuperacionAsistida> pagina = filas.size() > limite ? filas.subList(0, limite) : filas;
        var salida = new SalidaRecuperacionesAsistidas(pagina);
        if (filas.size() > limite) {
            var ultima = pagina.get(limite - 1);
            salida.setSiguienteAntesDe(ultima.getEnviadaEn());
            salida.setSiguienteAntesDeId(ultima.getId());
        }
        return salida;
    }

    @Transactional
    public ContenidoAlmacenado foto(UUID id, String cara, ContextoSesion ctx, String ip) {
        String clave = comoEquipo(ctx, dsl -> {
            var foto = firmas.foto(dsl, id, cara).orElseThrow(CU09DecidirRecuperacionAsistida::noEncontrada);
            RastroDeLectura.registrar(
                    dsl,
                    ctx.usuarioId(),
                    foto.usuarioId(),
                    "FICHA_PARTICIPANTE",
                    "CU-09: foto de una recuperacion asistida",
                    ip,
                    ahora());
            return foto.clave();
        });
        return almacen.leer(ClaveObjeto.de(clave));
    }

    @Transactional
    public RecuperacionAsistida verificar(
            UUID id, String motivo, boolean enVivo, String evidenciaMfa, ContextoSesion ctx) {
        reglas.exigirStepUp(ctx, evidenciaMfa, ActoDeGobierno.VERIFICAR_RECUPERACION_DE_PERSONA, id);
        return comoEquipo(ctx, dsl -> {
            ParaDecidir p = decidible(tomar(dsl, id), ctx);
            if (ctx.usuarioId().equals(p.verificadaPor())) {
                return firmas.porId(dsl, id).orElseThrow();
            }
            exigirCorreoLibre(p);
            exigirEnVivo(p, enVivo);
            firmas.otroEnCurso(dsl, p.usuarioId(), id).ifPresent(otro -> {
                throw new ErrorDeNegocio(
                        CodigoError.de(9, 19),
                        "Hay otro pedido por esta cuenta que ya paso la verificacion. Resolve ese primero.",
                        java.util.Map.of("pedidoEnCurso", otro.toString()));
            });
            if (!firmas.verificar(dsl, id, ctx.usuarioId(), motivo, enVivo, ahora())) {
                throw noDecidible();
            }
            // Recien ahora, con la identidad comprobada por el equipo, se retiene la salida de plata.
            retencion.abrir(dsl, id, ahora());
            rastro.registrar(
                    dsl, RastroDeRecuperacionAsistida.Paso.VERIFICADA, id, p.usuarioId(), motivo, ctx, ahora());
            return firmas.porId(dsl, id).orElseThrow();
        });
    }

    @Transactional
    public RecuperacionAsistida aprobar(
            UUID id, String motivo, boolean enVivo, String evidenciaMfa, ContextoSesion ctx) {
        reglas.exigirStepUp(ctx, evidenciaMfa, ActoDeGobierno.APROBAR_RECUPERACION_DE_PERSONA, id);
        return comoEquipo(ctx, dsl -> {
            ParaDecidir p = decidible(tomar(dsl, id), ctx);
            if (ctx.usuarioId().equals(p.aprobadaPor())) {
                return firmas.porId(dsl, id).orElseThrow();
            }
            if (ctx.usuarioId().equals(p.verificadaPor())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(9, 17), "Vos verificaste la identidad: la aprobacion la da otra persona.");
            }
            exigirCorreoLibre(p);
            exigirEnVivo(p, enVivo);
            OffsetDateTime ahora = ahora();
            OffsetDateTime hasta = ahora.plus(espera);
            if (!firmas.aprobar(dsl, id, ctx.usuarioId(), motivo, enVivo, ahora, hasta)) {
                throw noDecidible();
            }
            rastro.registrar(dsl, RastroDeRecuperacionAsistida.Paso.APROBADA, id, p.usuarioId(), motivo, ctx, ahora);
            if (p.enVivo()) {
                // Dos personas ya la vieron. Quien tenga una sesion vieja deja de entrar, y no se le avisa como sigue.
                credenciales.cerrarSesiones(
                        dsl,
                        p.usuarioId(),
                        java.util.Optional.empty(),
                        "recuperacion aprobada con comprobacion en vivo",
                        ahora);
            } else {
                rastro.avisarEspera(dsl, p.usuarioId(), hasta, ctx);
            }
            return firmas.porId(dsl, id).orElseThrow();
        });
    }

    @Transactional
    public RecuperacionAsistida rechazar(UUID id, String motivo, ContextoSesion ctx) {
        return comoEquipo(ctx, dsl -> {
            ParaDecidir p = decidible(tomar(dsl, id), ctx);
            if (!firmas.rechazar(dsl, id, ctx.usuarioId(), motivo, ahora())) {
                throw noDecidible();
            }
            if (p.enVivo()) {
                cierres.cerrarLosDemas(dsl, p.usuarioId(), id);
            }
            retencion.cerrarTerminadas(dsl, ahora());
            rastro.registrar(dsl, RastroDeRecuperacionAsistida.Paso.RECHAZADA, id, p.usuarioId(), motivo, ctx, ahora());
            return firmas.porId(dsl, id).orElseThrow();
        });
    }

    /**
     * Rechazar uno en vivo cierra la via sin sesion de esa cuenta. La reabre quien vio a la duena, con su segundo factor; el
     * proximo pedido exige igual las dos comprobaciones.
     */
    @Transactional
    public RecuperacionAsistida reabrir(
            UUID id, String motivo, boolean enVivo, String evidenciaMfa, ContextoSesion ctx) {
        reglas.exigirStepUp(ctx, evidenciaMfa, ActoDeGobierno.APROBAR_RECUPERACION_DE_PERSONA, id);
        return comoEquipo(ctx, dsl -> {
            ParaDecidir p = decidible(tomar(dsl, id), ctx);
            exigirEnVivo(p, enVivo);
            if (cierres.reabrirVia(dsl, p.usuarioId(), ctx.usuarioId(), ahora())) {
                rastro.registrar(
                        dsl, RastroDeRecuperacionAsistida.Paso.VIA_REABIERTA, id, p.usuarioId(), motivo, ctx, ahora());
            }
            return firmas.porId(dsl, id).orElseThrow();
        });
    }

    /**
     * La politica de fila solo muestra este expediente al sistema: ni la duena ni un rol cualquiera lo leen. Que quien esta
     * en la sesion puede, lo decidio el permiso de la ruta; quien fue queda escrito en la fila y en la bitacora.
     */
    private <T> T comoEquipo(ContextoSesion ctx, java.util.function.Function<org.jooq.DSLContext, T> acto) {
        return datos.conContexto(ctx, dsl -> Datos.comoSistema(dsl, () -> acto.apply(dsl)));
    }

    /** Primero la persona y despues el expediente, como al frenar y al confirmar: al reves se trababan entre si. */
    private java.util.Optional<ParaDecidir> tomar(org.jooq.DSLContext dsl, UUID id) {
        firmas.personaDe(dsl, id).ifPresent(persona -> accesos.serializarPorUsuario(dsl, persona));
        return firmas.paraDecidir(dsl, id);
    }

    /** Nadie decide la recuperacion de su propia cuenta, aunque trabaje aca. */
    private static ParaDecidir decidible(java.util.Optional<ParaDecidir> fila, ContextoSesion ctx) {
        ParaDecidir p = fila.orElseThrow(CU09DecidirRecuperacionAsistida::noEncontrada);
        if (ctx.usuarioId().equals(p.usuarioId())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(9, 9), "No podes decidir tu propia solicitud: lo hace otra persona.");
        }
        return p;
    }

    private static void exigirCorreoLibre(ParaDecidir p) {
        if (p.correoAjeno()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(9, 18), "El correo nuevo ya es de otra cuenta: que la persona pida con otro.");
        }
    }

    private static void exigirEnVivo(ParaDecidir p, boolean enVivo) {
        if (p.enVivo() && !enVivo) {
            throw new ErrorDeNegocio(
                    CodigoError.de(9, 20),
                    "Este pedido se freno dos veces: hay que comprobar en vivo quien es antes de firmar.");
        }
    }

    private static ErrorDeNegocio noEncontrada() {
        return new ErrorDeNegocio(CodigoError.de(9, 11), "No encontramos esa solicitud.");
    }

    private static ErrorDeNegocio noDecidible() {
        return new ErrorDeNegocio(CodigoError.de(9, 12), "Esa solicitud ya fue decidida o venció.");
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
