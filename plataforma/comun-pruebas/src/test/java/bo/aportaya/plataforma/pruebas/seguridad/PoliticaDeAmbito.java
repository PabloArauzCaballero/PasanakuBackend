package bo.aportaya.plataforma.pruebas.seguridad;

import java.util.Map;

/**
 * La otra mitad de {@link PoliticaDeAcceso}: por cada operacion sobre una persona, que impide cruzar a otra. Lo que esta en
 * {@link #AMBITO} con estado {@code ABIERTO} es un hallazgo con duenio, no una aprobacion.
 */
final class PoliticaDeAmbito {

    private PoliticaDeAmbito() {}

    /** Quien responde por el que una operacion sobre «una persona» no cruce a otra. */
    enum Estado {
        /** El codigo lo verifica: el archivo contiene el patron. */
        CONTROL,
        /** Lo sostiene la politica de fila de la base (R-SEG, restricciones.sql). */
        POLITICA_DE_FILA,
        /** Falta el control, o no se pudo demostrar: tiene duenio y esta en la evidencia. */
        ABIERTO
    }

    record Ambito(Estado estado, String archivo, String patron, String nota) {

        static Ambito control(String archivo, String patron, String nota) {
            return new Ambito(Estado.CONTROL, archivo, patron, nota);
        }

        static Ambito filaDeLaBase(String nota) {
            return new Ambito(Estado.POLITICA_DE_FILA, "sql/40_reglas/restricciones.sql", "fn_seg_aplicar_rls", nota);
        }

        static Ambito abierto(String nota) {
            return new Ambito(Estado.ABIERTO, null, null, nota);
        }
    }

    /**
     * Operaciones con identificador de persona bajo un permiso que tiene CUALQUIER
     * participante (PARTICIPANTE, BILLETERA_*): ahi el rol correcto sobre el recurso
     * ajeno sigue siendo acceso indebido (regla 90.1.2). Las de funcion —soporte,
     * analista, administrador— se autorizan por el permiso mismo y no figuran.
     */
    static final Map<String, Ambito> AMBITO = Map.ofEntries(
            Map.entry(
                    "consultarMiPagoAutomatico",
                    Ambito.control(
                            "servicios/aportes/src/main/java/bo/aportaya/aportes/aplicacion/PagoAutomaticoDeLaPersona.java",
                            "participanteEsDemostradamenteDelUsuario\\(participanteId, ctx\\)",
                            "H3.S1.M4: solo la titular; lo ajeno sale vacio y la web responde 404 sin escribir")),
            Map.entry(
                    "fijarMiPagoAutomatico",
                    Ambito.control(
                            "servicios/aportes/src/main/java/bo/aportaya/aportes/aplicacion/PagoAutomaticoDeLaPersona.java",
                            "participanteEsDemostradamenteDelUsuario\\(participanteId, ctx\\)",
                            "H3.S1.M4: solo la titular; lo ajeno sale vacio y la web responde 404 sin escribir")),
            Map.entry(
                    "declararPep",
                    Ambito.control(
                            "servicios/cumplimiento/src/main/java/bo/aportaya/cumplimiento/web/AdhesionController.java",
                            "soloElPropio",
                            "H13.S1.M2: cada quien declara lo suyo; el analista no declara por el usuario")),
            Map.entry(
                    "aceptarContrato",
                    Ambito.control(
                            "servicios/cumplimiento/src/main/java/bo/aportaya/cumplimiento/web/AdhesionController.java",
                            "soloElPropio",
                            "H13.S1.M2: la aceptacion es evidencia legal de quien acepta")),
            Map.entry(
                    "consultarRestriccion",
                    Ambito.control(
                            "servicios/garantia/src/main/java/bo/aportaya/garantia/web/CobranzaController.java",
                            "usuarioId.equals\\(sesion.actual\\(\\).usuarioId\\(\\)\\)",
                            "cada persona consulta solo lo suyo, con cualquier rol")),
            Map.entry(
                    "consultarNivelKyc",
                    Ambito.control(
                            "servicios/identidad/src/main/java/bo/aportaya/identidad/aplicacion/ConsultarNivelKyc.java",
                            "usuarioId.equals\\(ctx.usuarioId\\(\\)\\)",
                            "lo suyo, o un rol lector declarado")),
            Map.entry(
                    "emitirCertificado",
                    Ambito.control(
                            "servicios/transparencia/src/main/java/bo/aportaya/transparencia/aplicacion/CU75EmitirCertificado.java",
                            "usuarioId\\(\\).equals\\(ctx.usuarioId\\(\\)\\)",
                            "el certificado es del titular")),
            Map.entry(
                    "consultarPuntaje",
                    Ambito.filaDeLaBase(
                            "transparencia.puntaje_reputacion lleva usuario_id: la politica de fila lo acota al titular")),
            Map.entry(
                    "solicitarRetiro",
                    Ambito.filaDeLaBase(
                            "grupos.participante lleva usuario_id: el participante ajeno no existe para quien pregunta")),
            Map.entry(
                    "consultarActividad",
                    Ambito.filaDeLaBase(
                            "cuenta solo las filas que la politica de fila le deja ver: otro usuario devuelve cero")),
            Map.entry(
                    "consultarEstadoDelParticipante",
                    Ambito.filaDeLaBase(
                            "obligacion_aporte no lleva usuario_id: la base la niega por omision a un participante")),
            Map.entry(
                    "consultarNivelCompleto",
                    Ambito.control(
                            "servicios/kyc/src/main/java/bo/aportaya/kyc/web/UsuariosController.java",
                            "titular.exigir\\(usuarioId, null\\)",
                            "CU-02: cada quien ve su propio pedido; la sesion de otra persona es 403")),
            Map.entry(
                    "pedirNivelCompleto",
                    Ambito.control(
                            "servicios/kyc/src/main/java/bo/aportaya/kyc/web/UsuariosController.java",
                            "titular.exigir\\(usuarioId, null\\)",
                            "CU-02: cada quien pide su propio nivel; la sesion de otra persona es 403")),
            Map.entry(
                    "iniciarVerificacion",
                    Ambito.control(
                            "servicios/kyc/src/main/java/bo/aportaya/kyc/web/UsuariosController.java",
                            "titular.exigir\\(usuarioId, null\\)",
                            "CU-02 diferido: cada quien envia su propio documento; la sesion de otra persona es 403")),
            Map.entry(
                    "identificarCompanero",
                    Ambito.control(
                            "servicios/grupos/src/main/java/bo/aportaya/grupos/infraestructura/CompaneroRepositorio.java",
                            "p.id = ANY \\(\\?::uuid\\[\\]\\)",
                            "CU-12: solo companeros activos de un grupo en comun, los que su politica de fila le deja ver; todo lo "
                                    + "demas contesta NINGUNA")),
            Map.entry(
                    "consultarSiCompartenGrupo",
                    Ambito.control(
                            "servicios/grupos/src/main/java/bo/aportaya/grupos/aplicacion/ConsultarDetalleDelGrupo.java",
                            "cumple\\(dsl, FIRMO_Y_ESTA, grupoId, ctx.usuarioId\\(\\)\\)",
                            "perfil del integrante (2026-10-21): solo si o no, y solo si quien pregunta (el token) y"
                                    + " el otro estan y firmaron; no dice estado ni cupo del otro")),
            Map.entry(
                    "consultarContactoEnGrupo",
                    Ambito.control(
                            "servicios/identidad/src/main/java/bo/aportaya/identidad/aplicacion/ConsultarContactoEnGrupo.java",
                            "if \\(!grupos.compartenGrupo\\(grupoId, usuarioId\\)\\)",
                            "decision del dueño 2026-10-21: el telefono solo para el mismo grupo; grupos lo confirma con"
                                    + " el token de quien llama y si no responde es 403")),
            Map.entry(
                    "consultarPerfilEnGrupo",
                    Ambito.control(
                            "servicios/transparencia/src/main/java/bo/aportaya/transparencia/aplicacion/ConsultarPerfilEnGrupo.java",
                            "if \\(!grupos.compartenGrupo\\(grupoId, usuarioId\\)\\)",
                            "decision del dueño 2026-10-21: la reputacion solo para el mismo grupo; grupos lo confirma con"
                                    + " el token de quien llama y si no responde es 403")),
            Map.entry(
                    "listarMisObligacionesAbiertas",
                    Ambito.control(
                            "servicios/aportes/src/main/java/bo/aportaya/aportes/aplicacion/ConsultarObligacionesDelParticipante.java",
                            "if \\(!pertenencia.participanteEsDemostradamenteDelUsuario\\(participanteId, ctx\\)\\)",
                            "B-39 / REV1-R3-02: solo la participacion propia; grupos confirma la titularidad con el token"
                                    + " de quien llama y lo ajeno o inexistente es 404 sin cuerpo"
                                    + " (CU21ObligacionesAbiertasDelParticipanteTest)")));
}
