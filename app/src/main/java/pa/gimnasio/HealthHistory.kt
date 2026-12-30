package pa.gimnasio

internal data class HealthCheck(val total:Int,val matched:Int,val expected:Int)

internal fun State.healthCheck(received:List<Weight>,at:Long):HealthCheck {
    val recent=healthHistory(at).records.filter { it.at>=at-30L*86400000 }
    val byDay=received.groupBy { date(it.at) }
    val matches=recent.count { w ->
        byDay[date(w.at)].orEmpty().any { kotlin.math.abs(w.kg-it.kg)<0.0005 }
    }
    return HealthCheck(received.size,matches,recent.size)
}

internal data class HealthHistory(val records:List<Weight>,val omitted:Int)

// One stable client ID per local day. Conflicting weights need a user's correction first.
internal fun State.healthHistory(at:Long=now()):HealthHistory {
    val eligible=weights.groupBy { date(it.at) }.mapNotNull { (day,rows) ->
        val kg=rows.first().kg
        if(day.toEpochDay() in local.healthDeletes || rows.any { it.kg!=kg || it.at !in 1..at || it.kg !in 1.0..600.0 }) null
        else rows.last()
    }
    return HealthHistory(eligible.sortedByDescending { it.at },weights.size-eligible.size)
}

internal fun State.queueHistory(preview:HealthHistory):State {
    if(!local.health || preview!=healthHistory()) return this
    val queue=(local.healthQueue+preview.records).distinctBy { date(it.at) }
    return copy(local=local.copy(healthQueue=queue,healthIssue=""))
}

internal fun State.confirmHealth(sent:List<Weight>,at:Long):State {
    val owned=sent.associateBy { date(it.at).toEpochDay() }
    val removed=owned.keys-weights.map { date(it.at).toEpochDay() }.toSet()
    // A newer edit queued during an insert still needs its own write.
    return copy(local=local.copy(healthQueue=local.healthQueue-sent.toSet(),
        healthOwned=local.healthOwned+owned,healthSent=at,
        healthDeletes=if(local.health) local.healthDeletes+removed else local.healthDeletes))
}
