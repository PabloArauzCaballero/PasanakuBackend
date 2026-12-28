package bo.aportaya.grupos.dominio.puertos;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/**
 * Los hechos que este servicio necesita y no le pertenecen.
 *
 * <p>Un pasanaku se decide con datos de media plataforma: si el organizador esta
 * habilitado, si hay tarifario vigente, si quien pide esta al dia, cuanta reputacion
 * tiene, si esta restringido. **Nada de eso vive en el esquema de grupos**, y leerlo
 * donde vive seria el invariante 11.
 *
 * <p>Van todos juntos en un puerto y no en seis porque se preguntan juntos: el caso de
 * uso que crea un grupo necesita tres a la vez, y el que acepta a alguien, cuatro. Un
 * puerto por servicio obligaria a cada caso de uso a coordinar seis dependencias para
 * armar una sola decision.
 *
 * <p><b>Todo se resuelve ANTES de abrir la transaccion</b> (invariante 6). Y cuando un
 * servicio no contesta, la respuesta es la que no deja pasar: denegar por omision
 * (invariante 9).
 */
public interface HechosDeOtrosServicios {

    /**
     * Nombre completo, telefono y correo de quien hace la peticion, segun {@code identidad} (su propio perfil, con
     * su token). Los ve el organizador en la solicitud que entra por el enlace del grupo, para decidir si conoce a
     * la persona (decision del dueño 2026-10-20). Vacio si no hay respuesta.
     */
    default java.util.Optional<Contacto> contactoDeLaSesion() {
        return java.util.Optional.empty();
    }

    /** Lo que el organizador ve de quien pide unirse. Cualquier campo puede faltar. */
    record Contacto(String nombre, String telefono, String correo) {}

    /** El tarifario vigente de un codigo, o vacio si no hay. Lo dice {@code tarifas}. */
    java.util.Optional<UUID> tarifarioVigente(String codigo);

    /** ¿La licencia cubre este servicio? Lo dice {@code cumplimiento}. */
    boolean licenciaHabilita(String servicio);

    /** Como viene de pagos un participante. Lo dice {@code aportes}. */
    EstadoDePagos estadoDePagos(UUID participanteId);

    /** Lo mismo, pero vacio si {@code aportes} no contesto: para decidir una salida, «no se sabe» no es «no debe nada». */
    Optional<EstadoDePagos> estadoDePagosSiResponde(UUID participanteId);

    /** Lo que devuelve {@link #morososDelGrupo} cuando {@code aportes} no contesta: no es un conteo, es "sin dato". */
    int SIN_DATO_DE_MOROSOS = Integer.MAX_VALUE;

    /** Cuantos del grupo estan en mora. Lo dice {@code aportes}; {@link #SIN_DATO_DE_MOROSOS} si no contesta. */
    int morososDelGrupo(UUID grupoId);

    /**
     * El puntaje de reputacion EXACTO de quien hace la peticion. Lo dice {@code transparencia}, con el token de la
     * sesion, y solo para la propia persona: el de otra responde 403 (decision del dueño 2026-10-30, regla 90.2.8). La
     * reputacion de otra persona se lee como etapa ({@link #etapaDe}).
     */
    Reputacion reputacion(UUID usuarioId);

    /**
     * La etapa de una persona y el catalogo de etapas (2026-10-30). Lo dice {@code transparencia}: la etapa por su ruta
     * de servicio ({@code GET /reputacion/etapas/de-personas}, identidad {@code SERVICIO_GRUPOS}), nunca el puntaje
     * exacto, que solo ve su dueño (regla 90.2.8). El {@code puntaje} de {@link bo.aportaya.grupos.dominio.Etapas.DeLaPersona}
     * es el {@code desde} de esa etapa: como los tramos son contiguos, compararlo con la minima del grupo equivale a
     * comparar el puntaje. Vacio si no contesta, si contesta sin catalogo o sin etapa, o si no hay credencial de
     * servicio: quien llama NO deja entrar ni crear (falla cerrado, regla 98.2.4).
     */
    default java.util.Optional<bo.aportaya.grupos.dominio.Etapas.DeLaPersona> etapaDe(UUID usuarioId) {
        return java.util.Optional.empty();
    }

    /**
     * La etapa (codigo y nombre, nunca el puntaje) de varias personas a la vez, para el detalle del grupo (2026-10-30):
     * una sola consulta por detalle, no una por integrante. Lo dice {@code transparencia} por su ruta de servicio.
     * Vacio si no contesta o no hay credencial de servicio: el detalle sale sin etapas (es informativo). Una persona
     * sin etapa en la respuesta no esta en el mapa.
     */
    default java.util.Optional<java.util.Map<UUID, bo.aportaya.grupos.dominio.Etapas.Visible>> etapasDe(
            java.util.Collection<UUID> usuarios) {
        return java.util.Optional.empty();
    }

    /**
     * El catalogo de etapas, de la mas baja a la mas alta ({@code GET /reputacion/etapas}). No dice nada de ninguna
     * persona. Vacio si no contesta.
     */
    default java.util.Optional<java.util.List<bo.aportaya.grupos.dominio.Etapas.Etapa>> catalogoDeEtapas() {
        return java.util.Optional.empty();
    }

    /** Si esta en la lista de restriccion, y con cuanto sale. Lo dice {@code garantia}. */
    Restriccion restriccion(UUID usuarioId);

    /**
     * Si el destino pidio no recibir mas. Lo dice {@code notificaciones} a la identidad de servicio de grupos; el tope de
     * preguntas es de {@code quienInvita}. Antes de preguntar hay que haber comprobado que administra el grupo.
     */
    boolean contactoSuprimido(String identificador, String categoria, UUID quienInvita);

    /**
     * Como {@link #contactoSuprimido} pero sin disfrazar la caida: vacio SOLO si {@code notificaciones} no dio una
     * respuesta entendible. Lo usa la invitacion: sin saberlo no se envia nada, y se dice. Por omision responde como
     * {@link #contactoSuprimido}, para los dobles que no la distinguen.
     */
    default java.util.Optional<Boolean> contactoSuprimidoSiResponde(
            String identificador, String categoria, UUID quienInvita) {
        return java.util.Optional.of(contactoSuprimido(identificador, categoria, quienInvita));
    }

    /** El enlace de un solo uso de una invitacion. Lo emite {@code identidad} a nombre de {@code quienInvita}. */
    TokenInvitacion tokenDeInvitacion(UUID clave, UUID grupoId, String canal, String telefono, UUID quienInvita);

    /** Identidad coteja el secreto y el telefono con la sesion autenticada, sin consumir el enlace. */
    boolean enlaceDeInvitacionValido(UUID tokenId, String token, String telefonoE164, String kycMinimo);

    ConsumoInvitacion consumirInvitacion(UUID tokenId, UUID grupoId, UUID clave, String token);

    /**
     * Revoca el enlace de una invitacion. Es idempotente para el emisor; falso si no se pudo
     * revocar (no es suyo, ya se consumio o {@code identidad} no respondio): quien llama no
     * debe dar la invitacion por revocada.
     */
    boolean revocarTokenDeInvitacion(UUID tokenId, UUID quienInvita);

    /**
     * Nivel de KYC vigente de una persona (NINGUNO, BASICO, INTERMEDIO, COMPLETO). Lo dice
     * {@code identidad}. Sin respuesta, o con un nivel desconocido, vale NINGUNO: denegar por omision. Es lo que usan
     * el alta de grupo y la postulacion; el traspaso distingue la caida con {@link #nivelDeKycSiResponde}.
     */
    String nivelDeKyc(UUID usuarioId);

    /**
     * Como {@link #nivelDeKyc} pero sin disfrazar la caida: vacio SOLO si {@code identidad} no contesto (red, circuito
     * abierto, 5xx, cuerpo ilegible u otro rechazo que no sea «no existe»); una persona sin KYC es {@code NINGUNO}, no
     * vacio. Lo usa el traspaso (D26): la caida es 503 reintentable, no un KYC no aprobado (regla 98.2.4: falla
     * cerrada, pero con su causa). Por omision responde como {@link #nivelDeKyc}, para los dobles que no la distinguen.
     */
    default java.util.Optional<String> nivelDeKycSiResponde(UUID usuarioId) {
        return java.util.Optional.of(nivelDeKyc(usuarioId));
    }

    record TokenInvitacion(UUID tokenId, String token, java.time.OffsetDateTime expiraEn) {
        @Override
        public String toString() {
            return "TokenInvitacion[tokenId=" + tokenId + ", token=REDACTADO]";
        }
    }

    record ConsumoInvitacion(
            UUID tokenId, UUID grupoId, UUID usuarioId, UUID clave, java.time.OffsetDateTime consumidoEn) {}

    /**
     * Como viene de pagos alguien.
     *
     * <p>Quien no tiene obligaciones esta al dia: no deber nada porque todavia no se le
     * pidio nada no es estar en mora.
     */
    record EstadoDePagos(
            boolean alDia,
            BigDecimal totalAportado,
            BigDecimal deudaVigente,
            BigDecimal vencido,
            BigDecimal porAportar,
            int obligacionesAbiertas,
            boolean pagoEnProceso,
            String moneda) {}

    /** El puntaje, y si hay historial detras. Sin historial NO es puntaje cero. */
    record Reputacion(boolean tieneHistorial, BigDecimal puntaje) {}

    /**
     * {@code montoQueLaLevanta} es {@code null} cuando garantia (1.5.0) no puede dar una sola suma: hay deudas vivas en
     * mas de una moneda. En ese caso {@code vigente} es siempre {@code true} (R7-31).
     *
     * <p>{@code confirmada} es falso cuando garantia no contesto: tampoco deja pasar, pero no se le dice a la persona
     * que tiene una restriccion que nadie confirmo.
     */
    record Restriccion(boolean vigente, BigDecimal montoQueLaLevanta, boolean confirmada) {
        public Restriccion(boolean vigente, BigDecimal montoQueLaLevanta) {
            this(vigente, montoQueLaLevanta, true);
        }

        /** Sin respuesta de garantia. */
        public static Restriccion sinConfirmar() {
            return new Restriccion(true, null, false);
        }

        /** No se entra, y no se afirma una restriccion que nadie confirmo: 503, se puede reintentar. */
        public static ServicioNoDisponible errorSinConfirmar() {
            return new ServicioNoDisponible(
                    CodigoError.de(68, 21),
                    "Ahora no podemos comprobar si podés entrar. No se hizo ningún cambio: probá de nuevo en unos minutos.",
                    60);
        }
    }
}
