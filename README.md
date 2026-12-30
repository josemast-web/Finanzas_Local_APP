# Fin$Easy

Aplicación Android personal para registrar movimientos en COP sin permiso de
Internet. El código tiene dos módulos: `:app` (captura, base local e interfaz) y
`:parser` (sanitización y análisis de mensajes, sin Android).

## Estado actual

En **Ajustes → Personalización** elige el modo claro, oscuro o del sistema.
Configura la vista inicial, la privacidad del resumen, el periodo de importación,
los límites de gasto, la nómina, los servicios y el margen de reinversión.
Guarda los cambios para aplicarlos. La primera lectura del gasto es silenciosa.
Los avisos usan un canal propio cuyo sonido puedes elegir en Android.

En **Ajustes → Guía de permisos** puedes habilitar por separado cada función.
En **Ajustes → Captura → Completar destinatarios** revisas hasta seis meses de
SMS bancarios registrados. **Movimientos → Destinos** agrupa gastos confirmados
por el nombre que aparece en cada movimiento. Toca un grupo para revisarlo.
Puedes editar el destinatario de un gasto desde el detalle. Los nombres
abreviados también se incluyen en las copias y las exportaciones CSV.

En **Movimientos → Calendario** puedes consultar qué pasó cada día, los pagos de
servicios y los vencimientos de CDT. En **Resumen**, el botón **Ya pagué**
cierra el aviso mensual sin crear un gasto. Android puede entregar los avisos
después de la hora prevista.

En **Resumen → Ver CDT y Cajitas**, distribuye el saldo total de cada cuenta
Nu. La app resta los montos apartados para estimar lo que queda libre. La
meta de ahorro muestra aportes futuros y ejemplos de reinversión con una
semana de margen por defecto. Verifica el plazo y la fecha de pago en Nu antes de invertir.

La importación de SMS históricos reconoce los formatos documentados de
Bancolombia: `Transferiste`, `Pagaste`, `Compraste` con tarjeta débito y
`Factura Programada`. Se confirman como gastos cuando la cuenta propia coincide
y no hay duplicado posible. Se pueden vincular varias terminaciones de tarjeta
débito a una cuenta. Los gastos quedan sin categoría con un recordatorio; los
ingresos reconocidos quedan pendientes de confirmación. Se pueden seleccionar
varios pendientes para confirmarlos y varios movimientos para asignarles una
categoría.

Resumen muestra el saldo estimado de las cuentas con opción de ocultar cifras,
ingresos y gastos del mes, una gráfica de línea de gastos diarios y una torta de
gastos por categoría. Los movimientos capturados admiten gestos de revisión;
ignorar requiere confirmación.

La captura de notificaciones admite las estructuras documentadas de
Bancolombia, Nequi y Nu. En el primer inicio se registran como fuentes las apps
bancarias conocidas que estén instaladas, y se solicita crear una cuenta con su
saldo actual antes de continuar. El acceso a notificaciones requiere el permiso
del sistema. La detección en vivo de una notificación
bancaria real y la recuperación después de reiniciar el teléfono siguen
pendientes de verificar. La app produce un APK de depuración; no hay firma de
publicación configurada. [Estado detallado](docs/15_IMPLEMENTATION_STATUS.md)
y [evidencia de pruebas](docs/10_VALIDATION_REPORT.md).

## Compilar

Abrir esta carpeta en Android Studio para instalar el SDK indicado por Gradle
y crear `local.properties` en el equipo. En PowerShell:

```powershell
.\gradlew.bat :parser:test :app:testProbeUnitTest
.\gradlew.bat :app:ktlintCheck :app:detekt :app:lintDebug
.\gradlew.bat :app:assembleDebug
python tools/verify_apk.py --aapt2 RUTA_A_AAPT2 --apk app/build/outputs/apk/debug/app-debug.apk
```

El APK queda en `app/build/outputs/apk/debug/`. Las pruebas instrumentadas usan
una aplicación `app.finanzas.probe` separada y un dispositivo autorizado:
`tools/run_device_tests.ps1`. La prueba publica notificaciones sintéticas, por
lo que debe ejecutarse con el teléfono de pruebas disponible.

## Trabajar en equipo

Leer [CONTRIBUTING.md](CONTRIBUTING.md), [CLAUDE.md](CLAUDE.md) y los contratos
de [datos](docs/02_DATA_AND_PIPELINE.md), [captura](docs/03_SECURITY_AND_CAPTURE.md)
y [aceptación](docs/05_ACCEPTANCE_TESTS.md) antes de cambiar el flujo financiero.
Los cambios se proponen en ramas y se revisan mediante pull requests. La app
no tiene licencia de código abierto ni configuración de publicación; decidirlos
antes de abrir el repositorio al público.

`local.properties`, compilaciones, registros locales, respaldos, claves y los
documentos originales del propietario están excluidos de Git. No incluir SMS
reales, nombres, números de cuenta, archivos de respaldo ni datos del teléfono
en issues, pruebas o commits. Los ejemplos versionados deben ser sintéticos y
sanitizados.

## Importar movimientos desde correos

En **Ajustes → Importar JSON → Elegir archivo JSON**, selecciona un archivo UTF-8
con la lista `emails` y los objetos `transaccion`. La vista previa muestra los
movimientos nuevos, los que requieren revisión y los posibles duplicados. La
confirmación agrega los nuevos. Los posibles duplicados se omiten salvo
selección expresa para revisión en Pendientes. Los avisos con
`contabilizar: false` se excluyen.
