package app.timbang.ui

import app.timbang.core.Progress
import app.timbang.core.Milestones
import app.timbang.core.Forecast
import app.timbang.core.BodyChange
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.timbang.core.DashboardStats
import app.timbang.core.DayPoint
import app.timbang.core.GoalStatus
import app.timbang.core.Headline
import app.timbang.core.Backup
import app.timbang.core.HcStatus
import app.timbang.core.MiScalePacket
import app.timbang.core.MonthRow
import app.timbang.core.Person
import app.timbang.core.PersonAssigner
import app.timbang.core.Reading
import app.timbang.core.WeighIn
import app.timbang.core.WeighInAssembler
import app.timbang.data.Repository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class Phase { LISTENING, MEASURING, DONE }

private const val REBROADCAST_MILLIS = 10 * 60 * 1000L

/** The weigh card: what the scale is doing right now. */
data class Session(
    val listening: Boolean = false,
    val live: Double? = null,
    val phase: Phase = Phase.LISTENING,
    val last: Reading? = null,
    val needsPerson: Boolean = false,
    val pendingKg: Double? = null,
    val error: String? = null,
)

/** Everything the dashboard shows for the selected person. */
data class Dashboard(
    val person: Person? = null,
    val headline: Headline = Headline(null, null, null),
    val goal: GoalStatus? = null,
    val points: List<DayPoint> = emptyList(),
    val monthly: List<MonthRow> = emptyList(),
    val latest: Reading? = null,
    val firstWithComposition: Reading? = null,
    val forecast: Forecast? = null,
    val milestones: Milestones? = null,
    val bodyChange: BodyChange? = null,
)

data class UiState(
    val loaded: Boolean = false,
    val session: Session = Session(),
    val people: List<Person> = emptyList(),
    val readings: List<Reading> = emptyList(),
    val selectedPersonId: String? = null,
    val dashboard: Dashboard = Dashboard(),
    val scaleAddress: String? = null,
    val lastBackupMillis: Long? = null,
    val lastBackupError: String? = null,
    val backupFolder: String? = null,
)

class MainViewModel(
    private val repo: Repository,
    private val packets: (address: String) -> kotlinx.coroutines.flow.Flow<MiScalePacket>,
    private val syncHealthConnect: suspend () -> Unit,
    private val backupNow: () -> Unit,
    /** Backs up straight away and checks the file reads back; used when the folder is first chosen. */
    private val backupAndCheck: suspend () -> Result<Unit> = { Result.success(Unit) },
    /** The backup already in the chosen folder, if any. */
    private val peekBackup: suspend () -> Backup? = { null },
    private val deleteFromHealthConnect: suspend (readingId: String) -> Unit = {},
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val work: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val _session = MutableStateFlow(Session())
    val session: StateFlow<Session> = _session.asStateFlow()

    private val selected = MutableStateFlow<String?>(null)
    private var pending: WeighIn? = null
    private val saving = Mutex()

    val state: StateFlow<UiState> by lazy {
        val settings = repo.settings
        val backup = combine(settings.lastBackupMillis, settings.lastBackupError, settings.backupTreeUri, settings.scaleAddress) { at, err, tree, scale ->
            listOf<Any?>(at, err, tree, scale)
        }
        combine(_session, repo.people(), repo.readings(), selected, backup) { s, people, readings, sel, b ->
            val personId = sel ?: people.firstOrNull { it.sendsToHealthConnect }?.id ?: people.firstOrNull()?.id
            UiState(
                loaded = true,
                session = s, people = people, readings = readings, selectedPersonId = personId,
                dashboard = dashboardFor(people.firstOrNull { it.id == personId }, readings),
                lastBackupMillis = b[0] as Long?, lastBackupError = b[1] as String?,
                backupFolder = b[2] as String?, scaleAddress = b[3] as String?,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())
    }

    fun today(): LocalDate = Instant.ofEpochMilli(clock()).atZone(zone).toLocalDate()

    private fun dashboardFor(person: Person?, all: List<Reading>): Dashboard {
        if (person == null) return Dashboard()
        val mine = all.filter { it.personId == person.id }
        val points = DashboardStats.morning(mine)
        val today = today()
        return Dashboard(
            person = person,
            headline = DashboardStats.headline(points, today),
            goal = person.goal?.let { DashboardStats.goal(it, points, today) },
            points = points,
            monthly = DashboardStats.monthly(points, person.goal, today),
            latest = mine.maxByOrNull { it.timeMillis },
            firstWithComposition = mine.filter { r ->
                val start = person.goal?.startDate
                start == null || Instant.ofEpochMilli(r.timeMillis).atZone(zone).toLocalDate() >= start
            }.minByOrNull { it.timeMillis }?.takeIf { it.composition.bodyFatPct != null },
            forecast = person.goal?.let { Progress.forecast(points, it, today) },
            milestones = person.goal?.let { g -> DashboardStats.avg7(points, today)?.let { Progress.milestones(g, it) } },
            bodyChange = Progress.bodyChange(points, today),
        )
    }

    /**
     * Listens to the registered scale until cancelled; call it while the dashboard is on screen.
     * Stable weigh-ins are assigned, saved, sent to Health Connect (owner only) and backed up.
     */
    suspend fun listen() {
        val address = repo.settings.scaleAddress.first() ?: return
        val assembler = WeighInAssembler()
        _session.update { it.copy(listening = true, error = null) }
        try {
            coroutineScope {
                launch {
                    while (isActive) {
                        delay(1_000)
                        assembler.onTick(clock())?.let { onWeighIn(it) }
                    }
                }
                packets(address).collect { p ->
                    val done = assembler.onPacket(p, clock())
                    if (!p.removed) {
                        _session.update { s ->
                            val measuring = s.phase != Phase.DONE || s.last?.weightKg != p.weightKg
                            s.copy(live = assembler.live, phase = if (measuring && done == null) Phase.MEASURING else s.phase)
                        }
                    }
                    done?.let { onWeighIn(it) }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _session.update { it.copy(error = e.message ?: "Bluetooth stopped") }
        } finally {
            _session.update { it.copy(listening = false) }
        }
    }

    private suspend fun onWeighIn(w: WeighIn) {
        if (isRebroadcast(w)) return
        val people = repo.people().first()
        val latest = PersonAssigner.latestWeights(repo.readings().first())
        val person = PersonAssigner.guess(w.weightKg, people, latest)
        if (person == null && people.isNotEmpty()) {
            pending = w
            _session.update { it.copy(needsPerson = true, pendingKg = w.weightKg, live = w.weightKg) }
            return
        }
        save(w, person)
    }

    /**
     * The scale keeps broadcasting its last result for a while after the owner steps off, so listening
     * again (tab switch, app reopened) hears it anew. Same weight and impedance within 10 minutes is that echo.
     */
    private suspend fun isRebroadcast(w: WeighIn): Boolean {
        if (pending?.let { it.weightKg == w.weightKg && it.impedance == w.impedance } == true) return true
        return repo.readings().first().any {
            it.weightKg == w.weightKg && it.impedance == w.impedance &&
                kotlin.math.abs(w.receivedAtMillis - it.timeMillis) < REBROADCAST_MILLIS
        }
    }

    /** Answers "Whose reading is X kg?". */
    fun choosePerson(personId: String?) {
        val w = pending ?: return
        viewModelScope.launch(work) {
            val person = personId?.let { id -> repo.people().first().firstOrNull { it.id == id } }
            save(w, person)
        }
    }

    private suspend fun save(w: WeighIn, person: Person?) = saving.withLock {
        pending = null
        val r = repo.saveWeighIn(w, person)
        _session.update { it.copy(needsPerson = false, pendingKg = null, last = r, live = w.weightKg, phase = Phase.DONE) }
        afterChange()
    }

    /** "Not you? Change", from the weigh card or History. */
    fun changePerson(readingId: String, personId: String?) {
        viewModelScope.launch(work) {
            val before = repo.readings().first().firstOrNull { it.id == readingId } ?: return@launch
            if (before.hcStatus == HcStatus.WRITTEN) runCatching { deleteFromHealthConnect(readingId) }
            repo.assign(readingId, personId)
            val after = repo.readings().first().firstOrNull { it.id == readingId }
            _session.update { s -> if (s.last?.id == readingId) s.copy(last = after) else s }
            afterChange()
        }
    }

    fun deleteReading(readingId: String) {
        viewModelScope.launch(work) {
            runCatching { deleteFromHealthConnect(readingId) }
            repo.delete(readingId)
            _session.update { s -> if (s.last?.id == readingId) s.copy(last = null, phase = Phase.LISTENING) else s }
            backupNow()
        }
    }

    fun selectPerson(personId: String) { selected.value = personId }

    fun savePerson(p: Person) {
        viewModelScope.launch(work) { repo.upsertPerson(p); backupNow() }
    }

    fun setScaleAddress(address: String?) {
        viewModelScope.launch(work) { repo.settings.setScaleAddress(address) }
    }

    /**
     * Saves the chosen folder. If it already holds a backup, reports [FolderCheck.Found] and writes nothing
     * (see [useFoundBackup]); otherwise backs up into it at once and reports whether the file checked out.
     * [onResult] may run off the main thread; Compose state can be set from there.
     */
    fun chooseBackupFolder(treeUri: String, onResult: (FolderCheck) -> Unit) {
        viewModelScope.launch(work) {
            repo.settings.setBackupTreeUri(treeUri)
            val existing = runCatching { peekBackup() }.getOrNull()
            onResult(if (existing != null) FolderCheck.Found(existing) else backUpAndCheck())
        }
    }

    /** After [FolderCheck.Found]: restore it into the phone first, or start new; either way the file is then rewritten. */
    fun useFoundBackup(backup: Backup, restore: Boolean, onResult: (FolderCheck) -> Unit) {
        viewModelScope.launch(work) {
            if (restore) {
                val restored = runCatching { repo.restore(backup) }
                if (restored.isFailure) return@launch onResult(FolderCheck.Failed("Restore failed: ${restored.exceptionOrNull()?.message}"))
            }
            onResult(backUpAndCheck())
        }
    }

    private suspend fun backUpAndCheck(): FolderCheck =
        runCatching { backupAndCheck().getOrThrow() }.fold({ FolderCheck.Saved }, { FolderCheck.Failed(it.message ?: "Backup failed") })


    /** Retries Health Connect writes left from before (app reopened, permission just granted). */
    fun syncNow() {
        viewModelScope.launch(work) { runCatching { syncHealthConnect() } }
    }

    private suspend fun afterChange() {
        runCatching { syncHealthConnect() }
        backupNow()
    }
}

/** What choosing a backup folder came to. */
sealed interface FolderCheck {
    /** The backup was written and read back. */
    data object Saved : FolderCheck
    /** The folder already holds this backup; nothing was written yet. */
    data class Found(val backup: Backup) : FolderCheck
    data class Failed(val message: String) : FolderCheck
}
