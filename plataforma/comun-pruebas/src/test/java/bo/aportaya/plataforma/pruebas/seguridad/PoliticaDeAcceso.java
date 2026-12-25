package bo.aportaya.plataforma.pruebas.seguridad;

import java.util.Map;

/**
 * Las decisiones de seguridad que SOLO una persona puede tomar, escritas una vez y a la
 * vista. La matriz las compara con lo que el codigo hace: si el codigo cambia sin que
 * cambie esta tabla, la prueba cae y obliga a decidirlo de nuevo.
 *
 * <p>Que algo figure aca no lo vuelve correcto: lo vuelve <b>declarado</b>. Lo que esta
 * en {@link #AMBITO} con estado {@code ABIERTO} es un hallazgo con duenio, no una
 * aprobacion.
 */
final class PoliticaDeAcceso {

    private PoliticaDeAcceso() {}

    /**
     * El control que compensa que una ruta no pida sesion.
     *
     * @param archivo donde vive el control, relativo a la raiz del repositorio
     * @param patron lo que ese archivo tiene que contener para que el control exista
     * @param porQue la razon por la que la ruta es publica
     */
    record ControlCompensatorio(String archivo, String patron, String porQue) {}

    /** Una ruta publica de lectura no necesita control compensatorio: no cambia nada. */
    static final Map<String, String> PUBLICAS_DE_LECTURA = Map.of(
            "listarContratosVigentes", "contenido ya publicado en el sitio; ningun dato de nadie (CU-05)",
            "consultarPaqueteDelSorteo", "el paquete se publica para poder rehacer el sorteo desde afuera (CU-61)",
            "verificarSorteo", "verificacion publica del sorteo (CU-61)",
            "verificarCadena", "verificacion publica de la cadena de transparencia (CU-73)",
            "listarBloques", "los eslabones se publican para auditarlos (CU-72)",
            "abrirEnlace",
                    "quien toca un enlace o escanea un QR no tiene cuenta; recibe un codigo al azar, nunca una direccion, y solo "
                            + "redirige a un destino https aprobado. Todo lo que no abre responde la misma pagina. Sin datos de "
                            + "nadie; el gateway corta a 100 pedidos por segundo por IP (CU-185, R-ENL-02)",
            "verificarCertificado", "un certificado se verifica por su codigo, sin cuenta (CU-75)",
            "verImagenDeLaTienda",
                    "foto de un producto ya aprobada y a la vista en la tienda, sin dato de nadie (CU-147); lo que no se "
                            + "muestra es 404 y nunca sale un documento del expediente (ImagenesDeLaTienda)",
            "consultarEstadoDeVerificacion",
                    "lee sin sesion obligatoria porque quien se acaba de registrar aun no puede abrirla (CU-02); "
                            + "el usuarioId de la URL no autoriza nada: exige el token de alta de ESE usuario o su sesion, "
                            + "y todo otro caso es el mismo 403 (TitularDelExpediente)");

    /** Una ruta publica que CAMBIA estado: sin sesion, algo tiene que autenticar o limitar. */
    static final Map<String, ControlCompensatorio> PUBLICAS_QUE_ESCRIBEN =
            RutasPublicasDeRecuperacion.junto(Map.ofEntries(
                    Map.entry(
                            "recibirWebhookPasarela",
                            new ControlCompensatorio(
                                    "servicios/aportes/src/main/java/bo/aportaya/aportes/dominio/VerificadorDeFirmaWebhook.java",
                                    "HmacSHA256",
                                    "la pasarela no tiene JWT nuestro; la firma HMAC es la autenticacion")),
                    Map.entry(
                            "registrarErrorDeCliente",
                            new ControlCompensatorio(
                                    "servicios/auditoria/src/main/java/bo/aportaya/auditoria/aplicacion/TopeDeRecepcion.java",
                                    "recibidos >= total || suyos >= porSesion",
                                    "el error que mas importa es el que no deja ingresar (CU-189): sin sesion lo limitan los topes")),
                    Map.entry(
                            "recibirAvisoDelProveedorDeDesembolso",
                            new ControlCompensatorio(
                                    "servicios/entregas/src/main/java/bo/aportaya/entregas/dominio/FirmaDelAvisoDeDesembolso.java",
                                    "HmacSHA256",
                                    "el proveedor de desembolso no tiene JWT nuestro; la firma HMAC y la ventana de 5 minutos son la autenticacion")),
                    Map.entry(
                            "procesarRespuestaEntrante",
                            new ControlCompensatorio(
                                    "servicios/notificaciones/src/main/java/bo/aportaya/notificaciones/dominio/FirmaDeWebhook.java",
                                    "Hmac",
                                    "el proveedor de mensajeria no tiene sesion; lo autentica su firma")),
                    Map.entry(
                            "autenticar",
                            new ControlCompensatorio(
                                    "servicios/identidad/src/main/java/bo/aportaya/identidad/aplicacion/CU04Autenticar.java",
                                    "(?i)intentos",
                                    "el ingreso es el momento en que se obtiene la sesion; limita por intentos")),
                    Map.entry(
                            "registrarUsuario",
                            new ControlCompensatorio(
                                    "servicios/identidad/src/main/java/bo/aportaya/identidad/aplicacion/AperturaDelAlta.java",
                                    "vincularAlAlta",
                                    "el alta ocurre antes de que exista la sesion; exige el correo verificado")),
                    Map.entry(
                            "solicitarVerificacionCorreo",
                            new ControlCompensatorio(
                                    "servicios/identidad/src/main/java/bo/aportaya/identidad/infraestructura/VerificacionCorreoRepositorio.java",
                                    "max_reenvios_por_hora",
                                    "se pide el codigo antes de existir como usuario; tope de reenvios por hora")),
                    Map.entry(
                            "confirmarVerificacionCorreo",
                            new ControlCompensatorio(
                                    "servicios/identidad/src/main/java/bo/aportaya/identidad/infraestructura/VerificacionCorreoRepositorio.java",
                                    "max_intentos",
                                    "se confirma antes de existir como usuario; el codigo se invalida al agotar intentos")),
                    Map.entry(
                            "guardarBorradorOnboarding",
                            new ControlCompensatorio(
                                    "servicios/kyc/src/main/java/bo/aportaya/kyc/aplicacion/GuardarBorradorOnboarding.java",
                                    "correos\\.comprobar\\(verificacionId, borrador\\.correo\\(\\)\\)",
                                    "CU-01: el avance se guarda antes de existir como usuario; solo escribe quien ya confirmo el "
                                            + "codigo de ESE correo (token CONSUMIDO y huella del correo), no basta el UUID de la ruta."
                                            + " H4.S3.M4: kyc se lo pregunta a identidad (comprobarVerificacionDeCorreo) antes de"
                                            + " escribir")),
                    Map.entry(
                            "subirDocumento",
                            new ControlCompensatorio(
                                    "servicios/kyc/src/main/java/bo/aportaya/kyc/web/TitularDelExpediente.java",
                                    "AccessDeniedException",
                                    "las fotos se suben durante el alta, sin sesion; exige el token de alta de ESE usuario o su sesion")),
                    Map.entry(
                            "actualizarFechaExpiracionDocumento",
                            new ControlCompensatorio(
                                    "servicios/kyc/src/main/java/bo/aportaya/kyc/web/TitularDelExpediente.java",
                                    "AccessDeniedException",
                                    "@Publico porque quien todavia no tiene rol no tiene permiso que declarar (CU-02); el control es "
                                            + "la sesion del PROPIO titular (TitularDelExpediente.exigir con token nulo): ni el UUID de "
                                            + "la ruta ni el token de alta alcanzan. Prueba: UsuariosFechaExpiracionWebTest")),
                    Map.entry(
                            "renovarSesion",
                            new ControlCompensatorio(
                                    "servicios/identidad/src/main/java/bo/aportaya/identidad/web/CookieDeRefresco.java",
                                    "sameSite\\(\"Strict\"\\)",
                                    "ADR-010: la credencial es la cookie de refresh (HttpOnly, Secure, SameSite=Strict contra CSRF), "
                                            + "rotada y de un solo uso; no hay token de acceso que presentar porque es lo que se renueva")),
                    Map.entry(
                            "consultarInvitacion",
                            new ControlCompensatorio(
                                    "servicios/identidad/src/main/java/bo/aportaya/identidad/infraestructura/TokensDeCuentaRepositorio.java",
                                    "intentos_fallidos < max_intentos",
                                    "CU-09: la credencial es el token de un solo uso del correo; solo se guarda su hash y el intento se limita")),
                    Map.entry(
                            "iniciarFactorDeInvitacion",
                            new ControlCompensatorio(
                                    "servicios/identidad/src/main/java/bo/aportaya/identidad/infraestructura/TokensDeCuentaRepositorio.java",
                                    "intentos_fallidos < max_intentos",
                                    "CU-09: exige el token vigente de un solo uso; sin el, la misma respuesta que un token falso")),
                    Map.entry(
                            "completarInvitacion",
                            new ControlCompensatorio(
                                    "servicios/identidad/src/main/java/bo/aportaya/identidad/infraestructura/TokensDeCuentaRepositorio.java",
                                    "registrarIntentoFallido",
                                    "CU-09: el token se consume una sola vez y cada codigo o clave erronea cuenta contra su tope")),
                    Map.entry(
                            "pedirRecuperacion",
                            new ControlCompensatorio(
                                    "servicios/identidad/src/main/java/bo/aportaya/identidad/infraestructura/RecuperacionesRepositorio.java",
                                    "ON CONFLICT DO NOTHING",
                                    "CU-09: solo abre un expediente idempotente y con un solo pedido vivo; no emite nada hasta la aprobacion de otra persona")),
                    Map.entry(
                            "pedirClaveOlvidada",
                            new ControlCompensatorio(
                                    "servicios/identidad/src/main/java/bo/aportaya/identidad/aplicacion/CU09PedirClaveOlvidada.java",
                                    "codigos\\.hayCupo\\(",
                                    "CU-09 §4: quien olvido su clave no tiene sesion; el codigo va al correo ya confirmado, con cupo por "
                                            + "persona y dispositivo, y la respuesta es la misma exista o no la cuenta")),
                    Map.entry(
                            "confirmarClaveOlvidada",
                            new ControlCompensatorio(
                                    "servicios/identidad/src/main/java/bo/aportaya/identidad/aplicacion/CU09ConfirmarClaveOlvidada.java",
                                    "codigos\\.contarFallo\\(",
                                    "CU-09 §4: la credencial es el codigo de un solo uso del correo; cada error cuenta contra su tope")),
                    Map.entry(
                            "registrarDespliegue",
                            new ControlCompensatorio(
                                    "servicios/auditoria/src/main/java/bo/aportaya/auditoria/aplicacion/RegistrarOperacionDePlataforma.java",
                                    "FirmaDeRegistro\\.firmaValida",
                                    "L6: lo llama el autodespliegue del host, que no tiene usuario; antes de escribir exige la firma "
                                            + "HMAC-SHA256 con el secreto de registro (sin secreto rechaza todo) y la ventana de 10 minutos")),
                    Map.entry(
                            "registrarRespaldo",
                            new ControlCompensatorio(
                                    "servicios/auditoria/src/main/java/bo/aportaya/auditoria/aplicacion/RegistrarOperacionDePlataforma.java",
                                    "FirmaDeRegistro\\.firmaValida",
                                    "L6: lo llaman el paso de respaldo y el ensayo de restauracion, sin usuario; la misma firma HMAC "
                                            + "y la misma ventana que registrarDespliegue"))));

    // No hay lista de «publicas que escriben sin control»: el ultimo hallazgo (subirDocumento) se
    // cerro con el token de alta. Una ruta publica que escribe y no figura arriba rompe la matriz.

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
                            "consulta lo suyo; consultar a otro exige GRUPO_ADMINISTRAR")),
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
                    "iniciarVerificacion",
                    Ambito.control(
                            "servicios/kyc/src/main/java/bo/aportaya/kyc/web/UsuariosController.java",
                            "titular.exigir\\(usuarioId, null\\)",
                            "CU-02 diferido: cada quien envia su propio documento; la sesion de otra persona es 403")),
            Map.entry(
                    "consultarSiCompartenGrupo",
                    Ambito.control(
                            "servicios/grupos/src/main/java/bo/aportaya/grupos/aplicacion/ConsultarDetalleDelGrupo.java",
                            "esIntegrante\\(dsl, grupoId, ctx.usuarioId\\(\\)\\)",
                            "perfil del integrante (2026-10-21): solo si o no, y solo si quien pregunta (el token) es"
                                    + " integrante; no dice estado ni cupo del otro")),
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
