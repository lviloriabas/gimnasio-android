package pa.gimnasio

import androidx.compose.runtime.staticCompositionLocalOf
import java.text.Collator
import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// Aliases are search terms only. Exercise labels and sorting use the original sheet keys.
internal val exerciseNames = mapOf(
    "Abdominales en máquina" to "Machine crunch",
    "Abductores" to "Hip abduction",
    "Aductores" to "Hip adduction",
    "Barbell row" to "Barbell row",
    "Barbell shrugs" to "Barbell shrug",
    "Curl bar row" to "EZ-bar upright row",
    "Curl de bíceps" to "Biceps curl",
    "Curl de bíceps (barra recta)" to "Straight-bar curl",
    "Curl de bíceps (mancuerna individual)" to "Single-arm dumbbell curl",
    "Curl de bíceps (máquina)" to "Machine biceps curl",
    "Curl de martillo" to "Hammer curl",
    "Curl de muñecas con barra" to "Barbell wrist curl",
    "Curl de muñecas con mancuerna (agarre supino)" to "Underhand dumbbell wrist curl",
    "Dominadas abiertas" to "Wide-grip pull-up",
    "Dominadas abiertas asistidas" to "Assisted wide-grip pull-up",
    "Dominadas cerradas asistidas" to "Assisted close-grip pull-up",
    "Dumbbell shrug" to "Dumbbell shrug",
    "Elevaciones de piernas" to "Leg raise",
    "Elevaciones frontales" to "Front raise",
    "Elevaciones frontales banco inclinado" to "Incline bench front raise",
    "Elevaciones laterales" to "Lateral raise",
    "Extensión de codos agarre \"V\"" to "V-bar triceps pushdown",
    "Extensión de espalda" to "Back extension",
    "Extensión de gemelos" to "Calf extension",
    "Extensión de rodillas" to "Knee extension",
    "Extensión de rodillas en prensa" to "Leg press knee extension",
    "Extensión de tobillo en prensa inclinada" to "Incline leg press calf raise",
    "Extensión de tríceps PEDLC" to "PEDLC triceps extension",
    "Extensión de tríceps PEDLC (2 manos)" to "Two-hand PEDLC triceps extension",
    "Extensiones de rodilla en máquina" to "Machine leg extension",
    "Facepulls" to "Face pull",
    "Femorales acostado" to "Lying leg curl",
    "Flexiones de rodilla en máquina" to "Machine leg curl",
    "Fondos" to "Dip",
    "Fondos asistidos" to "Assisted dip",
    "Hack Squat" to "Hack squat",
    "Hip-thrust" to "Hip thrust",
    "Jalón con mancuernas en banco inclinado" to "Incline bench dumbbell pull",
    "Jalón de pecho" to "Chest pulldown",
    "Jalón de pecho (máquina)" to "Machine chest pulldown",
    "Lat pulldown" to "Lat pulldown",
    "Overhead press" to "Overhead press",
    "Pantorrillas (sentado)" to "Seated calf raise",
    "Pantorrillas (smith)" to "Smith machine calf raise",
    "Pec Fly" to "Pec fly",
    "Peso muerto" to "Deadlift",
    "Preacher curl (agarre prono)" to "Reverse preacher curl",
    "Preacher curl (agarre prono, sin discos)" to "Reverse preacher curl (no plates)",
    "Preacher curl (agarre supino)" to "Underhand preacher curl",
    "Prensa de cuádriceps" to "Leg press",
    "Prensa de cuádriceps (máquina de poleas)" to "Cable leg press",
    "Prensa de hombros máquina" to "Machine shoulder press",
    "Prensa de pantorrillas" to "Calf press",
    "Prensa de pecho" to "Chest press",
    "Prensa de pecho vertical" to "Vertical chest press",
    "Prensa de tríceps" to "Triceps press",
    "Press Arnold" to "Arnold press",
    "Press de banca" to "Bench press",
    "Press de banca con mancuernas" to "Dumbbell bench press",
    "Press de banca inclinado" to "Incline bench press",
    "Press de banca inclinado con mancuernas" to "Incline dumbbell bench press",
    "Press de hombro con mancuernas" to "Dumbbell shoulder press",
    "Rear delt" to "Rear delt fly",
    "Rear delt (menos peso)" to "Rear delt fly (light)",
    "Remo en máquina" to "Machine row",
    "Remo en máquina (discos, dos manos)" to "Two-arm plate-loaded row",
    "Remo vertical" to "Upright row",
    "Rompecráneos" to "Skull crusher",
    "Rompecráneos con cuerda" to "Rope skull crusher",
    "Sentadillas búlgaras" to "Bulgarian split squat",
    "Squat" to "Squat",
    "Squat (smith)" to "Smith machine squat",
    "Triceps pushdown" to "Triceps pushdown",
    "Press de hombro en máquina (discos)" to "Plate-loaded shoulder press"
)
private val spanishNames = mapOf(
    "Barbell row" to "Remo con barra",
    "Barbell shrugs" to "Encogimiento de hombros con barra",
    "Curl bar row" to "Remo con barra Z",
    "Dumbbell shrug" to "Encogimiento de hombros con mancuernas",
    "Facepulls" to "Jalón a la cara",
    "Hack Squat" to "Sentadilla hack",
    "Hip-thrust" to "Empuje de cadera",
    "Lat pulldown" to "Jalón al pecho en polea",
    "Overhead press" to "Press sobre la cabeza",
    "Pec Fly" to "Aperturas de pecho",
    "Preacher curl (agarre prono)" to "Curl en banco predicador (agarre prono)",
    "Preacher curl (agarre prono, sin discos)" to "Curl en banco predicador (prono, sin discos)",
    "Preacher curl (agarre supino)" to "Curl en banco predicador (agarre supino)",
    "Rear delt" to "Aperturas posteriores",
    "Rear delt (menos peso)" to "Aperturas posteriores (menos peso)",
    "Squat" to "Sentadilla",
    "Squat (smith)" to "Sentadilla en Smith",
    "Triceps pushdown" to "Extensión de tríceps en polea"
)
private val anatomyAndPlans = mapOf(
    "Pecho" to "Chest",
    "Espalda" to "Back",
    "Deltoide anterior" to "Front delts",
    "Deltoide lateral" to "Side delts",
    "Deltoide posterior" to "Rear delts",
    "Trapecios" to "Traps",
    "Bíceps" to "Biceps",
    "Tríceps" to "Triceps",
    "Antebrazos" to "Forearms",
    "Cuádriceps" to "Quads",
    "Femorales" to "Hamstrings",
    "Glúteos" to "Glutes",
    "Aductores" to "Adductors",
    "Pantorrillas" to "Calves",
    "Abdomen" to "Abs",
    "Erectores espinales" to "Spinal erectors",
    "Torso/Pierna" to "Upper/Lower",
    "Normal" to "Standard",
    "Pecho y tríceps" to "Chest and triceps",
    "Espalda y bíceps" to "Back and biceps",
    "Hombros" to "Shoulders",
    "Cuádriceps y femoral" to "Quads and hamstrings",
    "Glúteo" to "Glutes",
    "Torso A" to "Upper A",
    "Torso B" to "Upper B",
    "Pierna A" to "Lower A",
    "Pierna B" to "Lower B",
    "Pecho y espalda" to "Chest and back",
    "Espalda y hombros" to "Back and shoulders",
    "Glúteo y femoral" to "Glutes and hamstrings"
)

val LocalUi = staticCompositionLocalOf { Ui() }
private val accentsForSearch=Regex("\\p{M}+")
private fun searchKey(s:String)=Normalizer.normalize(s,Normalizer.Form.NFD).replace(accentsForSearch,"").lowercase().replace('-',' ')
internal class ExerciseSearch(names:Collection<String>,art:ArtLibrary?=null) {
    // Fold each distinct exercise and alias once, even with years of repeated entries.
    private val labels=names.distinct().associateWith { key ->
        listOfNotNull(key,exerciseNames[key],spanishNames[key],anatomyAndPlans[key]).map(::searchKey) +
            art?.defaultFor(key)?.keys.orEmpty()
    }
    fun matches(query:String):Set<String> {
        val q=searchKey(query.trim())
        return labels.filterValues { group -> group.any { q in it } }.keys
    }
}

data class Ui(val english:Boolean=false, val monthFirst:Boolean=false) {
    operator fun invoke(es:String,en:String) = if(english) en else es
    private val formatter = DateTimeFormatter.ofPattern(if(monthFirst) "MM/dd/yyyy" else "dd/MM/yyyy",Locale.ROOT)
    fun date(d:LocalDate) = formatter.format(d)
    fun kg(value:Double) = value.kgText().let { if(english) it.replace(',','.') else it }
    fun sets(n:Int) = if(english) if(n==1) "1 set" else "$n sets" else seriesLabel(n)
    fun exercises(n:Int) = if(n==1) this("1 ejercicio","1 exercise") else this("$n ejercicios","$n exercises")
    fun name(key:String) = if(english) anatomyAndPlans[key] ?: key else key
    fun load(s:Lift)=if(s.missingKg) this("Sin carga","Unweighted") else kg(s.kg)+" kg"
    fun reps(s:Lift)=s.reps.fmt().let { if(english) it else it.replace('.',',') }+
        if(s.reps==1.0) " rep" else " reps"
    fun matches(key:String,query:String):Boolean {
        if(query.isBlank()) return true
        val q=searchKey(query.trim())
        return listOfNotNull(key,exerciseNames[key],spanishNames[key],anatomyAndPlans[key]).any { searchKey(it).contains(q) }
    }
    fun <T> ordered(items:List<T>,alpha:Boolean,key:(T)->String):List<T> {
        if(!alpha) return items
        val collator=Collator.getInstance(Locale.forLanguageTag(this("es","en"))).apply { strength=Collator.PRIMARY }
        return items.sortedWith { a,b -> collator.compare(key(a),key(b)) }
    }
    fun hint(value:String):String {
        if(!english) return value
        return suggestions.entries.fold(value) { text,(es,en) -> text.replace(es,en) }
            .replace(Regex("(\\d),(\\d)"),"$1.$2")
    }
}
private val suggestions=mapOf(
    "Retoma la última carga y confirma tus series" to "Resume the previous load and confirm your sets",
    "Repite" to "Repeat", "y confirma las series en otra sesión" to "and confirm the sets in another workout",
    "llega a" to "aim for", "Mantén las cargas. Completa las series de trabajo con" to "Keep the same weights. Complete your working sets at",
    "antes de subir" to "before increasing", "Sube a" to "Increase to", "estimado, ajusta al equipo" to "estimate, adjust for your equipment",
    "Estancado: baja a" to "Plateau. Reduce to", "Límite:" to "Limit", "Rango completado." to "Target range reached.",
    "Usa otra máquina con más carga o crunch en polea. Regístralo como otro ejercicio y calibra la carga con 1-3 RIR." to
        "Use a heavier machine or cable crunch. Log a separate exercise and adjust the load for 1-3 reps in reserve.",
    "Usa otro equipo o una variante del mismo movimiento que permita progresar en tu rango con 1-3 RIR. Registra la variante como otro ejercicio y calibra su carga." to
        "Use another machine or variation that allows progression with 1-3 reps in reserve. Log it separately and adjust the load."
)

fun Ui.status(message:String):String {
    if(!english) return message
    return messages[message] ?: messages.entries.fold(message) { text,(es,en) -> text.replace(es,en) }
}
private val messages=mapOf(
    "Faltan registros en Sheets. Se conservó la copia local. Revisa la hoja." to "Sheets is missing entries. Your local copy was kept. Check the spreadsheet.",
    "Hoja de cálculo guardada con historial y pesajes." to "Spreadsheet saved with history and weigh-ins.",
    "No se pudo guardar la hoja de cálculo. Revisa el espacio y el destino." to "Could not save the spreadsheet. Check storage and destination.",
    "No se pudo autorizar. Comprueba Google Play, la conexión y el cliente OAuth de Android." to "Authorization failed. Check Google Play, your connection and Android OAuth.",
    "Instala un navegador para abrir la hoja." to "Install a browser to open the spreadsheet.",
    "Se necesita Google Play Services para conectar. Puedes seguir entrenando sin conexión." to "Connecting requires Google Play Services. You can keep training offline.",
    "Esperando conexión" to "Waiting for connection",
    "Sincronizando con Google" to "Syncing with Google",
    "Vuelve a autorizar la cuenta en Ajustes." to "Reconnect your account in Settings.",
    "Termina los registros locales antes de restaurar." to "Finish local entries before restoring.",
    "Copia restaurada. Revisa y sincroniza." to "Backup restored. Review and sync.",
    "No se pudo verificar el envío. Se reintentará." to "Could not verify upload. Will retry.",
    "Sheets actualizado. Copia pendiente." to "Sheets updated. Backup pending.",
    "No se completó la sincronización. Revisa la cuenta y el formato de la hoja." to "Sync incomplete. Check your account and spreadsheet format.",
    "La estructura de la hoja cambió. Revisa el archivo antes de sincronizar." to "Spreadsheet layout changed. Review the file before syncing.",
    "Ya hay un pesaje para esa fecha en Sheets. Revisa el registro." to "Sheets already has a weight for that date. Review it.",
    "Hay pesajes posteriores o incompletos en Sheets." to "Sheets contains later or incomplete weigh-ins.",
    "La pestaña Peso está llena." to "The weight tab is full.",
    "Comprueba si hay una sesión abierta o posterior en Historial." to "Check for an open or later workout in History.",
    "No hay un bloque libre de nueve filas en Historial." to "No nine-row block available in History.",
    "El bloque de Historial contiene datos o fórmulas distintas. No se escribió la sesión." to "History contains unexpected data or formulas. Workout not uploaded.",
    "La hoja no corresponde a Gimnasio (mejorado)." to "This spreadsheet does not match Gimnasio (mejorado).",
    "Hay ejercicios que ya no existen en Sheets." to "Some exercises no longer exist in Sheets.",
    "Ya hay ejercicios de esta sesión en Sheets. Revisa la posible duplicación." to "This workout overlaps existing exercises in Sheets. Check for duplicates.",
    "El envío necesita revisión. Se conservaron los datos locales sin repetirlo." to "Check the upload. Local data was preserved without sending it twice.",
    "No hay copias para esta hoja." to "No backups for this spreadsheet.",
    "Sheets actualizado. Drive" to "Sheets updated. Drive",
    "sin acceso" to "access denied",
    "Revisa permisos, APIs y cuenta." to "Check permissions, APIs and account.",
    "no disponible. Se reintentará." to "unavailable. Will retry.",
    "rechazó la operación" to "rejected the request",
    "Revisa el archivo." to "Check the file."
)
