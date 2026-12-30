package bo.aportaya.identidad.dominio;

/**
 * R10-15 (EJEC-13) · Los actos de gobierno de {@code identidad} que exigen step-up, cada uno con su nombre en la
 * evidencia v2 ({@code aud = aportaya-identidad}, claim {@code acto}). Una evidencia confirma UN acto: la de un retiro,
 * una entrega u otro acto de identidad no sirve para este.
 *
 * <p>{@code conRecurso}: si el acto recae sobre algo que ya existe (un rol, una solicitud, un usuario, un expediente,
 * una cuenta de servicio), la evidencia lleva su id en {@code recurso} y tiene que coincidir. Los actos de alta no tienen
 * recurso previo y su evidencia no lo lleva.
 */
public enum ActoDeGobierno {
    CREAR_ROL(false),
    EDITAR_ROL(true),
    RETIRAR_ROL(true),
    APROBAR_SOLICITUD_DE_ROL(true),
    RECHAZAR_SOLICITUD_DE_ROL(true),
    ASIGNAR_ROL(true),
    REVOCAR_ASIGNACION(true),
    DAR_DE_BAJA_OPERADOR(true),
    CREAR_USUARIO_INTERNO(false),
    ACTUALIZAR_USUARIO_INTERNO(true),
    DESBLOQUEAR_USUARIO_INTERNO(true),
    REGISTRAR_CUENTA_DE_SERVICIO(false),
    ROTAR_CUENTA_DE_SERVICIO(true),
    REVOCAR_CUENTA_DE_SERVICIO(true),
    APROBAR_RECUPERACION(true),
    VERIFICAR_RECUPERACION_DE_PERSONA(true),
    APROBAR_RECUPERACION_DE_PERSONA(true),
    REVELAR_DATO_DE_PARTICIPANTE(true),
    DECIDIR_MEDIDA(true),
    RESOLVER_MEDIDA(true),
    LIBERAR_ENTREGA_DE_MEDIDA(true);

    /** La audiencia de la evidencia de un acto de gobierno: la de este servicio. */
    public static final String AUDIENCIA = "aportaya-identidad";

    private final boolean conRecurso;

    ActoDeGobierno(boolean conRecurso) {
        this.conRecurso = conRecurso;
    }

    public boolean conRecurso() {
        return conRecurso;
    }

    /** {@code null} si el nombre no es un acto de gobierno. */
    public static ActoDeGobierno deNombre(String nombre) {
        for (ActoDeGobierno a : values()) {
            if (a.name().equals(nombre)) {
                return a;
            }
        }
        return null;
    }
}
