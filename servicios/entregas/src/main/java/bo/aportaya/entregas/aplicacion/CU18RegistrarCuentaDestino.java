package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.LigaduraDeCuenta;
import bo.aportaya.entregas.dominio.NumeroDeCuentaProtegido;
import bo.aportaya.entregas.dominio.TitularidadDeCuenta;
import bo.aportaya.entregas.dominio.puertos.EnfriamientoDeCuentas;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio.Cuenta;
import bo.aportaya.entregas.infraestructura.PedidoDeRevision;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-18 · Registrar y verificar una cuenta bancaria de destino.
 *
 * <p>Dos cosas que no se negocian. **El numero nunca se guarda en claro** (R-SEG-01): la fila lleva el cifrado, un hash con
 * pimienta para buscar, y una version enmascarada. Y **la cuenta esta a nombre de quien la registra** (R-SEG-02): una cuenta de
 * destino ajena es la forma mas simple de sacar plata de un grupo hacia afuera.
 *
 * <p>La ventana de enfriamiento tras verificar existe porque si alguien toma una cuenta ajena, lo primero que hace es cambiar el
 * destino y retirar. El plazo le da al titular real el tiempo de enterarse y frenarlo.
 */
@Service
public class CU18RegistrarCuentaDestino {

    private static final Logger BITACORA = LoggerFactory.getLogger(CU18RegistrarCuentaDestino.class);

    private final Datos datos;
    private final CuentaDestinoRepositorio cuentas;
    private final Outbox outbox;
    private final Reloj reloj;
    private final String pimienta;
    private final String llaveDeCifrado;
    private final int versionLlave;
    private final int maximoDeCuentas;
    private final EnfriamientoDeCuentas ventanaDeEnfriamiento;

    @org.springframework.beans.factory.annotation.Autowired
    public CU18RegistrarCuentaDestino(
            Datos datos,
            CuentaDestinoRepositorio cuentas,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.seguridad.pimienta}") String pimienta,
            @Value("${aportaya.seguridad.llave-cifrado-cuentas}") String llaveDeCifrado,
            @Value("${aportaya.seguridad.version-llave}") int versionLlave,
            @Value("${aportaya.cuentas.maximo-por-usuario}") int maximoDeCuentas,
            EnfriamientoDeCuentas ventanaDeEnfriamiento) {
        this.datos = datos;
        this.cuentas = cuentas;
        this.outbox = outbox;
        this.reloj = reloj;
        this.pimienta = pimienta;
        // F1.L2.M07: una sola llave para el hash y el cifrado haria que filtrar una fuera filtrar las dos. Se valida al
        // arrancar: el servicio no levanta con la llave vacia ni igual a la pimienta (regla 90.3.4).
        if (llaveDeCifrado == null || llaveDeCifrado.isBlank() || llaveDeCifrado.equals(pimienta)) {
            throw new IllegalStateException(
                    "aportaya.seguridad.llave-cifrado-cuentas falta o es igual a la pimienta: entregas no arranca");
        }
        this.llaveDeCifrado = llaveDeCifrado;
        this.versionLlave = versionLlave;
        this.maximoDeCuentas = maximoDeCuentas;
        this.ventanaDeEnfriamiento = ventanaDeEnfriamiento;
    }

    /** Con una ventana fija: la usan las pruebas, con un valor SINTETICO. */
    public CU18RegistrarCuentaDestino(
            Datos datos,
            CuentaDestinoRepositorio cuentas,
            Outbox outbox,
            Reloj reloj,
            String pimienta,
            String llaveDeCifrado,
            int versionLlave,
            int maximoDeCuentas,
            Duration ventanaDeEnfriamiento) {
        this(
                datos,
                cuentas,
                outbox,
                reloj,
                pimienta,
                llaveDeCifrado,
                versionLlave,
                maximoDeCuentas,
                EnfriamientoDeCuentas.fijo(ventanaDeEnfriamiento));
    }

    /** Sin confirmacion: registra una cuenta o devuelve la que ya esta, pero no pide la revision de una rechazada. */
    @Transactional
    public SalidaRegistro registrar(EntradaRegistro entrada, ContextoSesion ctx) {
        return registrar(entrada, LigaduraDeCuenta.REGISTRAR, ctx);
    }

    /** @param claveConfirmada la {@code clave} de la ligadura que la persona confirmo ({@link CuentaDestinoConfirmada}) */
    @Transactional
    public SalidaRegistro registrar(EntradaRegistro entrada, String claveConfirmada, ContextoSesion ctx) {
        // Se calculan ANTES de tocar la base: el numero en claro no entra a ninguna consulta, ni a una que vaya a fallar.
        // SEG-007: enmascarado, hash y cifrado salen del mismo numero, en el servidor.
        var protegido = NumeroDeCuentaProtegido.de(entrada.numeroEnClaro(), pimienta, versionLlave, llaveDeCifrado);
        var enmascarada = protegido.enmascarada();

        // AP-CU18-01 · R-SEG-02: la cuenta es de quien la registra.
        if (!TitularidadDeCuenta.coincide(
                entrada.titularNombre(),
                entrada.titularDocumento(),
                entrada.nombreDelUsuario(),
                entrada.documentoDelUsuario())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(18, 1), "El titular de la cuenta no coincide con quien la registra.");
        }

        return datos.conContexto(ctx, dsl -> {
            cuentas.turnarRegistros(dsl, ctx.usuarioId());
            // AP-CU18-02: la misma cuenta dos veces no es un error del usuario; se le devuelve la que ya tiene.
            var repetida = cuentas.porHash(dsl, ctx.usuarioId(), enmascarada.hash());
            if (repetida.isPresent()) {
                var previa = repetida.get();
                if (CuentaYaRegistrada.rechazada(previa)) {
                    CuentaYaRegistrada.exigirConfirmada(previa, claveConfirmada);
                    return pedirRevision(dsl, previa, entrada, ctx);
                }
                CuentaYaRegistrada.exigirMismosDatos(previa, entrada);
                return new SalidaRegistro(
                        previa.id(), previa.enmascarado(), previa.estadoVerificacion(), false, previa.entidad());
            }
            exigirLugar(dsl, ctx.usuarioId());

            boolean primera = cuentas.cuantasTiene(dsl, ctx.usuarioId()) == 0;
            UUID cuentaId = cuentas.registrar(
                    dsl,
                    ctx.usuarioId(),
                    entrada.tipoCuenta(),
                    entrada.entidadFinanciera(),
                    protegido.cifrado(),
                    enmascarada,
                    entrada.titularNombre(),
                    entrada.titularDocumento(),
                    entrada.moneda(),
                    primera);

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "entregas.cuenta_destino_registrada",
                            "cuenta_bancaria_beneficiario",
                            cuentaId,
                            // El evento lleva el ENMASCARADO, nunca el numero: se replica, se archiva y se lee en
                            // veinte lugares.
                            Map.of(
                                    "usuarioId", ctx.usuarioId().toString(),
                                    "numeroEnmascarado", enmascarada.enmascarado(),
                                    "entidad", entrada.entidadFinanciera()),
                            UUID.fromString(ctx.traza().id())));

            return new SalidaRegistro(
                    cuentaId, enmascarada.enmascarado(), "PENDIENTE", true, entrada.entidadFinanciera());
        });
    }

    /** AP-CU18-06: un tope de cuentas por usuario. Diez destinos distintos para la misma persona es un patron, no una comodidad. */
    void exigirLugar(org.jooq.DSLContext dsl, UUID usuarioId) {
        if (cuentas.cuantasTiene(dsl, usuarioId) >= maximoDeCuentas) {
            throw new ErrorDeNegocio(
                    CodigoError.de(18, 6), "Ya tiene " + maximoDeCuentas + " cuentas registradas: no se admiten mas.");
        }
    }

    /**
     * P-25b (decision de Pablo del 2026-12-02, R10-27) · volver a registrar la MISMA cuenta rechazada, igual o corregida, es pedir su
     * revision: {@link PedidoDeRevision#aplicar} dice en que estado queda. Queda en la bitacora y se anuncia; la decision RECHAZADA no
     * se toca. Si dos pedidos llegan juntos, el {@code UPDATE ... WHERE estado = 'RECHAZADA'} deja pasar uno.
     */
    private SalidaRegistro pedirRevision(
            org.jooq.DSLContext dsl, Cuenta previa, EntradaRegistro entrada, ContextoSesion ctx) {
        var pedida = CuentaYaRegistrada.conQueDatos(previa, entrada);
        var quedo = PedidoDeRevision.aplicar(dsl, previa.id(), pedida);
        if (quedo.isPresent()) {
            UUID correlacion = UUID.fromString(ctx.traza().id());
            OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
            PedidoDeRevision.bitacora(dsl, previa, pedida, quedo.get(), ctx.rol(), correlacion, ahora);
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "entregas.cuenta_destino_revision_pedida",
                            "cuenta_bancaria_beneficiario",
                            previa.id(),
                            // Solo identificadores: ni numero ni titular (regla 90.2.1).
                            Map.of("titularId", ctx.usuarioId().toString()),
                            correlacion));
            return new SalidaRegistro(previa.id(), previa.enmascarado(), quedo.get(), false, pedida.entidad());
        }
        Cuenta actual = cuentas.ver(dsl, previa.id()).orElseThrow();
        if (CuentaYaRegistrada.rechazada(actual)) {
            BITACORA.warn("cuenta {}: rechazada, y el pedido de revision no la cambia", actual.id());
        } else {
            CuentaYaRegistrada.exigirMismosDatos(actual, entrada); // ya no estaba rechazada: nada se corrigio
        }
        return new SalidaRegistro(
                actual.id(), actual.enmascarado(), actual.estadoVerificacion(), false, actual.entidad());
    }

    /** Los tres metodos de titularidad que define CU-18 (paso 4). Ningun otro, y ninguno lo cierra el titular. */
    static final java.util.Set<String> METODOS = java.util.Set.of("MICRODEPOSITO", "CONSULTA_PROVEEDOR", "COMPROBANTE");

    /**
     * R10-02 (REV-10, B-48) · el TITULAR pide la verificacion: queda registrado el metodo y la cuenta sigue PENDIENTE.
     * Una autodeclaracion nunca verifica (regla 91.3.3): VERIFICADA solo la deja el verificador de titularidad
     * (proveedor, micro-deposito informado o comprobante revisado por soporte con cuatro ojos), que todavia no existe
     * (F3.L2.M03 · DECISION_REQUIRED). Hasta entonces la cuenta no puede recibir un desembolso (R-DES-02).
     */
    @Transactional
    public SalidaVerificacion verificar(UUID cuentaId, String metodo, ContextoSesion ctx) {
        if (metodo == null || !METODOS.contains(metodo)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(18, 7),
                    "Ese metodo de verificacion no existe: son micro-deposito, consulta al proveedor o comprobante.");
        }
        return datos.conContexto(ctx, dsl -> {
            var cuenta = cuentas.ver(dsl, cuentaId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(18, 4), "Esa cuenta no existe."));
            if (!cuenta.usuarioId().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(CodigoError.de(18, 1), "Esa cuenta no es de quien la esta verificando.");
            }
            boolean registrado = cuentas.pedirVerificacion(dsl, cuentaId, metodo);
            return new SalidaVerificacion(cuentaId, cuenta.estadoVerificacion(), cuenta.bloqueadaHasta(), registrado);
        });
    }

    /** Si la cuenta puede recibir plata ahora, y si no, cuanto falta. */
    @Transactional(readOnly = true)
    public Disponibilidad disponibilidad(UUID cuentaId, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            var cuenta = cuentas.ver(dsl, cuentaId)
                    .filter(c -> c.usuarioId().equals(ctx.usuarioId()))
                    // H1.S2.M3 (BOLA): la cuenta ajena responde igual que la inexistente; no se revela de quién es.
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(18, 4), "Esa cuenta no existe."));
            if (!cuenta.estaVerificada()) {
                return new Disponibilidad(false, Duration.ZERO, "La cuenta todavia no esta verificada");
            }
            if (cuenta.bloqueadaHasta() != null && ahora.isBefore(cuenta.bloqueadaHasta())) {
                Duration falta = Duration.between(ahora, cuenta.bloqueadaHasta());
                // Se le dice CUANTO falta: negar sin explicar hace ver una medida de seguridad como una falla.
                return new Disponibilidad(
                        false, falta, "Faltan " + falta.toHours() + " horas para que la cuenta quede disponible");
            }
            return new Disponibilidad(true, Duration.ZERO, "Disponible");
        });
    }

    /** Una sola principal por usuario (R-BIL-17). */
    @Transactional
    public boolean designarPrincipal(UUID cuentaId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var cuenta = cuentas.ver(dsl, cuentaId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(18, 4), "Esa cuenta no existe."));
            if (!cuenta.usuarioId().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(CodigoError.de(18, 1), "Esa cuenta no es suya.");
            }
            // Se baja la anterior ANTES: si no, el indice unico parcial rechaza la segunda y el usuario ve un error.
            cuentas.quitarPrincipal(dsl, ctx.usuarioId());
            return cuentas.designarPrincipal(dsl, cuentaId);
        });
    }

    public record EntradaRegistro(
            String tipoCuenta,
            String entidadFinanciera,
            String numeroEnClaro,
            String titularNombre,
            String titularDocumento,
            String nombreDelUsuario,
            String documentoDelUsuario,
            String moneda) {}

    public record SalidaRegistro(
            UUID cuentaId, String numeroEnmascarado, String estado, boolean esNueva, String entidad) {}

    public record SalidaVerificacion(UUID cuentaId, String estado, OffsetDateTime disponibleDesde, boolean esNueva) {}

    public record Disponibilidad(boolean disponible, Duration restante, String motivo) {}
}
