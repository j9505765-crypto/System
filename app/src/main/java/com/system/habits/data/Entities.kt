package com.system.habits.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class ScheduleType { DAILY, WEEKDAYS, WEEKLY, CUSTOM, MONTHLY }

enum class TrackType { YES_NO, COUNT, MEASURE, QUIT }

enum class CountMeasureRule { TARGET_ONLY, PROPORTIONAL, TARGET_PLUS_PENALTY }

enum class HabitType { GOOD, BAD }

enum class PenaltyFrequency { PER_OCCURRENCE, PER_DAY, CUSTOM }

enum class TransactionType {
    GOOD_COMPLETION_REWARD,
    GOOD_MISSED_PENALTY,
    BAD_AVOIDANCE_REWARD,
    BAD_OCCURRENCE_PENALTY,
    AUTO_NEGATIVE_CHARGE,
    DISCIPLINE_PENALTY,
    MANUAL_CORRECTION
}

@Entity(tableName = "habits")
data class HabitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val icon: String = "✓",
    val color: Int,
    val scheduleType: String = ScheduleType.DAILY.name,
    val weekdaysMask: Int = 0,
    val weeklyTarget: Int = 1,
    val customIntervalDays: Int = 1,
    val reminderEnabled: Boolean = false,
    val reminderMinutes: Int = 450,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val habitType: String = HabitType.GOOD.name,
    val rewardPoints: Long = 0,
    val missedPenalty: Long = 0,
    val avoidanceReward: Long = 0,
    val occurrencePenalty: Long = 0,
    val penaltyFrequency: String = PenaltyFrequency.PER_OCCURRENCE.name,
    val customPenaltyEvery: Long = 1,
    val scoringStartEpochDay: Long = 0,
    // V3 fields (defaults preserve V1/V2 semantics on migration)
    val trackType: String = TrackType.YES_NO.name,
    val targetValue: Double = 1.0,
    val unit: String = "",
    val countRule: String = CountMeasureRule.TARGET_ONLY.name,
    val categoryId: Long = 0,
    val archived: Boolean = false,
    val paused: Boolean = false,
    val startEpochDay: Long = 0,
    val endEpochDay: Long = 0,
    val monthlyDay: Int = 1,
    /** Optional planned duration for one scheduled occurrence; null means not tracked. */
    val plannedMinutes: Int? = null
) {
    fun schedule(): ScheduleType = runCatching { ScheduleType.valueOf(scheduleType) }.getOrDefault(ScheduleType.DAILY)
    fun type(): HabitType = runCatching { HabitType.valueOf(habitType) }.getOrDefault(HabitType.GOOD)
    fun penaltyFreq(): PenaltyFrequency =
        runCatching { PenaltyFrequency.valueOf(penaltyFrequency) }.getOrDefault(PenaltyFrequency.PER_OCCURRENCE)
    fun isGood(): Boolean = type() == HabitType.GOOD
    fun isBad(): Boolean = type() == HabitType.BAD
    fun track(): TrackType = runCatching { TrackType.valueOf(trackType) }.getOrDefault(if (isBad()) TrackType.QUIT else TrackType.YES_NO)
    fun countRuleEnum(): CountMeasureRule = runCatching { CountMeasureRule.valueOf(countRule) }.getOrDefault(CountMeasureRule.TARGET_ONLY)
    fun isQuantified(): Boolean = track() == TrackType.COUNT || track() == TrackType.MEASURE
}

@Entity(
    tableName = "completions",
    indices = [Index(value = ["habitId", "epochDay"], unique = true)],
    foreignKeys = [ForeignKey(
        entity = HabitEntity::class,
        parentColumns = ["id"],
        childColumns = ["habitId"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class CompletionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val habitId: Long,
    val epochDay: Long,
    val completedAt: Long = System.currentTimeMillis(),
    val value: Double = 0.0,
    val status: String = "DONE",
    /** Optional actual duration; null remains unknown, never inferred as zero. */
    val actualMinutes: Int? = null
) {
    fun isSkipped(): Boolean = status == "SKIPPED"
}

@Entity(
    tableName = "habit_events",
    indices = [Index(value = ["habitId", "epochDay"])],
    foreignKeys = [ForeignKey(
        entity = HabitEntity::class,
        parentColumns = ["id"],
        childColumns = ["habitId"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class HabitEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val habitId: Long,
    val epochDay: Long,
    val occurredAt: Long = System.currentTimeMillis(),
    val occurrenceCount: Int = 1,
    val description: String = "",
    val penaltyPoints: Long = 0,
    /** Optional actual duration for a recorded occurrence. */
    val actualMinutes: Int? = null
)

@Entity(
    tableName = "balance_transactions",
    indices = [
        Index(value = ["referenceKey"], unique = true),
        Index(value = ["occurredAt"])
    ]
)
data class BalanceTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val referenceKey: String,
    val type: String,
    val habitId: Long? = null,
    val habitName: String = "",
    val points: Long,
    val epochDay: Long,
    val occurredAt: Long,
    val description: String = ""
) {
    fun txType(): TransactionType =
        runCatching { TransactionType.valueOf(type) }.getOrDefault(TransactionType.MANUAL_CORRECTION)
}

@Entity(tableName = "balance_settings")
data class BalanceSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val balance: Long = 0,
    val chargeAmount: Long = 25,
    val intervalMillis: Long = 86_400_000L,
    val lastProcessedTimestamp: Long = 0,
    val nextChargeTimestamp: Long = 0,
    val processingStartEpochDay: Long = 0
)


@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val color: Int = 0xFF2196F3.toInt(),
    val sortOrder: Int = 0
)

@Entity(tableName = "day_notes")
data class DayNoteEntity(
    @PrimaryKey val epochDay: Long,
    val note: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

/** Persisted overall-discipline history. Event IDs are deterministic/unique so rescans are idempotent. */
@Entity(tableName = "discipline_cycles")
data class DisciplineCycleEntity(
    @PrimaryKey val cycleId: String,
    val startedAt: Long,
    val status: String = "ACTIVE",
    val completedAt: Long = 0L,
    val grossPenalty: Long = 0L
)

@Entity(tableName = "discipline_failures", indices = [Index("epochDay"), Index("active")])
data class DisciplineFailureEntity(
    @PrimaryKey val eventId: String,
    val habitId: Long,
    val epochDay: Long,
    val cycleId: String,
    val active: Boolean = true,
    val recordedAt: Long
)

@Entity(tableName = "discipline_level_events")
data class DisciplineLevelEventEntity(
    @PrimaryKey val eventId: String,
    val cycleId: String,
    val level: Int,
    val triggerCount: Int,
    val triggerThreshold: Int,
    val pointsDeducted: Long,
    val occurredAt: Long,
    val triggerFailureIds: String = "",
    val reversedAt: Long = 0L
)

@Entity(tableName = "recovery_tasks", indices = [Index(value = ["cycleId", "taskType"], unique = true)])
data class RecoveryTaskEntity(
    @PrimaryKey val taskId: String,
    val cycleId: String,
    val taskType: String,
    val durationMinutes: Int,
    val assignedAt: Long,
    val completedAt: Long = 0L
)

@Entity(tableName = "discipline_config")
data class DisciplineConfigEntity(
    @PrimaryKey val id: Int = 1,
    val thresholdsCsv: String = "2,4,6,9,12",
    val deductionsCsv: String = "10,25,50,75,100",
    val studyMin: Int = 30,
    val studyMax: Int = 60,
    val walkMin: Int = 20,
    val walkMax: Int = 45,
    val challengeTypesCsv: String = "STUDY,WALK,WORKSPACE,PLANNING"
)


enum class FinanceAccountType { BANK, FAMPAY, CASH }

enum class FinanceTransactionType { INCOME, EXPENSE, TRANSFER }

@Entity(tableName = "finance_accounts")
data class FinanceAccountEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String = FinanceAccountType.BANK.name,
    val openingPaise: Long = 0,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "finance_transactions",
    indices = [Index(value = ["epochDay"]), Index(value = ["accountId"]), Index(value = ["counterpartyAccountId"])]
)
data class FinanceTransactionEntity(
    @PrimaryKey val id: String,
    val type: String,
    val amountPaise: Long,
    val accountId: String,
    val counterpartyAccountId: String? = null,
    val category: String = "Other",
    val epochDay: Long,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
