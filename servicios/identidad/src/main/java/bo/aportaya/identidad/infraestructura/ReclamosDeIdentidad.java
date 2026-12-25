package bo.aportaya.identidad.infraestructura;

import java.util.List;

/** Los reclamos {@code iss} y {@code aud} de lo que identidad firma (F1.L4.M15). Pacto: contratos/pactos/identidad-servicios-token-de-acceso.json. */
public final class ReclamosDeIdentidad {

    private ReclamosDeIdentidad() {}

    /** F1.L4.M15: el {@code iss} que cada servicio exige ({@code aportaya.jwt.emisor}); el mismo de la evidencia de step-up. */
    public static final String EMISOR = "aportaya-identidad";

    /**
     * F1.L4.M15: los servicios para los que sirve un token de ACCESO, con la convencion {@code aportaya-<servicio>} de las
     * audiencias de step-up. Un servicio nuevo se agrega aca (y una prueba compara esta lista con {@code servicios/}):
     * si no figura, su decodificador rechaza todo token de acceso con 401.
     */
    public static final List<String> AUDIENCIAS_DE_ACCESO = List.of(
            "aportaya-aportes",
            "aportaya-auditoria",
            "aportaya-conversaciones",
            "aportaya-cumplimiento",
            "aportaya-entregas",
            "aportaya-erp",
            "aportaya-garantia",
            "aportaya-grupos",
            "aportaya-identidad",
            "aportaya-inversiones",
            "aportaya-kyc",
            "aportaya-notificaciones",
            "aportaya-nucleo-financiero",
            "aportaya-organizador",
            "aportaya-publicidad",
            "aportaya-tarifas",
            "aportaya-transparencia");

    /**
     * La audiencia de la credencial de SERVICIO de identidad hacia kyc. Distinta de {@code aportaya-kyc} (la del token de
     * alta, pacto identidad-kyc-token-de-alta): una credencial de servicio nunca puede pasar por un token de alta. kyc acepta
     * las dos en su decodificador ({@code aportaya.jwt.audiencia}).
     */
    public static final String AUDIENCIA_DE_CREDENCIAL_DE_SERVICIO_KYC = "aportaya-kyc-servicio";
}
