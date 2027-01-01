# Gym Tracker para Android

Aplicación nativa en Kotlin, Jetpack Compose y Material 3. Compatible desde Android 9. Funciona sin cuenta. Incluye almacenamiento privado SQLite, sincronización mediante WorkManager, copias opcionales en Drive y escritura opcional de peso en Health Connect.

## Probar sin instalar cada versión en el celular

En esta PC puedes abrir cualquiera de las dos variantes sin cambiar de rama. Los dos archivos CMD están en la carpeta del proyecto junto a sus APK locales. Las APK se excluyen de Git.

| Abrir con doble clic | APK local | Variante |
| --- | --- | --- |
| `run-emulator.cmd` | `gym-tracker.apk` | Gym Tracker con Material 3 |
| `run-astryx.cmd` | `gym-tracker-astryx.apk` | Vista previa Astryx con Figtree y datos de ejemplo |

Ambas usan el mismo emulador Gym y paquetes distintos. Puedes alternar entre ellas sin cerrar Android. Astryx no accede a Internet ni a Health Connect. Su lanzador verifica el identificador de la APK y avisa si su versión es anterior a la del proyecto. Para renovar la vista previa, integra `main` en `design/astryx` en otra carpeta de trabajo, ejecuta `.\build.ps1` allí y copia únicamente `gym-tracker-astryx.apk` a esta carpeta.

1. En la PC de desarrollo, abre `run-emulator.cmd` desde el Explorador de archivos. Se abrirá una ventana de Android con la última `gym-tracker.apk` compilada. Espera al arranque de Android la primera vez.
2. Deja la ventana abierta. Tras compilar una versión nueva, vuelve a ejecutar el mismo archivo. El lanzador actualiza la app en el dispositivo virtual Gym del puerto 5580. No selecciona teléfonos conectados por USB.
3. Usa la ventana para probar la interfaz. El emulador arranca con una copia temporal del perfil de pruebas. Puede mostrar registros de ejemplo. Al cerrar la ventana se descartan los cambios de esa ejecución. Este perfil carece de Google Play Services. Para validar el envío a Google, usa un dispositivo compatible y una copia de la hoja.

Para controlar esa ventana desde el celular puedes configurar [Escritorio Remoto de Chrome](https://support.google.com/chrome/answer/1649523?co=GENIE.Platform%3DAndroid&hl=es) en una PC de confianza y acceder desde Android. Requiere mantener la PC encendida y da acceso al escritorio completo. El lanzador no activa el acceso remoto. Durante el desarrollo, [Live Edit de Android Studio](https://developer.android.com/develop/ui/compose/tooling/iterative-development) permite probar ciertos cambios de Compose en ejecución. Una actualización nativa del teléfono sigue requiriendo instalar la nueva versión.

El lanzador presupone el SDK indicado en `local.properties` y el perfil Gym en `avd` dentro de ese SDK. La APK personal se genera con `.\build.ps1 -Personal` en esta PC.

## Dibujos de ejercicios

Para editar un ejercicio existente sin empezar una sesión, toca el título de la rutina en **Entrenar**, abre **Catálogo de ejercicios** y busca por nombre en español o inglés. También puedes elegir una ilustración mientras entrenas.

En **Entrenar**, toca un ejercicio y pulsa el lápiz del dibujo. En una sesión abre el botón de información. En **Añadir ejercicio**, toca la miniatura para elegir otra ilustración. Tocar el nombre conserva la acción de añadir. En la selección puedes buscar en español o inglés, quitar el dibujo o restablecer la sugerencia.

En **Añadir ejercicio**, escribe el nombre y toca **Nuevo**. Elige músculo, dibujo, repeticiones e incremento. Los ejercicios personales se guardan en SQLite y en las copias. La sincronización de una sesión mixta conserva en la hoja sus ejercicios originales. Evita crear en la hoja un nombre que ya esté en tu catálogo personal.

En **Elegir entrenamiento** puedes iniciar un entrenamiento libre. El lápiz de cada rutina ofrece **Crear copia** para las plantillas y **Editar días** para las tuyas. [Comparación de diez aplicaciones y decisiones](docs/research-047.md).

Las elecciones se incluyen en las copias JSON, SQLite y en las de Drive si están activadas. Los dibujos se consultan sin conexión. Solo se guarda la referencia elegida en la preferencia `exerciseArt`. Las copias anteriores usan las sugerencias iniciales.

Se utiliza una selección de [Open Exercise Art de Alex Mollard](https://github.com/AlexMollard/Open-Exercise-Art) bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). Los dibujos y el índice adaptados mantienen esa licencia. Gym Tracker aporta cinco diseños de máquinas adicionales con la misma licencia. [Detalles del catálogo y reproducción de los recursos](docs/design.md#biblioteca-de-dibujos).

## Uso

### Notas por ejercicio

En **Entrenar**, abre un ejercicio y toca **Nota** antes o durante la sesión. Puedes guardar hasta 180 caracteres en varias líneas, por ejemplo, la altura del asiento y el agarre. El recordatorio aparece en la lista y junto al objetivo cada vez que vuelvas a ese ejercicio, incluso en otra rutina. Toca el papel para leer la nota completa, editarla o eliminarla.

La nota se guarda al pulsar **Guardar**, aunque luego canceles el entrenamiento. Se conserva en el dispositivo y en las copias JSON, SQLite y de Drive si las activas. No se envía a Sheets.

### Entrenamientos y registros

- En **Entrenar**, toca el título para elegir el entrenamiento por su nombre. Puedes abrir directamente cualquier ejercicio. **Añadir** busca por nombre o grupo muscular, también durante la sesión. Solo se añaden a la sesión actual. El catálogo y los planes originales se editan en Sheets. En el selector, pulsa **+ Rutina** para crear un plan con entrenamientos, ejercicios y series. El lápiz cambia el nombre visible de una rutina. Estos cambios se guardan en la aplicación y sus copias, sin modificar la pestaña Rutina.
- El panel inferior separa peso y repeticiones. Toca **kg** o **lb** debajo de la cifra para cambiar de unidad. El peso se convierte sin perder precisión. Este control también está en **Peso** y al corregir series. Al modificar una sugerencia verás el valor original arriba. La siguiente serie parte del peso y las repeticiones que guardaste. Toca el dato para editarlo. El primer número reemplaza la sugerencia. Pulsa **Anterior** cuando aparezca el icono de copia para reutilizar el peso y las repeticiones de esa serie. Revisa las cifras y pulsa **Guardar serie**. Los controles de ajuste usan el salto del ejercicio. **Guardar serie** registra la hora. Toca una serie guardada para corregirla antes de finalizar.
- **Mostrar descanso** está desactivado inicialmente. Al activarlo aparecen los minutos propuestos y la cuenta atrás. Los tiempos de sesión y las marcas por serie funcionan independientemente.
- **Finalizar** conserva únicamente los ejercicios realizados, en orden de primera serie. Para abandonar el entrenamiento, pulsa **Cancelar** y **Salir sin guardar**. Se descarta el borrador completo sin añadir registros ni modificar la asistencia. El historial se puede consultar sin conexión. Al sincronizar, Sheets aporta el catálogo, los planes, los pesajes, los registros y las recomendaciones. Los cálculos locales de progresión sin conexión son aproximados.
- **Historial** conserva el nombre del entrenamiento elegido aunque omitas ejercicios o agregues otros. Si solo registras ejercicios añadidos por separado, se muestran los grupos musculares. La sincronización lee el plan capturado en la columna BA. Si el nombre falta o hay planes contradictorios, se muestran los grupos musculares. Las copias anteriores pueden necesitar una sincronización para recuperar los nombres. Las sugerencias de peso se aplican al teclado sin mostrar el consejo de la hoja.
- En español, los encabezados con día de la semana usan el formato «Jueves, 31 de dic. de 2026». Los meses abreviados también llevan punto en los intervalos y las gráficas. Las fechas numéricas conservan el orden elegido en **Idioma y formatos**.
- En la tabla de **Historial**, cada valor queda centrado bajo su encabezado. **Peso** indica la unidad elegida (kg o lb) y **Hora** muestra cuándo se guardó cada serie. Entre dos registros consecutivos del mismo ejercicio se muestra el intervalo en minutos y segundos. Por ejemplo, **02:15 min** son dos minutos y quince segundos. Si falta una hora, se omite el intervalo correspondiente. **Cambios de ejercicio** reúne al final de la sesión los tiempos de transición. Cada intervalo identifica los dos ejercicios y distingue la apertura del siguiente ejercicio de su registro.
- En **Historial**, toca la frecuencia para elegir de uno a seis días por semana o **Todos los días**. En la semana o en **Calendario**, toca hoy o una fecha anterior y pulsa **Marcar asistencia** para contar una visita sin crear ejercicios ni filas en Sheets. Toca la marca manual y pulsa **Quitar marca** para deshacerla. Las sesiones guardadas cuentan automáticamente, incluso sin conexión. Un día cuenta una sola vez. Toca una fecha con registros para consultarlos. Las marcas manuales se conservan en la base local, en las exportaciones de datos JSON y SQLite y en las copias privadas de Drive si están activadas. **Ver todo** quita el filtro.
- En **Ajustes**, busca **Inicio de la semana** en **Idioma y formatos**. Lunes es el valor inicial. Al elegir domingo se recalculan las semanas de Historial, Progreso y las rachas. Los calendarios siguen la misma preferencia.
- En **Idioma y formatos**, el modo **Idioma** usa kg y coma en español, lb y punto en inglés. Puedes ajustar ambas preferencias por separado. La conversión usa 1 lb = 0,45359237 kg. Los registros se guardan en kg. El redondeo a un decimal es de presentación.
- Las gráficas de rutina, ejercicio y peso empiezan en **1 mes**. Toca el período junto al título para elegir una semana, uno, tres o seis meses, un año o todo el historial. Cada gráfica indica las fechas incluidas.
- **Progreso** abre **Rutina**. Cambia de rutina desde el título o filtra por día. Cada barra vertical indica las series y el intervalo de fechas. Toca una semana con registros para ver el trabajo por músculo. Pulsa un consejo para ver las dos sesiones, la lógica del cálculo y el acceso al ejercicio. [Cálculos y límites de los consejos](docs/routine-progress.md).
- En **Ejercicio**, toca el nombre para elegir otro movimiento. La métrica controla el resumen, el récord y la gráfica. Toca o arrastra sobre los puntos para consultar el valor y la fecha. Los controles laterales avanzan un registro cada vez. En **Historial**, toca el ejercicio para consultar el mismo informe sin perder la búsqueda. **Semana** agrupa el resumen y los músculos de todas las sesiones del intervalo.
- En **Historial**, abre la sesión y pulsa el lápiz junto al título. Toca una serie para corregirla, usa el signo más para añadir otra o la papelera del teclado para quitarla. Conserva al menos una serie por ejercicio. Toca la fecha para cambiar de día y pulsa **Guardar cambios**. Al volver sin guardar, puedes descartar las modificaciones. Las series añadidas después quedan sin hora y las correcciones de fecha conservan las horas y descansos originales.
- En **Peso** puedes registrar una medición al día. Usa el calendario para elegir una fecha pasada. Los días con un punto ya tienen pesajes y al tocarlos puedes corregirlos. Las fechas futuras están desactivadas. Para pesajes de días anteriores se toma el inicio del día en la zona horaria de la hoja. Toca **Editar peso de hoy** o cualquier fila del registro para corregir el valor. Para borrarlo, toca la papelera y confirma la fecha y el peso. Si cancelas, se conserva el valor que estabas escribiendo. Cuando hay varias mediciones importadas del mismo día, cada una tiene su propio número de registro.
- **Deshacer** está disponible durante diez segundos tras eliminar un pesaje o guardar una sesión en la que quitaste series. Después, en **Ajustes**, abre **Papelera** y toca **Restaurar**. También puedes acceder desde **Peso** si hay registros eliminados. Al recuperar una sesión se restaura la versión completa anterior al cambio. Si ya hay otro pesaje o la sesión volvió a cambiar, se bloquea la restauración para proteger los datos posteriores. La papelera permanece en el dispositivo y en las copias de datos hasta restaurar sus registros o vaciarla. Vaciarla requiere confirmación y no borra las copias anteriores.
- En **Ajustes**, abre **Health Connect** y activa el envío de nuevos pesajes. Para recuperar los anteriores pulsa **Enviar historial de peso**, revisa los días y confirma solo si son tus registros. Al repetirlo se vuelve a escribir un registro de Gym Tracker por fecha, incluso si lo habías borrado en Health Connect. Se omiten las fechas con pesos contradictorios. **Comprobar últimos 30 días** solicita lectura de peso y compara solo los registros de esta aplicación. El resultado se muestra sin importar datos. Los problemas de Health Connect no bloquean la hoja.
- En **Ajustes**, abre **Apariencia** para usar los colores del celular o elegir entre seis acentos. Abre **Sincronización** para conectar Google. En la edición personal abre **Copias y archivos** para usar **Guardar hoja de cálculo**. El catálogo de la copia se ordena por nombre y usa los ocho grupos que reconoce el resumen semanal. El selector de Android ofrece memoria local y los proveedores instalados, incluido Drive si está disponible. La copia usa el formato de la hoja original y rellena Historial y Peso con datos confirmados y pendientes. No incluye una sesión aún abierta ni las automatizaciones exclusivas de Sheets.

[Investigación sobre el registro de series y las gráficas](docs/research-048.md)

[Decisiones de diseño, investigación y privacidad de peso](docs/design.md)

En **Ajustes** puedes elegir español o inglés, seleccionar día o mes primero y desactivar el orden alfabético. Los nombres de los días de rutina se conservan en el idioma original. Las descripciones musculares y los títulos automáticos de sesiones libres siguen el idioma de la interfaz. La pantalla de cada ejercicio permite quitarlo de la sesión sin cambiar la rutina. **Borrar todas las series** mantiene la lista y reinicia el tiempo. El botón Cancelar permite salir sin guardar.

## Compilación

Se necesita JDK 21, SDK Android 36 y Build Tools 36.0.0. Define JAVA_HOME y ANDROID_HOME. El wrapper fija la distribución de Gradle y comprueba su SHA-256.

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
.\gradlew.bat -Ppersonal=true testDebugUnitTest lintDebug assemblePersonal
```

La compilación normal lleva las dos rutinas y el catálogo sin historial. La variante personal se optimiza con R8 y se firma para instalación local con el certificado de desarrollo de esta PC. Conserva ese certificado para instalar actualizaciones. No uses esta variante para distribuirla. Los recursos privados, las APK y las claves están excluidos de Git. La copia local usa los siguientes recursos.

- `app/src/private/assets/spreadsheet.json` contiene los rangos de origen y el identificador de la hoja. Los elementos principales son plan, ex, weight, tips, a, b e id. El lector está en Training.kt.
- `app/src/private/assets/template.xlsx` es la plantilla original de siete pestañas. Excel.kt depende de su estructura fija. No sustituir por otro libro sin adaptar y probar ese lector.
- `app/src/private/tests` incluye la comprobación local con datos reales. Los tests del repositorio funcionan sin esos archivos.

## Autorizar Google

1. Crea o elige un proyecto propio en [Google Cloud](https://console.cloud.google.com/). Habilita las APIs Google Sheets y Google Drive. Configura la pantalla de consentimiento y añade la cuenta propietaria entre los usuarios de prueba si corresponde.
2. Registra un [cliente OAuth Android](https://console.cloud.google.com/auth/clients) para `pa.gimnasio` con la huella SHA-1 de la variante instalada. Consulta la huella con `.\gradlew.bat signingReport`. La app usa Google Identity Services. No guarda tokens de acceso ni requiere añadir un secreto de cliente a Git.
3. En un dispositivo con Google Play Services, abre **Sincronización** pulsando la nube, decide si deseas copias de Drive y pulsa **Conectar Google**. La copia personal ya apunta a la hoja. Una compilación vacía pide su enlace. Revisa los pendientes antes de conectar. La autorización de Sheets permite acceso a hojas de cálculo de la cuenta. La aplicación se dirige al libro elegido y valida su estructura. Drive usa exclusivamente el espacio privado de la aplicación.
4. Para validar en otro libro, usa una compilación sin datos personales, una copia compatible y una cuenta de prueba. El contrato requiere las mismas pestañas e identificadores internos, zona America/Bogota, encabezados específicos y los bloques del Motor Historial. No se envían datos inventados al libro real.

## Integridad y límites

Los cambios se confirman localmente antes del envío. WorkManager requiere conectividad para publicar. Se vuelve a intentar tras errores transitorios con demora creciente. Si quieres solicitar otra sincronización, abre la aplicación o pulsa **Sincronizar ahora**. Las faltas de permiso, conflictos, hojas llenas o plantillas alteradas mantienen la cola para revisión. No borres los datos de la app si hay pendientes.

Sheets no ejecuta [onEdit para escrituras de API](https://developers.google.com/apps-script/guides/triggers). Para cada bloque de hasta nueve ejercicios, el cliente comprueba el hueco y sus fórmulas, registra cargas, repeticiones, horas, tipo, plan y auditoría, y usa [una actualización en lote](https://developers.google.com/workspace/sheets/api/reference/rest/v4/spreadsheets/batchUpdate) con identificadores de operación y de fila. En sesiones cortas se detiene la continuación en la siguiente celda de ejercicio prevista por la plantilla. Se releen los valores escritos antes de confirmar el envío. Una sesión mayor usa varios lotes independientes con recibos reutilizables. Las escrituras manuales simultáneas entre lectura y envío aún pueden causar conflictos. Evita editar ese bloque en paralelo.

Al añadir un pesaje de una fecha anterior, la app utiliza un hueco libre y ordena solo las columnas A y B del intervalo necesario. Para corregir una sesión verifica su fecha, sus ejercicios, las posiciones de las series, las horas y los valores originales antes de escribir. Cambia únicamente las entradas afectadas y los datos de auditoría. Si las celdas ya cambiaron o hay una fórmula inesperada, conserva la corrección pendiente para revisión. El historial local, las rachas y el índice de progreso se actualizan sin esperar al envío.

Las correcciones y los borrados se reflejan en **Peso**, las medias, la gráfica y la exportación de la hoja incluso sin conexión. Si el pesaje sigue en el teléfono y aún no ha empezado a enviarse, borrarlo cancela el envío. Si ya está en la hoja, la app verifica los pesajes de esa fecha y modifica solo la columna B al corregir. Al eliminar, vacía las celdas A y B de ese registro. Conserva las fórmulas de C y D y las demás filas. Evita editar ese mismo registro en la hoja durante la sincronización.

Si la fecha tiene valores distintos, abre **Sincronización** y toca **Comparar pesajes**. **Usar datos de la hoja** sustituye en el teléfono los pesos de esa fecha, descarta los cambios pendientes de peso de ese día y reintenta los demás envíos. También puedes cancelar para revisar la hoja. Si cerraste la aplicación, pulsa **Sincronizar ahora** para consultar el conflicto de nuevo. La elección no revierte cambios ya enviados a Health Connect. Las copias anteriores de Drive y los archivos que exportaste pueden conservar los valores originales.

Si activas Drive, se crea una copia tras enviar registros, crear o renombrar rutinas o al pulsar **Crear copia en Drive**. Se conservan las dos copias más recientes de la aplicación para esa hoja. **Recuperar copia de Drive** requiere que no haya pendientes ni una sesión abierta. No modifica directamente la hoja. El original de Sheets sigue siendo la fuente al actualizar.

En **Ajustes**, abre **Copias y archivos** y usa **Exportar datos en JSON** para guardar un archivo JSON independiente con la copia local del libro, rutinas, nombres personalizados, ajustes, tiempos, registros pendientes y sesión en curso. Contiene datos personales sin cifrar. Guárdalo en un lugar privado fuera del teléfono. La exportación verifica que el archivo se pueda leer. Para actualizar una copia de Drive con el borrador o ajustes actuales, pulsa **Crear copia en Drive** y revisa la fecha de la última copia.

**Exportar base de datos (.db)** crea una base SQLite independiente y verifica su contenido tras guardarla. La tabla data contiene el libro completo (book), preferencias y registros pendientes (local), tiempos (logs), fecha de exportación (exported-at) y, cuando existe, la copia anterior (before-import). Los valores de la aplicación se guardan como texto JSON. Desde la versión 2 de la base de datos, la tabla `progress_sets` permite consultar cada serie por ejercicio, inicio de sesión, fila original y número de serie. Conserva las cargas ausentes como valores nulos, el tipo, las repeticiones y las dos marcas de tiempo. Incluye entrenamientos finalizados en cola. La app actualiza esta tabla en la misma transacción que el historial y la reconstruye al migrar una base anterior. La importación sigue aceptando las copias SQLite de la versión 1. También incluye el correo de la cuenta conectada. El archivo no está cifrado. No lo compartas ni lo subas al repositorio.

Para **Importar copia (.json o .db)** usa archivos propios de Gym Tracker. La importación SQLite recupera los datos activos. El espacio para la copia anterior se reserva para el estado del dispositivo de destino antes de restaurar. Los límites de importación son 128 MiB para SQLite y 32 MiB para JSON. Antes de importar, termina la sesión actual, sincroniza los pendientes y desconecta Google. Comprueba el resumen antes de sustituir la base local. Se conserva una copia local anterior. La restauración desde archivo no transfiere la cuenta ni los permisos. Vuelve a conectar Google y activa Health Connect si lo necesitas. La restauración no reconstruye una hoja remota borrada. Si faltan registros en la hoja, se detiene la sincronización para proteger el historial local.

El móvil no reproduce la administración de Apps Script ni todas las gráficas del libro. Usa **Abrir Gimnasio (mejorado)** para esas operaciones. Los modelos musculares son orientativos. La licencia de los trazados está incluida en los recursos de la app.

En la PC original, ejecuta `.\build.ps1 -Personal` para compilar, probar y actualizar `gym-tracker.apk`. La instalación local del SDK y JDK se encuentra junto a la carpeta de trabajo original en .android-tools. Al moverla, ajusta local.properties.
