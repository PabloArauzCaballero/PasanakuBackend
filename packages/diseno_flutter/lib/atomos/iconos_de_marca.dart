import 'package:flutter/material.dart' show Icons;
import 'package:flutter/widgets.dart';
import 'package:lucide_icons_flutter/lucide_icons.dart';

/// **Los íconos de la app, por lo que significan** (ADR-053: Lucide, trazo uniforme).
///
/// Una pantalla pide `IconosDeMarca.aportar`, no `LucideIcons.handCoins`: si mañana el
/// ícono de «aportar» cambia, cambia acá y en ningún otro lado. Las pantallas no importan
/// `lucide_icons_flutter` directo.
abstract final class IconosDeMarca {
  // Navegación
  static const IconData inicio = LucideIcons.house;
  static const IconData grupos = LucideIcons.users;
  static const IconData escanear = LucideIcons.scanLine;
  static const IconData movimientos = LucideIcons.arrowLeftRight;
  static const IconData perfil = LucideIcons.user;
  static const IconData ayuda = LucideIcons.lifeBuoy;
  static const IconData tienda = LucideIcons.store;

  // Acciones de dinero
  static const IconData recargar = LucideIcons.plus;
  static const IconData enviar = LucideIcons.arrowUpRight;
  static const IconData aportar = LucideIcons.handCoins;
  static const IconData retirar = LucideIcons.landmark;
  static const IconData qr = LucideIcons.qrCode;

  // Saldo y confianza
  static const IconData mostrarSaldo = LucideIcons.eye;
  static const IconData ocultarSaldo = LucideIcons.eyeOff;
  static const IconData custodia = LucideIcons.shieldCheck;
  static const IconData subida = LucideIcons.trendingUp;
  static const IconData vencimiento = LucideIcons.calendarClock;
  static const IconData periodo = LucideIcons.calendarRange;
  static const IconData compartir = LucideIcons.share2;
  static const IconData solicitudes = LucideIcons.userPlus;
  static const IconData reputacion = LucideIcons.award;
  static const IconData recienEmpiezas = LucideIcons.sprout;

  // Movimientos: el sentido, cuando el contrato no dice más…
  static const IconData entra = LucideIcons.arrowDownLeft;
  static const IconData sale = LucideIcons.arrowUpRight;
  static const IconData billetera = LucideIcons.wallet;

  // …y qué pasó, cuando sí lo dice (`TipoDeMovimiento`).
  static const IconData ingresoDesdeBanco = LucideIcons.banknoteArrowDown;
  static const IconData salidaAlBanco = LucideIcons.banknoteArrowUp;
  static const IconData entregaDelFondo = LucideIcons.piggyBank;
  static const IconData comision = LucideIcons.receiptText;
  static const IconData reverso = LucideIcons.undo2;
  static const IconData rechazado = LucideIcons.ban;
  static const IconData bono = LucideIcons.partyPopper;

  // Estados vacíos (`MotivoVacio`)
  static const IconData sinDatos = LucideIcons.inbox;
  static const IconData porFiltro = LucideIcons.filterX;
  static const IconData porPermiso = LucideIcons.lock;

  // Estados de error (`EstadoError`)
  static const IconData sinConexion = LucideIcons.wifiOff;
  static const IconData falloDeCarga = LucideIcons.circleAlert;

  // Canales de pago
  static const IconData canalBilletera = LucideIcons.wallet;
  static const IconData canalQr = LucideIcons.qrCode;
  static const IconData canalBanco = LucideIcons.landmark;
  static const IconData canalTarjeta = LucideIcons.creditCard;

  // Trámites (estado de una verificación)
  static const IconData enEspera = LucideIcons.hourglass;
  static const IconData tramiteListo = LucideIcons.circleCheck;
  static const IconData tramiteFallido = LucideIcons.circleX;

  // Cuenta
  static const IconData verificada = LucideIcons.badgeCheck;
  static const IconData contrasena = LucideIcons.keyRound;
  static const IconData guia = LucideIcons.bookOpen;
  static const IconData cerrarSesion = LucideIcons.logOut;
  static const IconData darDeBaja = LucideIcons.userX;
  static const IconData expediente = LucideIcons.fileCheck;

  // Estado por tono (`ChipEstado`): el ícono dice lo que el color solo no puede decir.
  static const IconData estadoOk = LucideIcons.circleCheck;
  static const IconData estadoAviso = LucideIcons.triangleAlert;
  static const IconData estadoError = LucideIcons.circleAlert;
  static const IconData estadoInfo = LucideIcons.info;
  static const IconData estadoNeutro = LucideIcons.circleDot;
  static const IconData estadoMarca = LucideIcons.badgeCheck;

  // Interfaz
  static const IconData avisos = LucideIcons.bell;
  static const IconData seguir = LucideIcons.chevronRight;
  static const IconData listo = LucideIcons.circleCheck;

  // Barrido de `Icons.*` de Material (H4.S1.M9): un sustantivo por ícono, mismo trazo Lucide.
  static const IconData candado = LucideIcons.lock;
  static const IconData estrella = LucideIcons.star;
  static const IconData reintentar = LucideIcons.refreshCw;
  static const IconData camara = LucideIcons.camera;
  static const IconData tilde = LucideIcons.check;
  static const IconData credencial = LucideIcons.idCard;
  static const IconData filtros = LucideIcons.slidersHorizontal;
  static const IconData correo = LucideIcons.mail;
  static const IconData fechaConfirmada = LucideIcons.calendarCheck;
  static const IconData luz = LucideIcons.sun;
  static const IconData celular = LucideIcons.smartphone;
  static const IconData comprobante = LucideIcons.receiptText;
  static const IconData galeria = LucideIcons.images;
  static const IconData persona = LucideIcons.user;
  static const IconData cuentaDePerfil = LucideIcons.circleUser;
  static const IconData envio = LucideIcons.truck;
  static const IconData rostro = LucideIcons.scanFace;
  static const IconData cerrar = LucideIcons.x;
  static const IconData siguiente = LucideIcons.arrowRight;
  static const IconData volver = LucideIcons.arrowLeft;
  static const IconData sinLimite = LucideIcons.infinity;
  static const IconData trabajo = LucideIcons.briefcase;
  static const IconData identidadVerificada = LucideIcons.userCheck;
  static const IconData giroDerecha = LucideIcons.cornerUpRight;
  static const IconData giroIzquierda = LucideIcons.cornerUpLeft;
  static const IconData ordenar = LucideIcons.arrowUpDown;
  static const IconData mensaje = LucideIcons.messageSquare;
  static const IconData reloj = LucideIcons.clock;
  static const IconData ahorro = LucideIcons.piggyBank;
  static const IconData escanearQr = LucideIcons.scanQrCode;
  static const IconData reproducir = LucideIcons.circlePlay;
  static const IconData ubicacion = LucideIcons.mapPin;
  static const IconData agregarPersona = LucideIcons.userPlus;
  static const IconData pagos = LucideIcons.banknote;
  static const IconData miUbicacion = LucideIcons.locateFixed;
  static const IconData ingresar = LucideIcons.logIn;
  static const IconData lista = LucideIcons.list;
  static const IconData idea = LucideIcons.lightbulb;
  static const IconData inventario = LucideIcons.package;
  static const IconData darVuelta = LucideIcons.flipHorizontal;
  static const IconData flashApagado = LucideIcons.zapOff;
  static const IconData bandera = LucideIcons.flag;
  static const IconData sinRostro = LucideIcons.userRoundX;
  static const IconData fecha = LucideIcons.calendar;
  static const IconData editar = LucideIcons.pencil;
  static const IconData eliminar = LucideIcons.trash2;
  static const IconData eliminarParaSiempre = LucideIcons.trash;
  static const IconData encuadre = LucideIcons.scan;
  static const IconData copiar = LucideIcons.copy;
  static const IconData contacto = LucideIcons.contactRound;
  static const IconData circulo = LucideIcons.circle;
  static const IconData chat = LucideIcons.messageCircle;
  static const IconData enfocar = LucideIcons.focus;
  static const IconData categoria = LucideIcons.shapes;
  static const IconData mejorar = LucideIcons.sparkles;
  static const IconData subir = LucideIcons.arrowUp;
  static const IconData bajar = LucideIcons.arrowDown;

  // Controles
  static const IconData buscar = LucideIcons.search;
  static const IconData agregar = LucideIcons.plus;
  static const IconData quitar = LucideIcons.minus;
  static const IconData borrarTecla = LucideIcons.delete;
  static const IconData desplegar = LucideIcons.chevronsUpDown;
  static const IconData anterior = LucideIcons.chevronLeft;
  static const IconData guardar = LucideIcons.bookmark;
  static const IconData guardado = LucideIcons.bookmarkCheck;
  static const IconData abrirAfuera = LucideIcons.externalLink;
  static const IconData cumpleanos = LucideIcons.cake;
  static const IconData diferencia = LucideIcons.diff;

  // Conversaciones
  static const IconData mandar = LucideIcons.sendHorizontal;
  static const IconData microfono = LucideIcons.mic;
  static const IconData pausar = LucideIcons.pause;
  static const IconData escuchar = LucideIcons.play;
  static const IconData entregado = LucideIcons.checkCheck;
  static const IconData silenciado = LucideIcons.bellOff;

  // Avisos y reputación
  static const IconData avisoNuevo = LucideIcons.bellRing;
  static const IconData ofertas = LucideIcons.badgePercent;
  static const IconData novedades = LucideIcons.megaphone;
  static const IconData escudo = LucideIcons.shield;
  static const IconData escudoEnRevision = LucideIcons.shieldAlert;
  static const IconData personaProtegida = LucideIcons.userLock;
  static const IconData racha = LucideIcons.flame;
  static const IconData trofeo = LucideIcons.trophy;
  static const IconData juego = LucideIcons.dices;
  static const IconData historial = LucideIcons.history;
  static const IconData ciclo = LucideIcons.repeat2;
  static const IconData turnos = LucideIcons.galleryHorizontalEnd;

  // Una calificación necesita la estrella LLENA y Lucide solo dibuja contornos: son los
  // únicos íconos de Material de la app. Se usan juntas, nunca al lado de [estrella].
  static const IconData estrellaLlena = Icons.star;
  static const IconData estrellaMedia = Icons.star_half;
  static const IconData estrellaVacia = Icons.star_border;
}
