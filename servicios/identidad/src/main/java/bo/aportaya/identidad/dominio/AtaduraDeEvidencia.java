package bo.aportaya.identidad.dominio;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Step-up v2 (docs/auditoria-produccion/contratos/step-up-jwt.md §v2, R10-03): lo que el segundo factor de un OPERADOR
 * confirma. Con v1 la evidencia {@code ADMIN} decia "este operador paso un MFA"; con v2 dice "este operador confirma
 * ESTE acto sobre ESTE recurso por ESTE monto, en ESTE servicio". {@code identidad} firma estos valores tal cual los
 * recibe y cada consumidor los compara contra su pedido real (el monto lo lee de su base, nunca del cliente).
 *
 * <p>Se construye solo por {@link #de}, que valida todo-o-nada: o no viene ningun campo (v1, convivencia) o vienen los
 * cinco y son coherentes. Una atadura a medias no se firma: seria una evidencia que un consumidor podria leer como v1.
 *
 * <p>R10-15: los actos de gobierno de la propia identidad ({@code aud = aportaya-identidad}, {@link ActoDeGobierno})
 * se atan al acto y, si recae sobre algo existente, al recurso; no llevan monto ni moneda.
 *
 * <p>R10-26 (P-25): EXCEPCION CERRADA. Un acto de un servicio de dinero que no mueve plata se firma sin monto ni moneda
 * solo si el par (acto, audiencia) esta en {@link #ACTOS_SIN_DINERO}; hoy son dos: verificar la cuenta destino de
 * una entrega ({@code recurso} = la cuenta) y cambiar un proveedor de mensajeria (E6, {@code aportaya-notificaciones},
 * que no firma ningun otro). Cualquier otro acto de esas audiencias sigue exigiendo recurso, monto y moneda, y el acto
 * sin dinero NO admite monto (una evidencia con monto se firmo para otra cosa).
 *
 * @param recurso nulo solo en un acto de gobierno de alta.
 * @param monto cadena decimal exacta con dos decimales ({@code DECIMAL(14,2)}, regla 91.1.1): nunca float. Nulo solo en
 *     un acto de gobierno o en un acto de {@link #ACTOS_SIN_DINERO}.
 */
public record AtaduraDeEvidencia(String audiencia, String acto, UUID recurso, BigDecimal monto, Moneda moneda) {

    /** AP-CU04-12 · la atadura pedida no es coherente con el contrato v2. */
    public static final CodigoError ATADURA_INVALIDA = CodigoError.de(4, 12);

    /** El unico proposito que admite atadura: los actos de operador (contrato §v2). */
    public static final String PROPOSITO = "ADMIN";

    /** Tabla del contrato §v2: cada acto se firma solo para la audiencia del servicio que lo ejecuta. */
    private static final Map<String, String> AUDIENCIA_DEL_ACTO = Map.of(
            "AUTORIZAR_ENTREGA", "aportaya-entregas",
            "EMITIR_DESEMBOLSO", "aportaya-entregas",
            // R10-22 · entregas (R10-18): anular una orden RETENIDA. REV-13 B6 / R10-31: recurso = la ORDEN,
            // monto = el de la orden (entregas 2.8.0).
            "ANULAR_DESEMBOLSO", "aportaya-entregas",
            "APROBAR_RETIRO", "aportaya-nucleo-financiero",
            "RECHAZAR_RETIRO", "aportaya-nucleo-financiero",
            // conversaciones: el operador confirma un reclamo de entrega; recurso = el reclamo, con su monto y moneda.
            "CONFIRMAR_RECLAMO_DE_ENTREGA", "aportaya-conversaciones",
            // garantia (CU-25, dos personas): confirmar la anulacion; recurso = el expediente, con su monto y moneda.
            "CONFIRMAR_ANULACION_DE_EXPEDIENTE", "aportaya-garantia");

    /**
     * R10-26 · lista blanca CERRADA de actos de un servicio de dinero que no mueven plata: se firman con recurso y SIN
     * monto ni moneda. Agregar un par aca es una decision de contrato (con su consumidor y su prueba), no un ajuste.
     */
    private static final Map<String, String> ACTOS_SIN_DINERO = Map.of(
            // P-25 · entregas (EJEC-10 @ f72f4580, CU-18): un operador verifica la cuenta destino de un beneficiario;
            // recurso = la cuenta destino.
            "VERIFICAR_CUENTA_DESTINO", "aportaya-entregas",
            // E6 · notificaciones (CU-83, R-NOT-05): encender, apagar o priorizar un proveedor de mensajeria con dos
            // personas; recurso = la huella del pedido al proponer, el cambio (inmutable) al aprobar.
            "CAMBIAR_PROVEEDOR_DE_MENSAJERIA", "aportaya-notificaciones");

    /** Los actos de dinero que identidad firma, con la audiencia de su servicio (para la prueba de contrato). */
    public static Map<String, String> actosDeDinero() {
        return AUDIENCIA_DEL_ACTO;
    }

    /** R10-26 · los actos sin plata de un servicio de dinero, con su audiencia (para la prueba de contrato). */
    public static Map<String, String> actosSinDinero() {
        return ACTOS_SIN_DINERO;
    }

    private static boolean sinDinero(String audiencia, String acto) {
        return audiencia.equals(ACTOS_SIN_DINERO.get(acto));
    }

    /** {@code DECIMAL(14,2)} sin signo: el signo lo da la cuenta, no el numero (regla 91.2.2). */
    private static final Pattern MONTO = Pattern.compile("^\\d{1,12}\\.\\d{2}$");

    /**
     * REV-13 B1: las invariantes viven en el constructor, no solo en {@link #de}: un record incoherente no se puede
     * construir ni, por lo tanto, firmar.
     */
    public AtaduraDeEvidencia {
        if (audiencia == null || acto == null) {
            throw invalida("Para confirmar una firma de operador hacen falta la audiencia y el acto.");
        }
        if (ActoDeGobierno.AUDIENCIA.equals(audiencia)) {
            ActoDeGobierno elActo = ActoDeGobierno.deNombre(acto);
            if (elActo == null || monto != null || moneda != null || elActo.conRecurso() != (recurso != null)) {
                throw invalida("Ese acto de gobierno no se firma asi.");
            }
        } else if (sinDinero(audiencia, acto)) {
            if (recurso == null || monto != null || moneda != null) {
                throw invalida("Ese acto no mueve plata: va con su recurso y sin monto ni moneda.");
            }
        } else if (!audiencia.equals(AUDIENCIA_DEL_ACTO.get(acto))
                || recurso == null
                || monto == null
                || moneda == null
                || !MONTO.matcher(monto.toPlainString()).matches()) {
            throw invalida("Ese acto no se firma para ese servicio, o le falta recurso, monto exacto o moneda.");
        }
    }

    /**
     * Vacio si no vino ningun campo de atadura (pedido v1). Lanza {@code AP-CU04-12} si vino alguno y el conjunto no
     * es coherente: faltan campos, el proposito no es {@code ADMIN}, el acto no existe o no es de esa audiencia, el
     * recurso no es UUID, el monto no es una cadena decimal exacta o la moneda no esta en el catalogo.
     */
    public static Optional<AtaduraDeEvidencia> de(
            String proposito, String audiencia, String acto, String recurso, String monto, String moneda) {
        boolean alguno = audiencia != null || acto != null || recurso != null || monto != null || moneda != null;
        if (!alguno) {
            return Optional.empty();
        }
        if (!PROPOSITO.equals(proposito)) {
            throw invalida("Solo una firma de operador (ADMIN) se ata a un acto, un recurso y un monto.");
        }
        if (audiencia == null || acto == null) {
            throw invalida("Para confirmar una firma de operador hacen falta la audiencia y el acto.");
        }
        if (ActoDeGobierno.AUDIENCIA.equals(audiencia)) {
            return Optional.of(deGobierno(acto, recurso, monto, moneda));
        }
        if (sinDinero(audiencia, acto)) {
            if (monto != null || moneda != null) {
                throw invalida("Ese acto no mueve plata: no lleva monto ni moneda.");
            }
            if (recurso == null) {
                throw invalida("Ese acto recae sobre un recurso: indica cual.");
            }
            return Optional.of(new AtaduraDeEvidencia(audiencia, acto, uuidCanonico(recurso), null, null));
        }
        if (recurso == null || monto == null || moneda == null) {
            throw invalida(
                    "Para confirmar una firma de operador hacen falta audiencia, acto, recurso, monto y moneda.");
        }
        if (!audiencia.equals(AUDIENCIA_DEL_ACTO.get(acto))) {
            throw invalida("Ese acto no se firma para ese servicio.");
        }
        if (!MONTO.matcher(monto).matches()) {
            throw invalida("El monto va como cadena decimal con dos decimales, sin signo.");
        }
        Moneda laMoneda;
        try {
            laMoneda = Moneda.valueOf(moneda);
        } catch (IllegalArgumentException malFormada) {
            throw invalida("La moneda tiene que ser un codigo ISO-4217 admitido.");
        }
        return Optional.of(
                new AtaduraDeEvidencia(audiencia, acto, uuidCanonico(recurso), new BigDecimal(monto), laMoneda));
    }

    /**
     * R10-15 · un acto de gobierno de identidad: sin monto ni moneda (no mueve plata), y con recurso si y solo si el acto
     * recae sobre algo que ya existe.
     */
    private static AtaduraDeEvidencia deGobierno(String acto, String recurso, String monto, String moneda) {
        ActoDeGobierno elActo = ActoDeGobierno.deNombre(acto);
        if (elActo == null) {
            throw invalida("Ese acto no se firma para ese servicio.");
        }
        if (monto != null || moneda != null) {
            throw invalida("Un acto de gobierno de identidad no lleva monto ni moneda.");
        }
        if (elActo.conRecurso() != (recurso != null)) {
            throw invalida(
                    elActo.conRecurso()
                            ? "Ese acto recae sobre un recurso: indica cual."
                            : "Ese acto es un alta: no lleva recurso.");
        }
        return new AtaduraDeEvidencia(
                ActoDeGobierno.AUDIENCIA, acto, recurso == null ? null : uuidCanonico(recurso), null, null);
    }

    private static UUID uuidCanonico(String recurso) {
        try {
            UUID id = UUID.fromString(recurso);
            // UUID.fromString acepta formas cortas ("1-1-1-1-1"): solo vale la canonica, que es la que compara el
            // consumidor (recurso.toString().equals(claim)).
            if (id.toString().equals(recurso)) {
                return id;
            }
        } catch (IllegalArgumentException malFormado) {
            // cae al rechazo de abajo
        }
        throw invalida("El recurso tiene que ser un UUID.");
    }

    /** El monto como se firma: la misma cadena exacta, con sus dos decimales. */
    public String montoFirmado() {
        return monto == null ? null : monto.toPlainString();
    }

    private static ErrorDeNegocio invalida(String mensaje) {
        return new ErrorDeNegocio(ATADURA_INVALIDA, mensaje);
    }
}
