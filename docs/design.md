# Registro de entrenamiento en Android

## Decisión de diseño

La pregunta que resuelve la pantalla es «¿Con qué carga y cuántas repeticiones terminaste esta serie?». Para evitar lecturas repetitivas se muestra el ejercicio, la serie actual, el rango objetivo y los números en kilogramos y repeticiones. La referencia anterior se distingue de los valores editables. Nada cuenta como completado hasta tocar **Guardar serie**.

Esta comparación cualitativa de aplicaciones populares usa documentación y capturas de sus autores. No establece un orden de ventas, una clasificación por descargas ni una ventaja medida con usuarios.

| Referencia | Observación | Decisión para Gym Tracker |
| --- | --- | --- |
| [Hevy](https://www.hevyapp.com/features/track-exercises/) | Permite ver lo realizado en la sesión anterior por serie. | Comparar la serie actual con la del mismo índice. |
| [FitNotes](https://www.fitnotesapp.com/workout_tracking/) | Precarga valores y ofrece teclado y ajustes por pasos. | Reutilizar la carga, reemplazar al teclear y ajustar por el salto del equipo. |
| [Strong](https://help.strongapp.io/article/231-rest-timer) | Inicia el descanso al completar una serie. | Cuenta atrás basada en la hora de la serie, desactivable desde Ajustes. |
| [Boostcamp](https://www.boostcamp.app/) | Muestra desempeño anterior, objetivo y descanso durante el registro. | Mantener estos datos junto al teclado y dejar el detalle en el botón de información. |
| [Buckwheat](https://github.com/danilkinkin/buckwheat/tree/master/screenshots/en) | Combina cifras grandes, teclado redondeado y controles secundarios compactos. | Hacer que se pueda registrar sin abrir el teclado del sistema. |

### Interacción

1. Tocar el ejercicio muestra su detalle antes de empezar o el registro durante la sesión.
2. Si los datos coinciden, basta tocar **Guardar serie**. La primera cifra escrita reemplaza la sugerencia. Tocar el otro dato cambia el foco. El indicador de foco combina subrayado y color.
3. Los botones de suma y resta usan el salto del ejercicio para kg y una unidad para repeticiones. El separador decimal se reserva para kg. En ejercicios asistidos la carga se identifica como asistencia.
4. Tocar una serie previa permite corregirla conservando la hora. El cronómetro de sesión permanece activo si se deshabilita el descanso.
5. Finalizar confirma las series reales. El entrenamiento incompleto se conserva al salir. El pie de sesión permite volver al listado y terminar sin pasar por todos los ejercicios.

La aplicación emplea [Material 3 y criterios de Material 3 Expressive](https://developer.android.com/develop/ui/compose/designsystems/material3), con colores dinámicos opcionales, superficies tonales, jerarquía tipográfica, formas que responden al toque y transiciones. La referencia de tamaño táctil es [48 dp de Android](https://developer.android.com/guide/topics/ui/accessibility/apps). El dibujo usa 159 trazados vectoriales adaptados de [react-native-body-highlighter](https://github.com/HichamELBSI/react-native-body-highlighter), con licencia MIT incluida. Los deltoides laterales se aproximan con ambas vistas del hombro. La participación muscular se basa en la pestaña Ejercicios. Es una representación orientativa.

## Peso corporal y Health Connect

Se usa [Health Connect para Android](https://developer.android.com/health-and-fitness/health-connect/get-started), integrado en Android 14 y posteriores. En Android 9 a 13 se requiere un proveedor compatible instalado. Depende de la disponibilidad en el dispositivo. La [versión estable del cliente](https://developer.android.com/jetpack/androidx/releases/health-connect) empleada es 1.1.0.

La opción comienza apagada. Solo solicita WRITE_WEIGHT para los nuevos pesajes introducidos a mano. Se envía un [WeightRecord](https://developer.android.com/reference/kotlin/androidx/health/connect/client/records/WeightRecord) con masa, instante y zona. Se usa [identificador de cliente y versión](https://developer.android.com/health-and-fitness/health-connect/write-data) para que un reintento de la misma medición no genere otra. Este mecanismo no deduplica mediciones procedentes de otras aplicaciones. No se importan registros de básculas, no se leen datos de Health Connect ni se vuelca allí la historia de Sheets.

La cola sanitaria se gestiona aparte. Una denegación, una revocación o un proveedor no disponible no bloquean SQLite, la exportación de la hoja ni Sheets. Desactivar la opción cancela sus pendientes locales. Los datos ya enviados se gestionan en Health Connect. Una distribución pública en Play requeriría las declaraciones de uso de datos de salud y la política de privacidad correspondiente.

## Reglas para extender la interfaz

- La pantalla Entrenar muestra el día y la lista sin números de orden. Las series previstas y el rango de repeticiones tienen líneas y unidades independientes. El usuario decide por dónde empezar.
- Elegir un ejercicio o una rutina abre un panel desde abajo. El catálogo comparte búsqueda y altura entre Entrenar y Progreso. Los detalles se pliegan para dejar visible el teclado. La acción de guardar permanece junto al pulgar.
- El peso reserva una posición decimal incluso para enteros. La edición acepta una cifra decimal y usa coma en pantalla. Los campos se mantienen alineados. Los cálculos y la hoja de cálculo conservan los valores históricos sin redondearlos.
- El interruptor Mostrar descanso inicia apagado. Oculta la duración sugerida y el contador durante el registro. No afecta al tiempo total ni a las horas de las series.
- El icono muestra una barra diagonal blanca con discos exteriores en gris claro sobre fondo negro. El espacio entre discos conserva la silueta al reducir el tamaño. La misma silueta funciona en el [icono adaptativo y en el modo temático de Android](https://developer.android.com/develop/ui/views/launch/icon_design_adaptive).

## Registro, revisión y navegación

El objetivo durante la sesión es registrar una serie con una mano. Al volver a la app se puede continuar donde se dejó. Las consultas posteriores se distribuyen por pregunta.

| Página | Pregunta | Acción principal |
| --- | --- | --- |
| Entrenar | ¿Qué entreno ahora? | Tocar el título para elegir por nombre, abrir cualquier ejercicio y guardar una serie. |
| Historial | ¿Qué hice en esa sesión? | Buscar por ejercicio o abrir la sesión bajo su fecha. Ver de una vez las series, las horas y los intervalos disponibles. |
| Progreso | ¿Cómo cambia mi rendimiento? | Consultar la tendencia de un ejercicio, el volumen semanal o la participación muscular. |
| Peso | ¿Cómo cambia mi peso corporal? | Registrar el pesaje y comparar medias de siete días. |
| Ajustes | ¿Dónde están mis datos? | Revisar pendientes, sincronizar, exportar o recuperar. También reúne idioma, fechas, orden y preferencias. |

[FitNotes](https://www.fitnotesapp.com/calendar/) ofrece resúmenes recientes, filtros y detalle por sesión. [Hevy](https://help.hevyapp.com/hc/en-us/articles/45794539069591-How-to-Use-the-Workout-Calendar-in-Hevy) permite entrar desde la fecha al entrenamiento. Aquí la lista abre la sesión más reciente, conserva las demás compactas y comparte un solo encabezado numérico cuando hay dos sesiones en una fecha. Cada ejercicio muestra todas sus series en orden al abrir la sesión. La búsqueda filtra ejercicios sin recalcular los totales de la sesión.

Los ejercicios mantienen su nombre original en ambos idiomas. Los grupos musculares y los controles se traducen. La clave original sigue identificando cada movimiento, incluso en búsquedas, recomendaciones, copias y envíos. Al desactivar el orden alfabético se conserva el orden de origen. Las fechas y series siempre conservan su secuencia temporal. Cambiar el formato numérico de fecha no cambia la zona horaria de la hoja.

## Criterios para las pantallas

La [investigación de Google sobre Material 3 Expressive](https://design.google/library/expressive-material-design-google-research) estudia cómo el contraste, la posición y la forma ayudan a encontrar una acción. En un registro repetitivo, el botón de guardar ocupa el extremo inferior derecho del teclado. El dato activo cambia de superficie y se subraya. Las acciones de corregir y eliminar aparecen al seleccionar una serie guardada.

| Referencia | Qué resulta útil | Aplicación |
| --- | --- | --- |
| [Buckwheat](https://github.com/danilkinkin/buckwheat) | El importe y las teclas dominan la pantalla de registro. | El peso y las repeticiones se editan en el mismo panel inferior. Los detalles técnicos del movimiento quedan en información. |
| [Loop](https://github.com/iSoron/uhabits) | La frecuencia se interpreta junto al calendario de visitas. | La cabecera muestra la semana y la meta. Se puede marcar una visita sin inventar series. La búsqueda conserva la racha completa. |
| [Hevy](https://www.hevyapp.com/features/gym-performance/) | Distingue el peso levantado, el máximo estimado y el volumen. | Una única curva cambia de métrica. Encima están la última sesión, la anterior y el récord. Debajo se pueden revisar todas las series. |
| [Navegación de Android](https://developer.android.com/develop/ui/compose/components/navigation-bar) | Los destinos principales conservan posición y etiqueta. | La barra estándar contiene Entrenar, Historial, Progreso y Peso. Los ajustes se abren con el engranaje. La nube lleva al estado de sincronización en un toque. |

La [tipografía de Material 3 en Compose](https://developer.android.com/develop/ui/compose/designsystems/material3) determina tamaños, interlineado y espaciado. Se usa la familia sans serif del sistema. Las cifras tabulares evitan que el cronómetro desplace los controles al cambiar de segundo. Los acentos se aplican sobre superficies tonales opacas. La navegación respeta el área reservada por Android. Las opciones se adaptan a la letra grande y mantienen un [área táctil de al menos 48 dp](https://developer.android.com/develop/ui/compose/accessibility/api-defaults).

## Cómo leer Progreso

- **Ejercicio** recuerda el último movimiento que elegiste. Compara la serie de trabajo con más peso de cada sesión. En caso de empate se prefieren más repeticiones. Si el récord coincide con la última sesión o la anterior, se identifica en esa fila. En un ejercicio asistido se toma la menor ayuda. Cuando no hay cargas anotadas, se compara el mayor número de repeticiones en una serie.
- **Evolución** representa hasta veinte sesiones con datos para la métrica elegida. Cada punto corresponde a una sesión, con el mismo espacio entre puntos aunque hayan pasado varios días. Al tocar uno se muestra su valor y fecha. Si hay dos sesiones en la misma fecha, también se identifica la hora. La lista inferior y el récord utilizan todo el historial.
- **Volumen** suma el producto del peso por las repeticiones de cada serie de trabajo. La curva por ejercicio omite sesiones con cargas incompletas. El **1RM estimado** usa la mayor estimación de Epley, calculada como peso por el factor (1 + repeticiones / 30). Ambas métricas se ocultan para movimientos asistidos.
- **Semana** muestra los días con registros y las series de trabajo. El volumen semanal suma solo series con peso conocido y sin asistencia. La fecha de cada sesión toma la zona horaria de la hoja. Una asistencia manual suma a la racha pero deja estas métricas intactas.
- **Músculos** conserva la semana seleccionada y estima series equivalentes con la contribución de cada grupo que figura en el catálogo. El grupo más trabajado de esa semana fija la longitud de referencia para las barras.
- **Peso** compara la media de los pesajes disponibles en los siete días que terminan en la última medición con los siete anteriores. Se omiten los días sin mediciones.

## Qué se mide

- El avance suma las series hechas hasta el objetivo de cada ejercicio, dividido por la suma de objetivos actuales. Añadir o quitar un ejercicio cambia el denominador. Las series extra cuentan para el volumen.
- El tiempo final va desde la apertura del primer registro conservado hasta la confirmación de la última serie. Abrir el entrenamiento sin levantar peso no añade tiempo. La corrección de carga o repeticiones mantiene las marcas originales.
- El cambio de ejercicio se estima desde la confirmación anterior hasta que se abre el registro siguiente. Si solo hay horas de guardado, se indica el intervalo entre registros. Un intervalo incluye cualquier pausa o actividad en ese lapso. No identifica descanso fisiológico ni duración exacta de la repetición.
- Los eventos se ordenan por hora, incluso si dos ejercicios se alternan. Se guardan con la cola en una sola transacción SQLite y se incluyen en la copia de Drive. La hoja conserva sus columnas actuales. Las marcas locales se recuperan por inicio de sesión, ejercicio, posición de serie y hora de confirmación.
- Para crear ejercicios en una versión futura, el catálogo podrá abrir una ficha inferior con nombre original, grupo principal obligatorio, grupos secundarios y contribuciones, equipo, rango de repeticiones, incremento, límite de carga, máximo de series y descanso opcional. El alta deberá detectar alias duplicados, asignar un identificador local estable y confirmar la fila de catálogo antes de enviar entrenamientos que la usen. Así se evita que una fórmula de la hoja reciba un nombre desconocido.

## Rachas de asistencia

La [frecuencia flexible de Loop](https://github.com/iSoron/uhabits/discussions/689) permite elegir cuántas veces se repite un hábito en un intervalo sin obligar a fijar los días. En Gym Tracker la única preferencia es la frecuencia. Las sesiones guardadas cuentan automáticamente. También se puede añadir o quitar una visita manual en una fecha sin registros.

- Las frecuencias de uno a seis días cuentan semanas consecutivas de lunes a domingo. El objetivo inicial es cuatro. Al alcanzarlo se suma la semana de inmediato. Una semana abierta conserva la racha anterior hasta el lunes siguiente.
- **Todos los días** mide días consecutivos. La racha de ayer sigue vigente mientras quede tiempo para entrenar hoy.
- La fecha de inicio de la sesión se calcula en la misma zona que la hoja. Varias sesiones en esa fecha suman una visita. Los pesajes, los borradores y las fechas futuras quedan fuera.
- El cálculo usa el historial completo, incluidos entrenamientos finalizados sin conexión. Buscar o filtrar no cambia las cifras. Al cambiar la frecuencia se vuelve a evaluar el historial con la nueva meta.
- La semana visible abre fechas con actividad. El calendario mensual permite cambiar de mes con gestos o botones y muestra las tres mejores rachas. Cada rango empieza y termina en una visita registrada. En empates se muestra primero la racha más reciente.
- La meta se guarda en SQLite y viaja en la siguiente copia privada de Drive. Al recuperar una copia anterior sin ese dato se mantiene la preferencia del dispositivo. La hoja conserva su estructura.
