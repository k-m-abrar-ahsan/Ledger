package com.smsledger.app.data.repo

import com.smsledger.app.domain.Period
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton

/** The selected reporting period, shared by every tab so switching screens keeps it. Starts at this month. */
@Singleton
class PeriodRepository @Inject constructor() {
    private val _period = MutableStateFlow<Period>(Period.Month(YearMonth.now()))
    val period: StateFlow<Period> = _period.asStateFlow()

    fun set(period: Period) {
        _period.value = period
    }
}
