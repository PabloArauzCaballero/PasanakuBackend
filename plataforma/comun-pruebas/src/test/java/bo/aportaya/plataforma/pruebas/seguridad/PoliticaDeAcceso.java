package bo.aportaya.plataforma.pruebas.seguridad;

import java.util.Map;

/**
 * Las decisiones de seguridad que SOLO una persona puede tomar, escritas una vez y a la
 * vista. La matriz las compara con lo que el codigo hace: si el codigo cambia sin que
 * cambie esta tabla, la prueba cae y obliga a decidirlo de nuevo.
 *
 * <p>Que algo figure aca no lo vuelve correcto: lo vuelve <b>declarado</b>. Las rutas publicas estan aca; quien responde
 * por la persona ajena, en {@link PoliticaDeAmbito}.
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
    static final Map<String, String> PUBLICAS_DE_LECTURA = Map.ofEntries(
            Map.entry("canalesDeVerificacion", "solo dice si el alta ofrece correo o tambien WhatsApp (ADR-100)"),
            Map.entry("listarContratosVigentes", "contenido ya publicado en el sitio; ningun dato de nadie (CU-05)"),
            Map.entry(
                    "consultarPaqueteDelSorteo",
                    "el paquete se publica para poder rehacer el sorteo desde afuera (CU-61)"),
            Map.entry(
                    "consultarCostoDeOperacion",
                    "el precio de cargar o retirar se puede saber antes de tener cuenta (CU-30); sin datos de nadie, con "
                            + "limite por IP en Kong"),
            Map.entry(
                    "consultarRecuperacionAsistida",
                    "quien perdio el acceso no tiene sesion: exige la credencial de SU pedido y solo dice en que esta (CU-09)"),
            Map.entry("verificarSorteo", "verificacion publica del sorteo (CU-61)"),
            Map.entry("verificarCadena", "verificacion publica de la cadena de transparencia (CU-73)"),
            Map.entry("listarBloques", "los eslabones se publican para auditarlos (CU-72)"),
            Map.entry(
                    "abrirEnlace",
                    "quien toca un enlace o escanea un QR no tiene cuenta; recibe un codigo al azar, nunca una direccion, y solo "
                            + "redirige a un destino https aprobado. Todo lo que no abre responde la misma pagina. Sin datos de "
                            + "nadie; el gateway corta a 100 pedidos por segundo por IP (CU-185, R-ENL-02)"),
            Map.entry("verificarCertificado", "un certificado se verifica por su codigo, sin cuenta (CU-75)"),
            Map.entry(
                    "verImagenDeLaTienda",
                    "foto de un producto ya aprobada y a la vista en la tienda, sin dato de nadie (CU-147); lo que no se "
                            + "muestra es 404 y nunca sale un documento del expediente (ImagenesDeLaTienda)"),
            Map.entry(
                    "consultarEstadoDeVerificacion",
                    "lee sin sesion obligatoria porque quien se acaba de registrar aun no puede abrirla (CU-02); "
                            + "el usuarioId de la URL no autoriza nada: exige el token de alta de ESE usuario o su sesion, "
                            + "y todo otro caso es el mismo 403 (TitularDelExpediente)"),
            Map.entry(
                    "verPaginaPublica",
                    "la pagina de enlaces que se comparte; solo muestra la version publicada, sin dato de nadie (CU-186)"),
            Map.entry(
                    "abrirBloqueDePagina",
                    "igual que abrirEnlace: redirige a un destino de la version publicada y suma la apertura sin dato de "
                            + "quien abre (CU-186, CU-187)"));

    /** Una ruta publica que CAMBIA estado: sin sesion, algo tiene que autenticar o limitar. */
    static final Map<String, ControlCompensatorio> PUBLICAS_QUE_ESCRIBEN =
            RutasPublicasDeRecuperacion.junto(Map.ofEntries(
                    Map.entry(
                            "recibirWebhookPasarela",
                            new ControlCompensatorio(
                                    "plataforma/comun-dominio/src/main/java/bo/aportaya/plataforma/dominio/VerificadorDeFirmaWebhook.java",
                                    "HmacSHA256",
                                    "la pasarela no tiene JWT nuestro; la firma HMAC es la autenticacion")),
                    Map.entry(
                            "registrarErrorDeCliente",
                            new ControlCompensatorio(
                                    "servicios/auditoria/src/main/java/bo/aportaya/auditoria/aplicacion/TopeDeRecepcion.java",
                                    "recibidos >= total || suyos >= porSesion",
                                    "el error que mas importa es el que no deja ingresar (CU-189): sin sesion lo limitan el tope por "
                                            + "sesion y por minuto, el de grupos nuevos por hora, los bytes por envio, el limite por IP "
                                            + "del borde y un contrato cerrado que no admite texto libre")),
                    Map.entry(
                            "comprobarExtracto",
                            new ControlCompensatorio(
                                    "servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/dominio/CodigoDeComprobacion.java",
                                    "LARGO = 20;",
                                    "CU-15: quien recibe un extracto no tiene cuenta. No escribe nada: es POST para que el codigo no quede en "
                                            + "la direccion. La credencial es el codigo impreso, veinte signos al azar (100 bits), con tope "
                                            + "por IP en el borde; responde si es autentico, cuando se emitio y de que periodo, nunca de quien")),
                    Map.entry(
                            "recibirAvisoDeRecarga",
                            new ControlCompensatorio(
                                    "servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/aplicacion/AvisoDePagoDeRecarga.java",
                                    "VerificadorDeFirmaWebhook.firmaValida",
                                    "la pasarela no tiene JWT nuestro; la firma HMAC y la ventana de 5 minutos son la autenticacion")),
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
                                    "servicios/identidad/src/main/java/bo/aportaya/identidad/aplicacion/ContactoConfirmadoDelAlta.java",
                                    "vincularAlAlta",
                                    "el alta ocurre antes de que exista la sesion; exige el correo o el celular confirmado")),
                    Map.entry(
                            "solicitarVerificacionCorreo",
                            new ControlCompensatorio(
                                    "servicios/identidad/src/main/java/bo/aportaya/identidad/infraestructura/VerificacionCorreoRepositorio.java",
                                    "max_reenvios_por_hora",
                                    "se pide el codigo antes de existir como usuario; tope de reenvios por hora")),
                    Map.entry(
                            "solicitarVerificacionTelefono",
                            new ControlCompensatorio(
                                    "servicios/identidad/src/main/java/bo/aportaya/identidad/infraestructura/LimitesDelCodigoDeCelular.java",
                                    "max_reenvios_por_hora",
                                    "ADR-100: se pide antes de existir como usuario; topes por numero, por red y total")),
                    Map.entry(
                            "confirmarVerificacionTelefono",
                            new ControlCompensatorio(
                                    "servicios/identidad/src/main/java/bo/aportaya/identidad/infraestructura/VerificacionCelularRepositorio.java",
                                    "intentos_fallidos < max_intentos",
                                    "ADR-100: se confirma antes de existir como usuario; intentos contados en la base")),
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
}
