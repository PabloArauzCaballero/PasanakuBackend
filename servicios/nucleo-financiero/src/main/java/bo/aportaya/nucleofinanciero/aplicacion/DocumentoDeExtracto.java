package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.ArmarExtracto.Armado;
import bo.aportaya.nucleofinanciero.dominio.CodigoDeComprobacion;
import bo.aportaya.nucleofinanciero.dominio.Extracto;
import bo.aportaya.plataforma.documentos.Documento;
import bo.aportaya.plataforma.documentos.Documento.Columna;
import bo.aportaya.plataforma.documentos.Documento.Dato;
import bo.aportaya.plataforma.documentos.Documento.Tipo;
import bo.aportaya.plataforma.documentos.Documento.Verificacion;
import bo.aportaya.plataforma.documentos.Filas;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Como se ve el extracto en papel o en planilla. Puro: mismo extracto, mismo documento. */
final class DocumentoDeExtracto {

    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DIA_Y_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final String MARCA_DE_PRUEBA = "[SIMULADO] ";

    private static final List<Columna> COLUMNAS = List.of(
            new Columna("Fecha", Tipo.TEXTO, 4),
            new Columna("Descripción", Tipo.TEXTO, 8),
            new Columna("Referencia", Tipo.TEXTO, 4),
            new Columna("Débito", Tipo.NUMERO, 3),
            new Columna("Crédito", Tipo.NUMERO, 3),
            new Columna("Saldo", Tipo.NUMERO, 3));

    private DocumentoDeExtracto() {}

    static Documento de(String titular, Armado armado, CodigoDeComprobacion codigo, byte[] qr, Instant emitidoEn) {
        Extracto e = armado.extracto();
        var datos = new ArrayList<Dato>();
        datos.add(new Dato("Titular", titular));
        datos.add(new Dato("Cuenta", armado.cuentaEnmascarada()));
        datos.add(new Dato("Moneda", e.moneda() == Moneda.BOB ? "Bolivianos (BOB)" : "Dólares (USD)"));
        datos.add(new Dato("Período", "del " + DIA.format(e.desde()) + " al " + DIA.format(e.hasta())));
        datos.add(new Dato("Emitido", DIA_Y_HORA.format(emitidoEn.atZone(Reloj.ZONA)) + ", hora de Bolivia"));
        armado.abiertaEnElPeriodo()
                .ifPresent(dia -> datos.add(new Dato("Apertura", "la cuenta se abrió el " + DIA.format(dia) + ".")));
        if (armado.diasSinCerrar()) {
            datos.add(new Dato("Cierre", "incluye días que Contabilidad todavía no cerró."));
        }
        if (e.incluyeSimulados()) {
            datos.add(new Dato("Aviso", "los movimientos marcados como simulados son de prueba y no son dinero real."));
        }
        if (e.lineas().isEmpty()) {
            datos.add(new Dato("Movimientos", "no hubo en este período."));
        }

        var totales = new ArrayList<Dato>();
        totales.add(importe("Total de débitos", e.totalDebitos()));
        totales.add(importe("Total de créditos", e.totalCreditos()));
        totales.add(importe("Saldo final", e.saldoFinal()));
        armado.saldoDeHoy().filter(s -> !s.retenido().esCero()).ifPresent(s -> {
            totales.add(importe("Retenido dentro del saldo final", s.retenido()));
            totales.add(importe("Disponible dentro del saldo final", s.disponible()));
        });
        return new Documento(
                "AportaYa · Extracto de cuenta",
                datos,
                COLUMNAS,
                totales,
                Optional.of(new Verificacion(codigo.impreso(), qr)));
    }

    static Filas filas(Extracto e) {
        return escribir -> {
            // Como en el extracto de un banco: el saldo que venia es el primer renglon de la tabla.
            escribir.accept(List.of(DIA.format(e.desde()), "Saldo inicial", "", "", "", numero(e.saldoInicial())));
            e.lineas()
                    .forEach(l -> escribir.accept(List.of(
                            DIA_Y_HORA.format(l.cuando()),
                            (l.simulado() ? MARCA_DE_PRUEBA : "") + l.descripcion(),
                            l.referencia(),
                            l.debito().map(DocumentoDeExtracto::numero).orElse(""),
                            l.credito().map(DocumentoDeExtracto::numero).orElse(""),
                            numero(l.saldo()))));
        };
    }

    private static Dato importe(String etiqueta, Dinero monto) {
        return new Dato(etiqueta, numero(monto));
    }

    private static String numero(Dinero monto) {
        return monto.monto().toPlainString();
    }
}
