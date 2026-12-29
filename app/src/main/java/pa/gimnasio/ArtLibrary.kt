package pa.gimnasio

import java.text.Normalizer
import java.util.Locale

internal const val NO_ART = "-"
private val marks=Regex("\\p{M}+")
private val separator=Regex("[^\\p{L}\\p{N}]+")
private val ignored=setOf("a","de","del","con","en","al","un","una","el","la","los","las","para","the","with","and","on")
internal fun artKey(text:String):String {
    val lower=text.trim().lowercase(Locale.ROOT)
    return separator.replace(marks.replace(Normalizer.normalize(lower,Normalizer.Form.NFD),"")," ").trim()
}

// Cross-language aliases are used for matching only, never for labelling a log.
private val synonyms=listOf(
    "plate plates disco discos", "machine maquina maquinas", "cable cables polea poleas selectorized",
    "shoulder shoulders hombro hombros", "chest pecho pectoral pectorales", "row rows remo remos",
    "press prensa", "crunch crunches abdominal abdominales abdomen abs", "bench banca banco",
    "squat squats sentadilla sentadillas", "incline inclined inclinado inclinada inclinados",
    "preacher predicador", "hammer martillo", "curl curls", "leg legs pierna piernas",
    "dumbbell dumbbells mancuerna mancuernas", "barbell barra", "lateral laterales",
    "seated sentado sentada", "lying tumbado acostado", "standing parado", "assisted asistido asistida asistidas",
    "reverse prono inverso", "deadlift muerto", "romanian rumano", "calf gemelos pantorrillas",
    "extension extensiones", "raise elevacion elevaciones", "front frontal frontales", "fly aperturas",
    "rope cuerda", "shrug shrugs encogimiento encogimientos", "loaded cargado", "without sin unloaded",
    "pulldown jalon", "dip dips fondos", "wrist muneca munecas", "grip agarre", "rear posterior posteriores"
).flatMap { line -> line.split(" ").map { it to line.substringBefore(' ') } }.toMap()

private fun words(value:String)=value.split(" ").filter { it.isNotEmpty() && it !in ignored }
    .map { synonyms[it] ?: it }.toSet()

// Movement and body part outrank hardware. A row should not suggest an
// overhead press just because both happen to take plates.
private fun relevance(term:String)=when(term) {
    "machine","plate","cable","dumbbell","barbell","smith","loaded","without","rope" -> 18
    "dos","mano","manos","hand","arm","two","one","single","grip","seated","standing" -> 6
    "shoulder","row","crunch","deadlift","squat","preacher","hammer","chest" -> 140
    else -> 90
}

internal class Drawing(val id:String,val spanish:String,val aliases:List<String>) {
    val english=id.replace('-',' ').replaceFirstChar { it.uppercaseChar() }
    val keys=(listOf(spanish,english)+aliases+aliases.mapNotNull { exerciseNames[it] }).map(::artKey).distinct()
    val terms=keys.flatMap(::words).toSet()
    fun title(ui:Ui)=if(ui.english) english else spanish
}

internal class ArtLibrary(lines:List<String>) {
    val items=lines.filter(String::isNotBlank).map { row ->
        val parts=row.split('|')
        Drawing(parts[0],parts[1],parts.drop(2))
    }
    private val byId=items.associateBy { it.id }
    private val byName=buildMap {
        for(item in items) for(key in item.keys) put(key,item)
        // Curated spreadsheet names take precedence over a generic title.
        for(item in items) for(alias in item.aliases) put(artKey(alias),item)
    }
    fun defaultFor(name:String):Drawing?=byName[artKey(name)]

    fun resolve(name:String,preferred:String?):Drawing? = when(preferred) {
        NO_ART -> null
        else -> byId[preferred] ?: defaultFor(name)
    }

    // No user text becomes a file path. Only IDs from this bundled index are rendered.
    fun rank(name:String,selected:Drawing?):List<Drawing> {
        val primary=defaultFor(name)
        val terms=words(artKey(name))
        val related=primary?.terms.orEmpty()-terms
        return items.map { candidate ->
            val overlap=terms.sumOf { if(it in candidate.terms) relevance(it) else 0 }
            val synonymsMatched=related.sumOf { if(it in candidate.terms) relevance(it) else 0 }
            val score=when {
                candidate===selected -> Int.MAX_VALUE
                candidate===primary -> Int.MAX_VALUE-1
                overlap==0 && synonymsMatched==0 -> 0
                else -> 4*overlap + synonymsMatched + overlap/candidate.terms.size
            }
            candidate to score
        }.sortedByDescending { it.second }.map { it.first }
    }

    fun search(ranked:List<Drawing>,query:String):List<Drawing> {
        val key=artKey(query)
        if(key.isBlank()) return ranked
        val parts=words(key)
        return ranked.filter { d ->
            d.keys.any { key in it } || (parts.isNotEmpty() && parts.all { word -> d.terms.any { it.startsWith(word) } })
        }
    }
}
