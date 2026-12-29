package com.ivanopulo.planner.ui.week

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ivanopulo.planner.R
import com.ivanopulo.planner.domain.Task
import com.ivanopulo.planner.domain.Weeks
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun WeekScreen(
    startCount: Int,
    firstDayOfWeek: DayOfWeek,
    onOpenSettings: () -> Unit,
    viewModel: WeekViewModel = viewModel(factory = WeekViewModel.Factory),
) {
    val anchor = Weeks.startOfWeek(viewModel.anchorDate, firstDayOfWeek)
    val pagerState = rememberPagerState(initialPage = Weeks.ANCHOR_PAGE) { Weeks.PAGE_COUNT }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val today = rememberToday()
    val editing by viewModel.editing.collectAsStateWithLifecycle()
    val someday by viewModel.someday.collectAsStateWithLifecycle()
    val menuTask by viewModel.menuTask.collectAsStateWithLifecycle()
    val menuPlace by viewModel.menuPlace.collectAsStateWithLifecycle()
    val datePickerTask by viewModel.datePickerTask.collectAsStateWithLifecycle()

    BackHandler(enabled = editing != null) { focusManager.clearFocus() }

    // The current week scrolls to today when the app comes to the foreground and on the Today button.
    // Saved state keeps a return from Settings from counting as a new start.
    var todayScrollRequest by rememberSaveable { mutableIntStateOf(0) }
    var handledTodayScroll by rememberSaveable { mutableIntStateOf(0) }
    var handledStart by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(startCount) {
        if (startCount != handledStart) {
            handledStart = startCount
            todayScrollRequest++
        }
    }

    val resources = LocalResources.current
    val undoLabel = stringResource(R.string.undo)
    LaunchedEffect(Unit) {
        viewModel.deletions.collect { ids ->
            snackbarHostState.currentSnackbarData?.dismiss()
            val message = if (ids.size == 1) {
                resources.getString(R.string.task_deleted)
            } else {
                resources.getQuantityString(R.plurals.tasks_deleted, ids.size, ids.size)
            }
            launch {
                val result = snackbarHostState.showSnackbar(
                    message = message,
                    actionLabel = undoLabel,
                    duration = SnackbarDuration.Short,
                )
                if (result == SnackbarResult.ActionPerformed) viewModel.restore(ids)
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .imePadding()
        ) {
            val visibleWeekStart = Weeks.weekStartForPage(pagerState.currentPage, anchor)
            val todayPage = Weeks.pageFor(today, anchor, firstDayOfWeek)
            WeekHeader(
                weekStart = visibleWeekStart,
                showToday = pagerState.currentPage != todayPage,
                onToday = {
                    scope.launch {
                        pagerState.animateScrollToPage(todayPage)
                        todayScrollRequest++
                    }
                },
                onSettings = onOpenSettings,
            )
            BoxWithConstraints {
                val columns = (maxWidth / 300.dp).toInt().coerceIn(1, 4)
                HorizontalPager(state = pagerState, beyondViewportPageCount = 1) { page ->
                    val weekStart = Weeks.weekStartForPage(page, anchor)
                    val tasks by remember(weekStart) { viewModel.week(weekStart) }
                        .collectAsStateWithLifecycle(null)
                    val pendingTodayScroll = todayScrollRequest
                        .takeIf { page == todayPage && it != handledTodayScroll }
                    WeekPage(
                        weekStart = weekStart,
                        today = today,
                        columns = columns,
                        tasksByDay = tasks,
                        scrollToTodayRequest = pendingTodayScroll,
                        onScrolledToToday = { handledTodayScroll = it },
                        someday = someday,
                        editing = editing,
                        isCurrentPage = page == pagerState.currentPage,
                        actions = viewModel,
                    )
                }
            }
        }
    }

    menuTask?.let { task ->
        TaskMenuSheet(
            task = task,
            place = menuPlace,
            today = today,
            actions = viewModel,
            onDismiss = viewModel::dismissMenu,
        )
    }
    datePickerTask?.let { task ->
        MoveToDateDialog(
            initial = task.date ?: today,
            onConfirm = { viewModel.moveTo(task, it) },
            onDismiss = viewModel::dismissDatePicker,
        )
    }
}

private sealed interface Cell {
    data class Day(val date: LocalDate) : Cell
    data object Someday : Cell
}

@Composable
private fun WeekPage(
    weekStart: LocalDate,
    today: LocalDate,
    columns: Int,
    tasksByDay: Map<LocalDate, List<Task>>?,
    scrollToTodayRequest: Int?,
    onScrolledToToday: (Int) -> Unit,
    someday: List<Task>,
    editing: EditTarget?,
    isCurrentPage: Boolean,
    actions: TaskActions,
) {
    val focusManager = LocalFocusManager.current
    val minLines = if (columns > 1) 5 else 3
    val cells = Weeks.daysOf(weekStart).map(Cell::Day) + Cell.Someday
    fun tasksOf(cell: Cell) = when (cell) {
        is Cell.Day -> tasksByDay?.get(cell.date).orEmpty()
        Cell.Someday -> someday
    }
    val scrollState = rememberScrollState()
    var todayRowTop by remember { mutableStateOf<Int?>(null) }
    // Rows above today grow once the week's tasks load, so the offset only counts after that.
    val loaded by rememberUpdatedState(tasksByDay != null)
    if (scrollToTodayRequest != null) {
        LaunchedEffect(scrollToTodayRequest) {
            val target = snapshotFlow { todayRowTop.takeIf { loaded } }.filterNotNull().first()
            scrollState.animateScrollTo(target)
            onScrolledToToday(scrollToTodayRequest)
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures(onTap = { focusManager.clearFocus() }) }
            .verticalScroll(scrollState)
            .padding(start = 20.dp, end = 20.dp, bottom = 32.dp)
    ) {
        cells.chunked(columns).forEach { row ->
            // Cells sharing a row get the same number of lines so the ruling stays aligned.
            val lines = maxOf(minLines, row.maxOf { tasksOf(it).size + 1 })
            val hasToday = row.any { it == Cell.Day(today) }
            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                modifier = if (hasToday) {
                    Modifier.onGloballyPositioned { todayRowTop = it.positionInParent().y.roundToInt() }
                } else {
                    Modifier
                },
            ) {
                row.forEach { cell ->
                    val modifier = Modifier.weight(1f)
                    when (cell) {
                        is Cell.Day -> DayBlock(
                            date = cell.date,
                            isToday = cell.date == today,
                            tasks = tasksOf(cell),
                            lineCount = lines,
                            editing = editing,
                            actions = actions,
                            modifier = modifier,
                        )
                        Cell.Someday -> SomedayBlock(
                            tasks = someday,
                            lineCount = lines,
                            // Every composed page shows the same list; an editor on an off-screen
                            // page would steal focus from the visible one and close it.
                            editing = editing.takeIf { isCurrentPage },
                            actions = actions,
                            modifier = modifier,
                        )
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun rememberToday(): LocalDate {
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        onPauseOrDispose {}
    }
    return today
}
