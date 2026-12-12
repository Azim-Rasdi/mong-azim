package app.timbang.ui

import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.LaunchedEffect
import app.timbang.Graph
import app.timbang.core.Milestones
import app.timbang.core.BodyChange
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import app.timbang.core.Reading
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun DashboardScreen(state: UiState, today: LocalDate, vm: MainViewModel) {
    // The owner reads the number while standing on the scale: keep the screen on here.
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    val d = state.dashboard
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Header(state, today, vm)
        WeighCard(state.session, state.people, vm::choosePerson, vm::changePerson)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Section("7-day average", Modifier.weight(1f)) {
                Big("${kg(d.headline.avg7)} kg")
                Small("Latest ${kg(d.headline.latestKg)} kg")
            }
            Section("Weekly rate", Modifier.weight(1f)) {
                Big("${signed(d.headline.weeklyRate)} kg", color = rateColor(d.headline.weeklyRate))
                Small("vs 7-day avg a week ago")
            }
        }
        GoalCard(state)
        TrendChart(d.points, d.person?.goal, today)
        BodyCard(d.latest, d.firstWithComposition, d.person?.goal?.startDate, d.bodyChange)
        MonthlyTable(d.monthly, d.person?.goal?.startDate)
        BackupLine(state)
        AppFooter()
    }
}

@Composable
private fun Header(state: UiState, today: LocalDate, vm: MainViewModel) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Timbang", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Teal)
            Text(today.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)), fontSize = 12.sp, color = Muted)
        }
        AppIcon()
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            TextButton(onClick = { open = true }) { Text((state.dashboard.person?.name ?: "No one") + " ▾", maxLines = 1, overflow = TextOverflow.Ellipsis) }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                state.people.forEach { p ->
                    DropdownMenuItem(text = { Text(p.name) }, onClick = { vm.selectPerson(p.id); open = false })
                }
            }
        }
    }
}

@Composable
private fun GoalCard(state: UiState) {
    val goal = state.dashboard.person?.goal ?: return
    val s = state.dashboard.goal
    Section("Goal ${kg(goal.goalKg, 0)} kg · ${date(goal.goalDate)}") {
        if (s == null) {
            Small("Weigh in for a 7-day average to track the goal.")
            return@Section
        }
        val behind = s.behindKg > 0.05
        Text(
            if (behind) "⚠ Behind ${kg(s.behindKg)} kg" else "✓ Ahead ${kg(-s.behindKg)} kg",
            color = if (behind) Orange else Good, fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(progress = { s.pctDone.toFloat() }, modifier = Modifier.fillMaxWidth(), color = Teal)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Small("${kg(goal.startKg)} kg · ${shortDate(goal.startDate)}")
            Spacer(Modifier.weight(1f))
            Small("${(s.pctDone * 100).roundToInt()}% done")
            Spacer(Modifier.weight(1f))
            Small("${kg(goal.goalKg, 0)} kg")
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column { Small("To go"); Big("${kg(s.toGoKg)} kg") }
            Column {
                Small("Needed from now")
                Big(s.neededKgPerWeek?.let { "${kg(it, 2)} kg/week" } ?: "Goal date passed")
            }
        }
        val d = state.dashboard
        if (s.pctDone < 1.0) Text(forecastText(d.forecast, goal.goalKg), Modifier.padding(top = 10.dp), fontWeight = FontWeight.Medium)
        d.milestones?.let { Text(milestoneText(it), Modifier.padding(top = 4.dp), fontSize = 13.sp, color = Teal) }
    }
    MilestoneCelebration(state.dashboard.person?.id, state.dashboard.milestones)
}

/** A one-time "well done" when the 7-day average passes a new milestone. */
@Composable
private fun MilestoneCelebration(personId: String?, m: Milestones?) {
    if (personId == null || m == null) return
    val context = LocalContext.current
    var show by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(personId, m.done) {
        if (Graph.repo(context).settings.newMilestone(personId, m.done)) show = m.done
    }
    val done = show ?: return
    AlertDialog(
        onDismissRequest = { show = null },
        confirmButton = { TextButton(onClick = { show = null }) { Text("Nice!") } },
        title = { Text("🎉 Milestone $done of ${m.total}") },
        text = {
            Text(
                if (m.nextKg == null) "Goal reached on your 7-day average. Well done!"
                else "Your 7-day average passed milestone $done. Next one: ${kg(m.nextKg)} kg. Keep going!",
            )
        },
    )
}

@Composable
private fun BodyCard(latest: Reading?, first: Reading?, since: LocalDate?, bodyChange: BodyChange?) {
    val c = latest?.composition ?: return
    val fat = c.bodyFatPct ?: return
    val f = first?.composition
    val sinceText = since?.let { " since ${shortDate(it)}" } ?: ""
    Section("Body composition") {
        Line("Body fat", "${kg(fat)}%", f?.bodyFatPct?.let { "${signed(fat - it)}$sinceText" })
        Line("Visceral fat", c.visceralFat?.roundToInt()?.toString() ?: "–",
            f?.visceralFat?.let { v -> c.visceralFat?.let { "${signed(it - v, 0)}$sinceText" } })
        val leanChange = f?.leanMassKg?.let { l -> c.leanMassKg?.let { it - l } }
        Line("Lean mass", "${kg(c.leanMassKg)} kg", leanChange?.let {
            "${signed(it)}" + if (it > -0.5) " · holding ✓" else " · dropping ⚠"
        })
        c.musclePct?.let { m ->
            Line("Muscle", "${kg(m)}%", f?.musclePct?.let { "${signed(m - it)}$sinceText" })
        }
        bodyChange?.let { Text(bodyChangeText(it), Modifier.padding(top = 6.dp), fontSize = 13.sp, fontWeight = FontWeight.Medium) }
        Small("Lean mass (weight minus fat and bone) should hold steady while weight drops: the loss is fat.")
    }
}

@Composable
private fun BackupLine(state: UiState) {
    val text = when {
        state.backupFolder == null -> "⚠ No backup folder — choose one in Settings"
        state.lastBackupError != null -> "⚠ Backup: ${state.lastBackupError}"
        state.lastBackupMillis != null -> "Last backup ${dateTime(state.lastBackupMillis)} ✅"
        else -> "Backup not run yet"
    }
    Text(text, fontSize = 12.sp, color = Muted, modifier = Modifier.padding(bottom = 8.dp))
}

@Composable
private fun Line(label: String, value: String, change: String?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Text(value, fontWeight = FontWeight.SemiBold)
        if (change != null) Text("  $change", fontSize = 12.sp, color = Muted)
    }
}

@Composable
fun Big(text: String, color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified) =
    Text(text, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = color)

@Composable
fun Small(text: String) = Text(text, fontSize = 12.sp, color = Muted)

private fun rateColor(rate: Double?) = when {
    rate == null -> androidx.compose.ui.graphics.Color.Unspecified
    rate <= 0 -> Good
    else -> Orange
}
