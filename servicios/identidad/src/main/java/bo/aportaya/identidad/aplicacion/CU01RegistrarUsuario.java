package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.AperturaDeCuenta;
import bo.aportaya.identidad.dominio.CanalDeVerificacion;
import bo.aportaya.identidad.dominio.DatosDeLaPersona;
import bo.aportaya.identidad.dominio.DocumentoDeIdentidad;
import bo.aportaya.identidad.dominio.puertos.ExpedienteEnKyc;
import bo.aportaya.identidad.dominio.puertos.HasheadorDeCredencial;
import bo.aportaya.identidad.infraestructura.RegistroRepositorio;
import bo.aportaya.identidad.infraestructura.VerificacionCorreoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Ids;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * CU-01 · Registro y apertura de billetera — <b>la parte que es de {@code identidad}</b>.
 *
 * <h2>Por que no es una saga</h2>
 *
 * El caso de uso toca cuatro esquemas: {@code identidad} (usuario, documento,
 * verificacion), {@code cumplimiento} (debida diligencia, calificacion de riesgo,
 * expediente), {@code nucleo_financiero} (cuenta de billetera) y {@code auditoria}
 * (listas restrictivas). Ninguno es dueño de todo, y {@code svc_identidad} no puede
 * escribir en los otros tres — invariante 11.
 *
 * <p>La tentacion es llamarlo saga. <b>No lo es, y el propio proyecto lo dice:</b>
 * {@code estado_saga} existe solo en {@code aportes}, {@code entregas},
 * {@code garantia} y {@code tarifas}, y el recetario §8b acota la saga a «cuando hay
 * dinero en vuelo». En una apertura de cuenta no hay dinero en vuelo: hay una cuenta
 * que se abre en cero.
 *
 * <p>Lo que si hay es <b>coreografia por eventos</b>, que es para lo que existe el
 * outbox: {@code identidad} crea al usuario en una transaccion local y emite
 * {@code identidad.usuario_registrado}; {@code cumplimiento} y
 * {@code nucleo-financiero} lo consumen y hacen lo suyo. Cada uno escribe en su
 * esquema, cada uno con su transaccion, y ninguno necesita permiso sobre el ajeno.
 *
 * <p>El usuario nace {@code PENDIENTE_VERIFICACION} y <b>no opera</b> hasta que esos
 * dos respondan. Esa espera no es una limitacion del diseño: es lo que el caso de uso
 * pide cuando dice que queda habilitado «solo dentro de los limites que le
 * corresponden por ese nivel de conocimiento». Marcarlo activo antes seria prometer
 * una habilitacion que todavia nadie evaluo.
 *
 * <h2>H4.S3.M4 · el documento es de kyc (AMB-F11)</h2>
 *
 * <p>La app no cambia: el alta sigue llegando aca con el documento en el cuerpo. Pero el documento y su verificacion
 * viven en {@code kyc}, asi que el alta los reenvia por la API interna de kyc, sincronica e idempotente, y en este
 * orden (98.3.5: lo irreversible al final, nada a medias):
 *
 * <ol>
 *   <li>Lo que se rechaza primero, como antes: documento vencido y telefono con cuenta.
 *   <li><b>kyc dice si el documento esta libre</b> (su indice {@code UNIQUE} es el que decide, AMB-F2). Repetido: el
 *       MISMO {@code AP-CU01-03} con {@code campo = documento} de siempre. kyc no responde: {@code AP-CU01-13}. En los
 *       dos casos todavia no se escribio nada.
 *   <li>La cuenta, la credencial, los consentimientos y el evento, en UNA transaccion de identidad
 *       ({@link AperturaDelAlta}).
 *   <li>Ya con la cuenta comprometida, <b>kyc registra el documento</b> (clave de idempotencia = la persona). Si
 *       falla (kyc cayo justo, o otra alta gano el documento en el medio), se reintenta una vez —es idempotente— y si
 *       sigue fallando se <b>compensa</b>: la cuenta vuelve a {@code INCOMPLETO_KYC}, el estado de la cuenta abierta
 *       sin documento, y la persona lo envia cuando quiera (CU-02 diferido). No se responde un error: la cuenta ya
 *       existe, y un error invitaria a repetir un alta que ya no se puede repetir.
 *   <li>El borrador del alta se borra en kyc; si falla, vence solo.
 * </ol>
 */
@Service
public class CU01RegistrarUsuario {

    private static final Logger BITACORA = LoggerFactory.getLogger(CU01RegistrarUsuario.class);

    private final AperturaDelAlta apertura;
    private final ExpedienteEnKyc kyc;
    private final Reloj reloj;
    private final PisoDeRespuesta piso;
    private final int edadMinima;

    @Autowired
    public CU01RegistrarUsuario(
            AperturaDelAlta apertura,
            ExpedienteEnKyc kyc,
            Reloj reloj,
            @org.springframework.beans.factory.annotation.Value("${aportaya.identidad.sin-enumeracion.piso-ms:0}")
                    long pisoMs,
            @org.springframework.beans.factory.annotation.Value("${aportaya.identidad.edad-minima:18}")
                    int edadMinima) {
        this(apertura, kyc, reloj, new PisoDeRespuesta(pisoMs), edadMinima);
    }

    CU01RegistrarUsuario(
            AperturaDelAlta apertura, ExpedienteEnKyc kyc, Reloj reloj, PisoDeRespuesta piso, int edadMinima) {
        if (edadMinima < DatosDeLaPersona.MAYORIA_DE_EDAD) {
            throw new IllegalStateException("aportaya.identidad.edad-minima no puede bajar de la mayoria de edad");
        }
        this.edadMinima = edadMinima;
        this.apertura = apertura;
        this.kyc = kyc;
        this.reloj = reloj;
        this.piso = piso;
    }

    /** Armado a mano (pruebas): las mismas piezas de siempre mas el puerto hacia kyc. */
    public CU01RegistrarUsuario(
            Datos datos,
            RegistroRepositorio registros,
            Outbox outbox,
            Reloj reloj,
            Ids ids,
            HasheadorDeCredencial hasheador,
            VerificacionCorreoRepositorio verificacionesCorreo,
            int largoMinimoDeClave,
            int clavesQueNoSeRepiten,
            int maximoDePersonasDelPiloto,
            ExpedienteEnKyc kyc) {
        this(
                new AperturaDelAlta(
                        datos,
                        registros,
                        outbox,
                        reloj,
                        ids,
                        hasheador,
                        new ContactoConfirmadoDelAlta(verificacionesCorreo),
                        largoMinimoDeClave,
                        clavesQueNoSeRepiten,
                        maximoDePersonasDelPiloto,
                        3),
                kyc,
                reloj,
                PisoDeRespuesta.NINGUNO,
                DatosDeLaPersona.MAYORIA_DE_EDAD);
    }

    /**
     * F1.L4.M13 · sin enumeracion de cuentas: un telefono, un correo o un documento que ya tienen cuenta reciben la
     * MISMA respuesta (estado, cuerpo y margen de tiempo) que uno libre. Al dueno se le avisa por su canal verificado,
     * con tope; a quien escribe no se le dice nada. El paso siguiente de la app (subir las fotos con el token del alta)
     * es el que le explica, sin revelar nada, que si la cuenta ya era suya puede ingresar o recuperar su clave.
     */
    public SalidaRegistro ejecutar(EntradaRegistro entrada, ContextoSesion ctx) {
        long inicio = piso.iniciar();
        try {
            return abrirOSenuelo(entrada, ctx);
        } finally {
            piso.completar(inicio);
        }
    }

    private SalidaRegistro abrirOSenuelo(EntradaRegistro entrada, ContextoSesion ctx) {
        // Lo primero, y sin mirar ninguna cuenta: asi el rechazo no dice nada de lo que ya esta registrado.
        DatosDeLaPersona.exigir(
                entrada.nombres(), entrada.apellidos(), entrada.fechaNacimiento(), reloj.hoy(), edadMinima);

        // Sin documento la cuenta se abre igual, para conocer la app: la verificacion se
        // pide cuando la persona quiere operar con dinero (CU02IniciarVerificacion, en kyc).
        boolean conDocumento = entrada.documento() != null;

        // Un documento vencido no abre cuenta: se valida aca y no solo en la app. El
        // ultimo dia todavia vale (DocumentoDeIdentidad.vencidoAl).
        if (conDocumento && entrada.documento().vencidoAl(reloj.hoy())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(1, 7), "Tu documento esta vencido. Para abrir la cuenta hace falta uno vigente.");
        }

        var previo = apertura.antesDelDocumento(entrada, ctx);
        java.util.Set<UUID> duenios = new java.util.LinkedHashSet<>();
        previo.duenioDelTelefono().ifPresent(duenios::add);
        boolean documentoRepetido = false;
        if (conDocumento) {
            var documento = kyc.consultarDocumento(
                    entrada.documento().hashNumero(),
                    entrada.documento().lugarExpedicion(),
                    previo.incompletoExistente());
            if (!documento.libre()) {
                documentoRepetido = true;
                documento.titularId().ifPresent(duenios::add);
            }
        }

        var abierta = apertura.abrir(entrada, ctx, new AperturaDelAlta.Choques(duenios, documentoRepetido));
        if (abierta.senuelo()) {
            // Nada se escribio de esta persona: no hay documento que reenviar ni borrador que cerrar.
            return abierta.salida();
        }
        SalidaRegistro salida = abierta.salida();

        if (conDocumento && !documentoRegistrado(salida.usuarioId(), entrada)) {
            apertura.volverAIncompleto(salida.usuarioId(), ctx);
            salida = new SalidaRegistro(salida.usuarioId(), AperturaDeCuenta.INCOMPLETO_KYC);
        }
        if (entrada.correo() != null) {
            try {
                kyc.eliminarBorrador(entrada.correo());
            } catch (ErrorDeNegocio noSePudo) {
                // No es critico: el borrador vence solo a los siete dias. Ni el correo en el log.
                BITACORA.info("alta completa; el borrador no se pudo borrar en kyc ({})", noSePudo.codigo());
            }
        }
        return salida;
    }

    /** El paso 4: reenviar el documento a kyc, con UN reintento (es idempotente por persona). */
    private boolean documentoRegistrado(UUID usuarioId, EntradaRegistro entrada) {
        for (int intento = 1; intento <= 2; intento++) {
            try {
                kyc.registrarDocumentoDelAlta(usuarioId, entrada.documento(), entrada.numeroCifrado());
                return true;
            } catch (ErrorDeNegocio fallo) {
                BITACORA.warn(
                        "alta {}: kyc no registro el documento (intento {}, {})", usuarioId, intento, fallo.codigo());
                if (!"AP-CU01-13".equals(fallo.codigo().valor())) {
                    // Un rechazo del negocio (el documento lo gano otra alta en el medio) no mejora reintentando.
                    return false;
                }
            }
        }
        return false;
    }

    public record EntradaRegistro(
            String telefonoE164,
            String nombres,
            String apellidos,
            LocalDate fechaNacimiento,
            String correo,
            CanalDeVerificacion canalVerificacion,
            UUID verificacionCorreoId,
            /** {@code null} cuando la persona abre la cuenta sin documento (INCOMPLETO_KYC). */
            DocumentoDeIdentidad documento,
            String numeroCifrado,
            /** En claro y como {@code char[]}: se borra en cuanto se hashea. */
            char[] contrasena,
            List<UUID> aceptaContratos,
            boolean licenciaHabilitaBilletera,
            String ip,
            String agente,
            /** Solo con WHATSAPP: la confirmacion del celular (ADR-100). */
            UUID verificacionTelefonoId) {
        /** Sin confirmacion de celular. */
        public EntradaRegistro(
                String telefonoE164,
                String nombres,
                String apellidos,
                LocalDate fechaNacimiento,
                String correo,
                CanalDeVerificacion canalVerificacion,
                UUID verificacionCorreoId,
                DocumentoDeIdentidad documento,
                String numeroCifrado,
                char[] contrasena,
                List<UUID> aceptaContratos,
                boolean licenciaHabilitaBilletera,
                String ip,
                String agente) {
            this(
                    telefonoE164,
                    nombres,
                    apellidos,
                    fechaNacimiento,
                    correo,
                    canalVerificacion,
                    verificacionCorreoId,
                    documento,
                    numeroCifrado,
                    contrasena,
                    aceptaContratos,
                    licenciaHabilitaBilletera,
                    ip,
                    agente,
                    null);
        }

        /** El nombre entra limpio a todo el alta: lo que se valida es lo que se guarda. */
        public EntradaRegistro {
            nombres = DatosDeLaPersona.limpiar(nombres);
            apellidos = DatosDeLaPersona.limpiar(apellidos);
        }
    }

    public record SalidaRegistro(UUID usuarioId, AperturaDeCuenta estado) {}

    /** Para que la traza del alta se pueda seguir desde el primer registro. */
    public static Traza trazaNueva(Ids ids) {
        return Traza.nueva(ids);
    }
}
