package pa.gimnasio

import kotlinx.serialization.Serializable

// The primary group labels the exercise. More than one group can get a full set.
@Serializable data class MuscleProfile(val primary:String,val factors:Map<String,Double>) {
    fun valid()=primary.isNotBlank() && factors[primary]==1.0 && factors.all { (name,value) ->
        name.isNotBlank() && name.length<=80 && name.none(Char::isISOControl) && value>0 && value<=1
    }

    fun selectPrimary(name:String):MuscleProfile {
        val next=factors.toMutableMap()
        val previous=next.put(name,1.0)
        if(primary!=name) {
            if(previous==null) next.remove(primary) else next[primary]=previous
        }
        return MuscleProfile(name,next)
    }
}

internal val Exercise.profile get()=MuscleProfile(group,muscles)
internal fun Exercise.matchesCatalog(keys:Set<String>)=name in keys || group in keys || muscles.keys.any { it in keys }
internal fun Exercise.withProfile(profile:MuscleProfile)=copy(group=profile.primary,muscles=profile.factors)

// Saved books, older backups and Sheets can still contain the original defaults.
// Match the entire previous profile so a different assignment remains authoritative.
internal val muscleRevisions=buildMap<String,Pair<MuscleProfile,MuscleProfile>> {
    fun profile(primary:String,vararg partial:String)=
        MuscleProfile(primary,mapOf(primary to 1.0)+partial.associateWith { .5 })
    fun revise(before:MuscleProfile,after:MuscleProfile,vararg names:String) {
        for(name in names) put(name,before to after)
    }
    val pull=profile("Espalda","Bíceps")
    val row=profile("Espalda","Deltoide posterior","Trapecios","Bíceps")
    val raise=profile("Deltoide anterior","Pecho")
    val press=profile("Cuádriceps","Glúteos","Aductores")
    revise(profile("Pecho"),pull,"Jalón de pecho")
    revise(pull,row,"Jalón con mancuernas en banco inclinado")
    revise(row,profile("Espalda","Deltoide posterior","Trapecios","Bíceps","Erectores espinales"),"Barbell row")
    revise(profile("Deltoide lateral","Trapecios"),profile("Deltoide lateral","Trapecios","Bíceps"),
        "Remo vertical","Curl bar row")
    revise(pull,profile("Espalda","Deltoide posterior","Bíceps"),
        "Dominadas abiertas","Dominadas abiertas asistidas","Dominadas cerradas asistidas")
    revise(profile("Deltoide anterior"),raise,"Elevaciones frontales")
    revise(profile("Pecho"),raise,"Elevaciones frontales banco inclinado")
    revise(profile("Pecho"),profile("Pecho","Deltoide anterior"),"Pec Fly")
    revise(profile("Cuádriceps"),press,"Extensión de rodillas en prensa")
    revise(profile("Cuádriceps","Glúteos"),press,"Prensa de cuádriceps","Prensa de cuádriceps (máquina de poleas)")
}

internal fun Exercise.reviewed():Exercise {
    val (before,after)=muscleRevisions[name] ?: return this
    return if(profile==before) withProfile(after) else this
}
