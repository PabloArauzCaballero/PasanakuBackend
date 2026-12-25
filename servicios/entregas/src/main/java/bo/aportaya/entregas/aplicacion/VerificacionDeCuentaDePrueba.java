package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.puertos.EnfriamientoDeCuentas;
import bo.aportaya.entregas.dominio.puertos.VerificadorDeCuentaDePrueba;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CORR-A H2 (D3 de Pablo: «una cuenta de cobro, cambio con espera») · la validacion SIMULADA de la cuenta de cobro,
 * solo en ambientes de prueba. Sin el doble ({@link VerificadorDeCuentaDePrueba}) la operacion no existe.
 *
 * <p>Lo que no se negocia aunque sea de prueba: solo el titular, solo una cuenta PENDIENTE (la precondicion va en el
 * UPDATE), VERIFICADA guarda el fin del enfriamiento (el parametro {@code ENFRIAMIENTO_DE_CUENTA_DESTINO} del registro central, el mismo de CU-18, regla
 * 91.3.3) y la cuenta pasa a ser la principal: cambiar de cuenta es esperar el enfriamiento de la nueva. No escribe la
 * decision de un operador (P-25) ni consume evidencia step-up. Queda una fila en la bitacora.
 */
@Service
public class VerificacionDeCuentaDePrueba {

    private static final Set<String> DECISIONES = Set.of("VERIFICADA", "RECHAZADA");
    private static final org.slf4j.Logger BITACORA =
            org.slf4j.LoggerFactory.getLogger(VerificacionDeCuentaDePrueba.class);

    private final Datos datos;
    private final CuentaDestinoRepositorio cuentas;
    private final Reloj reloj;
    private final EnfriamientoDeCuentas enfriamiento;
    private final Optional<VerificadorDeCuentaDePrueba> verificador;

    /** Con una ventana fija: la usan las pruebas, con un valor SINTETICO. */
    public VerificacionDeCuentaDePrueba(
            Datos datos,
            CuentaDestinoRepositorio cuentas,
            Reloj reloj,
            Duration enfriamiento,
            ObjectProvider<VerificadorDeCuentaDePrueba> verificador) {
        this(datos, cuentas, reloj, EnfriamientoDeCuentas.fijo(enfriamiento), verificador);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public VerificacionDeCuentaDePrueba(
            Datos datos,
            CuentaDestinoRepositorio cuentas,
            Reloj reloj,
            EnfriamientoDeCuentas enfriamiento,
            ObjectProvider<VerificadorDeCuentaDePrueba> verificador) {
        this.datos = datos;
        this.cuentas = cuentas;
        this.reloj = reloj;
        this.enfriamiento = enfriamiento;
        this.verificador = Optional.ofNullable(verificador.getIfAvailable());
    }

    /** Falso fuera de local/test: ahi la operacion no existe. */
    public boolean disponible() {
        return verificador.isPresent();
    }

    @Transactional
    public Salida verificar(UUID cuentaId, ContextoSesion ctx) {
        var doble = verificador.orElseThrow(() -> new IllegalStateException("Sin verificador de prueba."));
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var leida = cuentas.ver(dsl, cuentaId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(18, 4), "Esa cuenta no existe."));
            if (!leida.usuarioId().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(CodigoError.de(18, 1), "Esa cuenta no es de quien la esta validando.");
            }
            // REV-A R-A-10: dos validaciones a la vez del mismo titular (de cuentas distintas) se serializan sobre sus
            // cuentas; si no, las dos bajan y suben la principal y la segunda choca con uq_cuenta_benef_principal
            // (500).
            cuentas.bloquearDelTitular(dsl, ctx.usuarioId());
            var cuenta = cuentas.ver(dsl, cuentaId).orElseThrow();
            if (!"PENDIENTE".equals(cuenta.estadoVerificacion())) {
                return new Salida(
                        cuenta.id(), cuenta.enmascarado(), cuenta.estadoVerificacion(), cuenta.bloqueadaHasta(), false);
            }
            String decision = doble.decidir(cuenta.enmascarado());
            if (!DECISIONES.contains(decision)) {
                throw new IllegalStateException("El verificador de prueba devolvio una decision fuera del contrato.");
            }
            OffsetDateTime disponibleDesde = ahora.plus(enfriamiento.vigente());
            if (!cuentas.decidirDePrueba(dsl, cuentaId, decision, ahora, disponibleDesde)) {
                // Otro pedido gano entre la lectura y la escritura: se devuelve lo que quedo guardado.
                var guardada = cuentas.ver(dsl, cuentaId).orElseThrow();
                return new Salida(
                        guardada.id(),
                        guardada.enmascarado(),
                        guardada.estadoVerificacion(),
                        guardada.bloqueadaHasta(),
                        false);
            }
            boolean verificada = "VERIFICADA".equals(decision);
            if (verificada) {
                // Una sola principal (R-BIL-17): la anterior baja ANTES, o el indice unico parcial rechaza la nueva.
                cuentas.quitarPrincipal(dsl, ctx.usuarioId());
                cuentas.designarPrincipal(dsl, cuentaId);
            }
            cuentas.bitacoraDePrueba(
                    dsl,
                    cuentaId,
                    ctx.usuarioId(),
                    ctx.rol(),
                    decision,
                    UUID.fromString(ctx.traza().id()),
                    ahora);
            // Solo identificadores (regla 90.2.1): ni numero, ni enmascarado, ni titular.
            BITACORA.info("CORR-A cuenta de cobro validada de PRUEBA: cuenta={}, decision={}", cuentaId, decision);
            return new Salida(cuentaId, cuenta.enmascarado(), decision, verificada ? disponibleDesde : null, true);
        });
    }

    public record Salida(
            UUID cuentaId, String numeroEnmascarado, String estado, OffsetDateTime disponibleDesde, boolean esNueva) {}
}
