# Progreso y consejos locales en Gym Tracker

## De dónde salen las cifras

El informe usa el historial visible del teléfono. Incluye sesiones finalizadas, ejercicios propios y correcciones pendientes. Descarta los borradores. Guarda la prescripción por sesión en el registro local y recupera del plan capturado en BA la fecha, el ejercicio, la rutina, el día y los objetivos de series. Se conserva el contrato de escritura de Sheets. Las copias anteriores se leen sin migración obligatoria.

La rutina seleccionada para entrenar va primero. El resto se ordena por uso reciente. Un título antiguo solo identifica un día si la coincidencia es única. Si faltan las metas históricas, se puede comparar el trabajo observado pero se evita sugerir aumentos de carga. Las sesiones sin rutina identificada permanecen disponibles en Historial, Ejercicio y Semana.

Las barras cuentan las series marcadas como trabajo. Se muestran primero los intervalos recientes y hasta seis semanas por página, con la misma escala en todo el período. Las fechas se calculan hasta el final de la última semana con registros del filtro o hasta hoy si sigue en curso. El intervalo de un mes termina ese día y comienza el día siguiente a la misma fecha del mes anterior, ajustada al fin de mes cuando haga falta. La primera barra excluye los días anteriores al corte y muestra las fechas incluidas. La opción de una semana muestra la última semana de entrenamiento.

El inicio de la semana se guarda en Ajustes. Por defecto es lunes. Si se cambia a domingo, se reorganizan las sesiones, las rachas semanales y los calendarios. Se mantienen las fechas originales y las medias móviles de siete días de peso corporal.

Cero significa que faltan series de trabajo identificadas en esa semana. En los registros antiguos, la vista general de Semana y las gráficas individuales siguen incluyendo las series sin etiqueta que no se marcaron como calentamiento. Por eso sus totales pueden diferir.

En **Progreso**, toca una barra de **Rutina** para ver el [trabajo por músculo](capturas/progreso.png) en orden alfabético. Las series directas cuentan completas. Las indirectas suman la fracción asignada en el catálogo. Una serie puede trabajar varios músculos y solo se cuenta una vez en el total de la rutina.

## Qué compara el teléfono

Para cada día se contrastan las dos últimas sesiones del mismo plan. Se exige una única fila por ejercicio, igual meta conocida o ambas desconocidas, las mismas posiciones de trabajo en orden y las mismas cargas. Se excluyen calentamientos, datos incompletos y tipos desconocidos de la comparación. La variación es la diferencia de repeticiones totales. Un cambio de carga queda sin diferencia de repeticiones comparable. El informe por ejercicio permite analizarlo por separado. Las curvas de peso corporal y ejercicio se espacian por días transcurridos hasta el último dato válido. Los registros del mismo día comparten posición horizontal y pueden recorrerse de uno en uno. El selector de período afecta a la gráfica y a sus extremos. El récord sigue consultando todo el historial.

Las gráficas siguen el acento del tema. El verde y el rojo indican cambios de rendimiento en sentidos opuestos, con dirección invertida para la asistencia. El peso corporal permanece neutral. Los textos y signos conservan el significado de cada cifra.

La tendencia compara el promedio de los primeros días con el de los últimos dentro del período visible. Se necesitan cuatro fechas distintas como mínimo. Se promedian primero las mediciones de un mismo día. Si hay un número impar de fechas, se deja fuera la central. Cuando el promedio inicial es cero, se omite el porcentaje.

## Cómo se decide la siguiente carga

En **Entrenar**, abre un ejercicio y pulsa **Progresión**. Si ya hay una propuesta, toca el peso sugerido para ver el cálculo. Puedes elegir el modo manual o pedir que se cumpla el objetivo durante una, dos o tres sesiones consecutivas. La regla y el incremento se guardan por ejercicio para todas las rutinas. El valor predeterminado es de dos sesiones con el incremento del ejercicio.

La propuesta exige completar todas las series previstas con el mismo peso y alcanzar en cada una el extremo superior del rango de repeticiones. Se compara el mismo día de la misma rutina en fechas distintas. Pueden pasar hasta 28 días desde la última sesión y entre las sesiones que cuentan. En entrenamiento libre solo se usan registros identificados como libres. Las cargas anteriores pueden servir de referencia aunque falten datos para recomendar un cambio.

El incremento se suma al peso o se resta a la asistencia, respetando los límites del equipo. **Cómo se calcula** muestra las sesiones que cuentan. Puedes ajustar la propuesta antes de guardar una serie.

En **Progreso**, el informe de rutina muestra como máximo un consejo. Puede sugerir una repetición más cuando todas las series mejoran y el aumento total es de al menos dos repeticiones. Toca el consejo para ver el motivo y pulsa **Ver series** para consultar el objetivo y las [repeticiones por sesión](capturas/consejo.png). El desglose conserva los números de serie del historial y excluye los calentamientos.

## Objetivos y récords

Durante la sesión, abre **Detalles del ejercicio** y pulsa **Fijar objetivo**. Puedes fijar una meta por sesión de carga, repeticiones totales, volumen o 1RM estimado. En los ejercicios asistidos se usan las repeticiones y la menor asistencia. Los objetivos se conservan para sesiones futuras y se comparan con las series de trabajo de la sesión en curso.

El aviso de récord compara cada medida con su mejor resultado anterior en todo el historial. Los calentamientos, los empates y la primera marca de cada medida quedan fuera. Si corriges una serie, el aviso se recalcula. Al finalizar puedes revisar todas las marcas superadas antes de guardar.

## Repetir y organizar una sesión

En **Historial**, abre la sesión y pulsa **Repetir entrenamiento**. Se recuperan los ejercicios y las series de trabajo en el orden registrado. Cada serie empieza sin marcar y toma como referencia la correspondiente del entrenamiento elegido. Si falta el peso o supera el límite del equipo, el campo queda vacío. Para repetir otra sesión, antes hay que cerrar la que esté en curso.

En **Entrenar**, usa **Reordenar ejercicios** y arrastra una fila o usa sus botones. Antes de empezar, el orden se guarda para ese día de rutina y se puede restablecer. Durante la sesión, solo afecta a esa sesión.

En **Ajustes**, activa **Mostrar descanso**. Al guardar una serie comienza la cuenta del ejercicio. Toca el tiempo para sumar o restar 15 segundos o saltarte el descanso. El aviso y la vibración son opcionales. Android puede retrasar la notificación con la pantalla apagada si no permite alarmas exactas.

## Evidencia y límites

Revisión del 31 de diciembre de 2026. Los enlaces de PubMed se abren solo a petición del usuario. El análisis no llama a servicios remotos. La síntesis y los criterios se actualizan con versiones de la aplicación.

- La [posición del ACSM de 2026](https://pubmed.ncbi.nlm.nih.gov/41843416/) respalda el entrenamiento progresivo y la individualización. Las series anotadas por sí solas no miden el aumento de masa muscular.
- El [ensayo de Plotkin y colaboradores](https://pubmed.ncbi.nlm.nih.gov/36199287/) evaluó progresar en repeticiones o en carga durante ocho semanas de entrenamiento de tren inferior. Ambas opciones fueron viables en ese contexto.
- El [metaanálisis de Pelland y colaboradores](https://pubmed.ncbi.nlm.nih.gov/41343037/) estudió volumen semanal y trabajo directo e indirecto. La [revisión sobre volumen por sesión](https://pubmed.ncbi.nlm.nih.gov/43155272/) advierte que los coeficientes no son mediciones individuales.

La ventana de 28 días, las dos confirmaciones predeterminadas, el salto del equipo y el límite de un consejo son decisiones prácticas. La app no conoce la técnica, el esfuerzo percibido, las lesiones ni el descanso real. Evita diagnosticar fatiga o inferir estancamiento a partir de dos sesiones.

## Coste y comprobaciones

Se agrupa una vez el historial en segundo plano al entrar en la vista o cambiar sus datos. El filtro reutiliza las sesiones agrupadas. La selección de un intervalo semanal abre su desglose. Los filtros de fechas de las curvas reutilizan los datos ya cargados. Se aprovecha el almacenamiento local existente y el índice SQLite por ejercicio, sin otra tabla de series ni servicio en segundo plano.

Las pruebas de RoutineProgressTest, HistorySetTest, SessionToolsTest y CoachingTest cubren planes ambiguos, fechas, metas originales, ejercicios asistidos, límites, semanas vacías, cargas ausentes, series sin tipo, correcciones, copias antiguas y aportes musculares.
