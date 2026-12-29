package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.dominio.CuentaBancaria;
import bo.aportaya.erp.infraestructura.CuentasDeProveedorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CifradorSimetrico;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-102 · La cuenta bancaria donde cobra un proveedor (R-CTB-60). La propone una persona, la confirma otra, y desde ahi hay
 * una espera antes de pagarle: el cambio de cuenta es la via mas comun de desviar un pago.
 *
 * <p><b>El numero no se guarda ni se devuelve en claro</b> (R-SEG-01): se cifra atado a su fila y se muestran cuatro digitos.
 *
 * <p>Sin llave no se carga ninguna, y sin espera definida no se confirma: responde 503 y no escribe (regla 90.3.4).
 */
@Service
public class CU102CuentaDeProveedor {

    private static final int LARGO_MINIMO_DE_LLAVE = 32;
    private static final int DIGITOS_VISIBLES = 4;
    private static final int REINTENTAR_EN_SEGUNDOS = 3600;

    private final Datos datos;
    private final CuentasDeProveedorRepositorio cuentas;
    private final Reloj reloj;
    private final String llave;
    private final int versionLlave;
    private final Optional<Duration> espera;

    public CU102CuentaDeProveedor(
            Datos datos,
            CuentasDeProveedorRepositorio cuentas,
            Reloj reloj,
            @Value("${aportaya.erp.cuenta-de-proveedor.llave-cifrado}") String llave,
            @Value("${aportaya.erp.cuenta-de-proveedor.version-llave}") int versionLlave,
            @Value("${aportaya.erp.cuenta-de-proveedor.espera}") String espera) {
        if (!llave.isBlank() && llave.length() < LARGO_MINIMO_DE_LLAVE) {
            throw new IllegalStateException("ERP_LLAVE_CIFRADO_CUENTAS necesita al menos 32 caracteres");
        }
        this.datos = datos;
        this.cuentas = cuentas;
        this.reloj = reloj;
        this.llave = llave;
        this.versionLlave = versionLlave;
        this.espera = espera.isBlank() ? Optional.empty() : Optional.of(Duration.parse(espera.strip()));
        if (this.espera.filter(d -> !d.isPositive()).isPresent()) {
            throw new IllegalStateException("ERP_ESPERA_CUENTA_PROVEEDOR tiene que ser mayor que cero");
        }
    }

    @Transactional(readOnly = true)
    public List<CuentaBancaria> consultar(UUID terceroId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> cuentas.ultimas(dsl, terceroId, ctx.usuarioId()));
    }

    @Transactional
    public UUID proponer(UUID terceroId, CuentaBancaria.Datos cuenta, String numero, ContextoSesion ctx) {
        if (llave.isBlank()) {
            throw noDisponible("Todavia no se pueden cargar cuentas de proveedor: falta la llave que las cifra.");
        }
        if (!numero.matches("\\d{6,20}")
                || cuenta.entidad().isBlank()
                || cuenta.motivo().isBlank()) {
            throw noAdmitida("La cuenta lleva entre 6 y 20 digitos, su entidad y el motivo.");
        }
        // El motivo y la entidad se muestran: escrito ahi, con o sin separadores, el numero quedaria a la vista.
        if (contiene(cuenta.motivo(), numero) || contiene(cuenta.entidad(), numero)) {
            throw new ErrorDeNegocio(CodigoError.de(102, 16), "El motivo no puede contener el numero de la cuenta.");
        }
        UUID id = UUID.randomUUID();
        var protegido = new CuentaBancaria.Protegido(
                CifradorSimetrico.cifrar(numero, llave, id.toString()),
                versionLlave,
                "****" + numero.substring(numero.length() - DIGITOS_VISIBLES));
        return conRechazos(() -> datos.conContexto(ctx, dsl -> {
            cuentas.proponer(dsl, id, terceroId, cuenta, protegido, ctx.usuarioId(), ahora());
            return id;
        }));
    }

    /**
     * Quien confirma reescribe el numero completo, cotejado con el proveedor: con cuatro digitos no se puede saber si la
     * cargada es la buena. Se compara aca y nunca se devuelve. Descartar no lo pide.
     */
    @Transactional
    public void resolver(UUID terceroId, UUID cuentaId, boolean confirmar, String numero, ContextoSesion ctx) {
        if (confirmar && (llave.isBlank() || espera.isEmpty())) {
            throw noDisponible("Todavia no se confirman cuentas: falta definir cuanto se espera antes de pagarles.");
        }
        OffsetDateTime ahora = ahora();
        Optional<OffsetDateTime> pagableDesde = confirmar ? espera.map(ahora::plus) : Optional.empty();
        boolean respondida = conRechazos(() -> datos.conContexto(ctx, dsl -> {
            if (confirmar) {
                String guardado =
                        cuentas.cifrado(dsl, terceroId, cuentaId).orElseThrow(CU102CuentaDeProveedor::sinResolver);
                cotejar(numero, CifradorSimetrico.descifrar(guardado, llave, cuentaId.toString()));
            }
            return cuentas.resolver(dsl, terceroId, cuentaId, pagableDesde, ctx.usuarioId(), ahora);
        }));
        if (!respondida) {
            throw sinResolver();
        }
    }

    private static void cotejar(String escrito, String guardado) {
        if (escrito == null
                || !MessageDigest.isEqual(
                        escrito.getBytes(StandardCharsets.UTF_8), guardado.getBytes(StandardCharsets.UTF_8))) {
            throw new ErrorDeNegocio(CodigoError.de(102, 15), "El numero no coincide con el de la cuenta propuesta.");
        }
    }

    private static boolean contiene(String texto, String numero) {
        return texto.replaceAll("[^\\p{L}\\p{N}]", "").contains(numero);
    }

    private static ErrorDeNegocio sinResolver() {
        return new ErrorDeNegocio(CodigoError.de(102, 13), "Esa cuenta no existe o ya se respondio.");
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    /** Las reglas se escriben una vez, en la base; aca se dicen con palabras. */
    private static <T> T conRechazos(Supplier<T> accion) {
        try {
            return accion.get();
        } catch (org.jooq.exception.DataAccessException | org.springframework.dao.DataAccessException e) {
            String texto = String.valueOf(e.getMessage());
            if (texto.contains("R-CTB-60/NO_ES_PROVEEDOR")) {
                throw noAdmitida("Ese tercero no existe o no es un proveedor.");
            }
            if (texto.contains("R-CTB-60/YA_PROPUESTA")) {
                throw new ErrorDeNegocio(
                        CodigoError.de(102, 11),
                        "Ese proveedor ya tiene una cuenta esperando respuesta: primero se responde esa.");
            }
            if (texto.contains("R-CTB-60/MISMA_PERSONA")) {
                throw new ErrorDeNegocio(CodigoError.de(102, 12), "La confirma otra persona que quien la propuso.");
            }
            throw e;
        }
    }

    private static ErrorDeNegocio noAdmitida(String motivo) {
        return new ErrorDeNegocio(CodigoError.de(102, 10), motivo);
    }

    private static ServicioNoDisponible noDisponible(String motivo) {
        return new ServicioNoDisponible(CodigoError.de(102, 14), motivo, REINTENTAR_EN_SEGUNDOS);
    }
}
