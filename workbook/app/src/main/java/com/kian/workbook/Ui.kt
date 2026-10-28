@file:OptIn(ExperimentalComposeUiApi::class)

package com.kian.workbook

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.text.KeyboardOptions as KO
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.hypot
import kotlin.math.roundToInt

enum class Tool(val label: String, val hint: String) {
    SCROLL("✋", "حالت خواندن: اسکرول کن. روی نوشته‌ها بزن تا ویرایش شوند."),
    TEXT("T", "روی جای خالیِ تمرین بزن و تایپ کن. (متن خالی خودکار حذف می‌شود)"),
    CIRCLE("◯", "روی گزینه صحیح بزن تا دورش دایره بیفتد. دوباره بزنی حذف می‌شود."),
    TICK("✓", "روی گزینه صحیح بزن تا تیک بخورد. دوباره بزنی حذف می‌شود."),
    PEN("✏", "با انگشت بنویس یا خط بکش. (اسکرول در این حالت قفل است)"),
    ERASER("⌫", "روی خط‌ها و علامت‌ها بزن یا بکش تا پاک شوند.")
}

private val ZOOMS = floatArrayOf(1f, 1.25f, 1.5f, 2f, 2.5f, 3f)
private val INK = Color(0xFF1A4FD0)
private val TEXT_INK = Color(0xFF0B3D91)
private val CIRCLE_INK = Color(0xFFD32F2F)
private val TICK_INK = Color(0xFF2E7D32)

// ---------------------------------------------------------------- App root

@Composable
fun App() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val bookFile = remember { File(ctx.filesDir, "book.pdf") }
    var hasBook by remember { mutableStateOf(bookFile.exists() && bookFile.length() > 1000) }
    var importing by remember { mutableStateOf(false) }
    var bookVersion by remember { mutableIntStateOf(0) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            importing = true
            scope.launch {
                val ok = withContext(Dispatchers.IO) { copyUriToFile(ctx, uri, bookFile) }
                importing = false
                if (ok) {
                    hasBook = true
                    bookVersion += 1
                } else {
                    Toast.makeText(ctx, "این فایل PDF معتبر نیست یا کپی نشد", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    val pickBook = { picker.launch(arrayOf("application/pdf")) }

    when {
        importing -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Text("در حال آماده‌سازی کتاب…", modifier = Modifier.padding(top = 16.dp))
            }
        }
        !hasBook -> Welcome(onPick = pickBook)
        else -> key(bookVersion) { Reader(bookFile = bookFile, onPickAnother = pickBook) }
    }
}

@Composable
fun Welcome(onPick: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("📘", fontSize = 64.sp)
        Text(
            "کتاب تمرین زبان انگلیسی",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp)
        )
        Text(
            "فقط یک بار فایل PDF کتاب را انتخاب کن. بعد از آن کتاب داخل خود اپ ذخیره می‌شود و هر چیزی که بنویسی یا انتخاب کنی همان لحظه ذخیره می‌شود.",
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 20.dp)
        )
        Button(onClick = onPick) { Text("انتخاب فایل PDF کتاب") }
    }
}

fun copyUriToFile(ctx: Context, uri: Uri, dest: File): Boolean {
    return try {
        val tmp = File(dest.parentFile, "book.tmp")
        val input = ctx.contentResolver.openInputStream(uri) ?: return false
        input.use { ins -> tmp.outputStream().use { out -> ins.copyTo(out) } }
        val pfd = ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY)
        try {
            PdfRenderer(pfd).close()
        } finally {
            pfd.close()
        }
        if (dest.exists()) dest.delete()
        tmp.renameTo(dest)
    } catch (e: Exception) {
        false
    }
}

// ---------------------------------------------------------------- Reader

@Composable
fun Reader(bookFile: File, onPickAnother: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val holder = remember { PdfHolder(bookFile) }
    DisposableEffect(Unit) { onDispose { holder.close() } }
    val io = remember { Executors.newSingleThreadExecutor().asCoroutineDispatcher() }
    val model = remember { NotesModel(NotesStore(File(ctx.filesDir, "notes")), scope, io) }
    val prefs = remember { ctx.getSharedPreferences("ui", Context.MODE_PRIVATE) }

    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        holder.preloadRatios()
        ready = true
    }
    if (!ready) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    var tool by remember { mutableStateOf(Tool.SCROLL) }
    var zoomIdx by remember { mutableIntStateOf(prefs.getInt("zoomIdx", 0).coerceIn(0, ZOOMS.size - 1)) }
    val zoom = ZOOMS[zoomIdx]
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = prefs.getInt("page", 0).coerceIn(0, holder.pageCount - 1)
    )
    val cur by remember { derivedStateOf { listState.firstVisibleItemIndex } }
    LaunchedEffect(cur) { prefs.edit().putInt("page", cur).apply() }
    LaunchedEffect(zoomIdx) { prefs.edit().putInt("zoomIdx", zoomIdx).apply() }

    var showLessons by remember { mutableStateOf(false) }
    var showGoto by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showClear by remember { mutableStateOf(false) }
    var backTo by remember { mutableStateOf<Int?>(null) }

    val jump: (Int) -> Unit = { page1 ->
        scope.launch { listState.scrollToItem((page1 - 1).coerceIn(0, holder.pageCount - 1)) }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    try {
                        val text = model.store.exportAll()
                        ctx.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                        true
                    } catch (e: Exception) {
                        false
                    }
                }
                Toast.makeText(ctx, if (ok) "پشتیبان ذخیره شد ✅" else "ذخیره پشتیبان ناموفق بود", Toast.LENGTH_LONG).show()
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val n = withContext(Dispatchers.IO) {
                    try {
                        val text = ctx.contentResolver.openInputStream(uri)?.use { String(it.readBytes(), Charsets.UTF_8) }
                        if (text == null) -1 else model.store.importAll(text)
                    } catch (e: Exception) {
                        -1
                    }
                }
                if (n >= 0) {
                    model.reloadAll()
                    Toast.makeText(ctx, "$n صفحه بازیابی شد ✅", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(ctx, "فایل پشتیبان معتبر نیست", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val lockScroll = tool == Tool.PEN || tool == Tool.ERASER
    val curPage1 = cur + 1
    val lesson = BookData.lessonOf(curPage1)

    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF3A3A3A))
    ) {
        // ---------- top bar
        Row(
            Modifier
                .fillMaxWidth()
                .background(Color(0xFF1F1F1F))
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { showLessons = true }) { Text("📚 درس‌ها", color = Color.White) }
            Text(
                BookData.label(curPage1) + "  •  " + curPage1 + "/" + holder.pageCount,
                color = Color.White,
                fontSize = 13.sp,
                modifier = Modifier
                    .weight(1f)
                    .clickable { showGoto = true },
                textAlign = TextAlign.Center
            )
            val bt = backTo
            if (bt != null) {
                TextButton(onClick = {
                    backTo = null
                    jump(bt + 1)
                }) { Text("↩ برگشت", color = Color(0xFFFFD54F)) }
            } else if (lesson in 1..99) {
                TextButton(onClick = {
                    backTo = cur
                    jump(BookData.answerPage[lesson])
                }) { Text("🔑 جواب", color = Color(0xFFFFD54F)) }
            }
            TextButton(onClick = { if (!model.undo(cur)) Toast.makeText(ctx, "چیزی برای برگرداندن نیست", Toast.LENGTH_SHORT).show() }) {
                Text("↶", color = Color.White, fontSize = 20.sp)
            }
            Box {
                TextButton(onClick = { showMenu = true }) { Text("⋮", color = Color.White, fontSize = 20.sp) }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(text = { Text("پاک کردن نوشته‌های این صفحه") }, onClick = {
                        showMenu = false
                        showClear = true
                    })
                    DropdownMenuItem(text = { Text("ذخیره فایل پشتیبان (Export)") }, onClick = {
                        showMenu = false
                        exportLauncher.launch("workbook-backup.json")
                    })
                    DropdownMenuItem(text = { Text("بازیابی از پشتیبان (Import)") }, onClick = {
                        showMenu = false
                        importLauncher.launch(arrayOf("*/*"))
                    })
                    DropdownMenuItem(text = { Text("انتخاب دوباره فایل PDF کتاب") }, onClick = {
                        showMenu = false
                        onPickAnother()
                    })
                }
            }
        }

        // ---------- pages
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val pageW = maxWidth * zoom
                val hScroll = rememberScrollState()
                Box(
                    Modifier
                        .fillMaxSize()
                        .horizontalScroll(hScroll, enabled = !lockScroll)
                ) {
                    LazyColumn(
                        state = listState,
                        userScrollEnabled = !lockScroll,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .width(pageW)
                            .fillMaxHeight()
                    ) {
                        items(count = holder.pageCount, key = { it }) { i ->
                            PageView(index = i, pageW = pageW, holder = holder, model = model, tool = tool)
                        }
                    }
                }
            }
        }

        // ---------- tool bar
        Column(
            Modifier
                .fillMaxWidth()
                .background(Color(0xFF1F1F1F))
        ) {
            Text(
                tool.hint,
                color = Color(0xFFBDBDBD),
                fontSize = 12.sp,
                modifier = Modifier
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .fillMaxWidth()
            )
            Row(
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (t in Tool.values()) {
                    ToolButton(t.label, selected = tool == t) { tool = t }
                }
                Text("  زوم", color = Color(0xFFBDBDBD), fontSize = 12.sp)
                ToolButton("−", selected = false) { if (zoomIdx > 0) zoomIdx -= 1 }
                Text(((zoom * 100).roundToInt()).toString() + "%", color = Color.White, fontSize = 13.sp)
                ToolButton("+", selected = false) { if (zoomIdx < ZOOMS.size - 1) zoomIdx += 1 }
            }
        }
    }

    if (showLessons) {
        LessonsDialog(
            noted = remember { model.store.pagesWithNotes() },
            onDismiss = { showLessons = false },
            onPick = { page ->
                showLessons = false
                backTo = null
                jump(page)
            }
        )
    }
    if (showGoto) {
        GotoDialog(
            max = holder.pageCount,
            onDismiss = { showGoto = false },
            onGo = { p ->
                showGoto = false
                backTo = null
                jump(p)
            }
        )
    }
    if (showClear) {
        AlertDialog(
            onDismissRequest = { showClear = false },
            title = { Text("پاک کردن صفحه ${cur + 1}") },
            text = { Text("همه‌ی نوشته‌ها و علامت‌های این صفحه حذف می‌شود. (با ↶ می‌شود برگرداند)") },
            confirmButton = {
                TextButton(onClick = {
                    showClear = false
                    model.update(cur) { PageNotes() }
                }) { Text("پاک کن") }
            },
            dismissButton = { TextButton(onClick = { showClear = false }) { Text("انصراف") } }
        )
    }
}

@Composable
fun ToolButton(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(horizontal = 3.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color(0xFF3D6DFF) else Color(0xFF424242))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, fontSize = 18.sp)
    }
}

@Composable
fun LessonsDialog(noted: Set<Int>, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp)) {
                Text("فهرست درس‌ها", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(
                    "درس‌هایی که چیزی در آن‌ها نوشته‌ای سبز هستند",
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
                )
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    modifier = Modifier.heightIn(max = 400.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(99) { i ->
                        val n = i + 1
                        var has = false
                        for (p in BookData.lessonStart[n]..BookData.lessonEnd(n)) {
                            if (noted.contains(p)) {
                                has = true
                                break
                            }
                        }
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (has) Color(0xFFC8E6C9) else Color(0xFFE0E0E0))
                                .clickable { onPick(BookData.lessonStart[n]) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(n.toString(), fontWeight = FontWeight.Medium)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton(onClick = { onPick(BookData.ANSWER_KEY) }) { Text("جواب‌نامه") }
                    TextButton(onClick = { onPick(BookData.TRANSCRIPTS) }) { Text("Transcripts") }
                    TextButton(onClick = { onPick(BookData.PODCASTS) }) { Text("Podcasts") }
                }
            }
        }
    }
}

@Composable
fun GotoDialog(max: Int, onDismiss: () -> Unit, onGo: (Int) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("رفتن به صفحه (۱ تا $max)") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { v -> text = v.filter { it.isDigit() }.take(4) },
                singleLine = true,
                keyboardOptions = KO(keyboardType = KeyboardType.Number)
            )
        },
        confirmButton = {
            TextButton(onClick = {
                val p = text.toIntOrNull()
                if (p != null && p in 1..max) onGo(p)
            }) { Text("برو") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}

// ---------------------------------------------------------------- One page

private fun eraseNear(n: PageNotes, nx: Float, ny: Float, wPx: Float, hPx: Float, r: Float): PageNotes {
    fun near(x: Float, y: Float): Boolean = hypot((x - nx) * wPx, (y - ny) * hPx) < r
    val marks = n.marks.filterNot { near(it.x, it.y) }
    val strokes = n.strokes.filterNot { s ->
        var hit = false
        var i = 0
        while (i + 1 < s.pts.size) {
            if (near(s.pts[i], s.pts[i + 1])) {
                hit = true
                break
            }
            i += 2
        }
        hit
    }
    return n.copy(marks = marks, strokes = strokes)
}

@Composable
fun PageView(index: Int, pageW: Dp, holder: PdfHolder, model: NotesModel, tool: Tool) {
    val density = LocalDensity.current
    val wPx = with(density) { pageW.toPx() }
    val hPx = wPx * holder.ratio(index)
    val renderW = wPx.toInt().coerceIn(200, 2200)

    var bmp by remember(index) { mutableStateOf<Bitmap?>(holder.cached(index, renderW)) }
    LaunchedEffect(index, renderW) {
        val b = holder.render(index, renderW)
        if (b != null) bmp = b
    }
    val loaded = model.pages.containsKey(index)
    LaunchedEffect(index, loaded) { model.ensureLoaded(index) }

    val notes = model.pages[index] ?: PageNotes()
    var live by remember(index) { mutableStateOf<List<Float>>(emptyList()) }

    Box(
        Modifier
            .size(pageW, with(density) { hPx.toDp() })
            .background(Color.White)
            .pointerInput(tool, wPx, hPx) {
                if (tool == Tool.TEXT || tool == Tool.CIRCLE || tool == Tool.TICK || tool == Tool.ERASER) {
                    detectTapGestures { off ->
                        val nx = off.x / wPx
                        val ny = off.y / hPx
                        when (tool) {
                            Tool.TEXT -> {
                                val id = newId()
                                model.update(index) { it.copy(texts = it.texts + TextItem(id, nx, ny, "")) }
                                model.focusId = id
                            }
                            Tool.CIRCLE, Tool.TICK -> {
                                val type = if (tool == Tool.CIRCLE) 0 else 1
                                model.update(index) { n ->
                                    val hit = n.marks.firstOrNull { m ->
                                        m.type == type && hypot((m.x - nx) * wPx, (m.y - ny) * hPx) < wPx * 0.04f
                                    }
                                    if (hit != null) n.copy(marks = n.marks - hit)
                                    else n.copy(marks = n.marks + MarkItem(newId(), type, nx, ny))
                                }
                            }
                            Tool.ERASER -> {
                                val c = model.get(index)
                                val r = eraseNear(c, nx, ny, wPx, hPx, wPx * 0.045f)
                                if (r != c) model.update(index) { r }
                            }
                            else -> {}
                        }
                    }
                }
            }
            .pointerInput(tool, wPx, hPx) {
                if (tool == Tool.PEN) {
                    detectDragGestures(
                        onDragStart = { off -> live = listOf(off.x / wPx, off.y / hPx) },
                        onDrag = { change, _ ->
                            change.consume()
                            live = live + listOf(change.position.x / wPx, change.position.y / hPx)
                        },
                        onDragEnd = {
                            val pts = live
                            if (pts.size >= 4) {
                                model.update(index) { it.copy(strokes = it.strokes + StrokeItem(newId(), pts)) }
                            }
                            live = emptyList()
                        },
                        onDragCancel = { live = emptyList() }
                    )
                } else if (tool == Tool.ERASER) {
                    detectDragGestures(
                        onDragStart = { off ->
                            val c = model.get(index)
                            val r = eraseNear(c, off.x / wPx, off.y / hPx, wPx, hPx, wPx * 0.045f)
                            if (r != c) model.update(index) { r }
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val c = model.get(index)
                            val r = eraseNear(c, change.position.x / wPx, change.position.y / hPx, wPx, hPx, wPx * 0.045f)
                            if (r != c) model.update(index) { r }
                        }
                    )
                }
            }
    ) {
        val b = bmp
        if (b != null) {
            Image(
                bitmap = b.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds
            )
        }

        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            fun strokePath(p: List<Float>) {
                if (p.size < 4) return
                val path = Path()
                path.moveTo(p[0] * w, p[1] * h)
                var i = 2
                while (i + 1 < p.size) {
                    path.lineTo(p[i] * w, p[i + 1] * h)
                    i += 2
                }
                drawPath(
                    path,
                    INK,
                    style = Stroke(width = w * 0.004f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            for (s in notes.strokes) strokePath(s.pts)
            strokePath(live)

            for (m in notes.marks) {
                val c = Offset(m.x * w, m.y * h)
                if (m.type == 0) {
                    drawCircle(CIRCLE_INK, radius = w * 0.035f, center = c, style = Stroke(width = w * 0.005f))
                } else {
                    val r = w * 0.03f
                    val path = Path()
                    path.moveTo(c.x - r, c.y)
                    path.lineTo(c.x - r * 0.3f, c.y + r * 0.8f)
                    path.lineTo(c.x + r, c.y - r * 0.9f)
                    drawPath(
                        path,
                        TICK_INK,
                        style = Stroke(width = w * 0.007f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }

        val editable = tool == Tool.SCROLL || tool == Tool.TEXT
        for (t in notes.texts) {
            key(t.id) {
                TextBox(item = t, wPx = wPx, hPx = hPx, enabled = editable, model = model, index = index)
            }
        }
    }
}

@Composable
fun TextBox(item: TextItem, wPx: Float, hPx: Float, enabled: Boolean, model: NotesModel, index: Int) {
    val density = LocalDensity.current
    val fr = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var had by remember { mutableStateOf(false) }
    val fontSp = with(density) { (wPx * 0.027f).toSp() }
    val maxW = with(density) { (wPx * 0.9f).toDp() }

    BasicTextField(
        value = item.text,
        onValueChange = { v ->
            model.update(index, pushUndo = false) { n ->
                n.copy(texts = n.texts.map { if (it.id == item.id) it.copy(text = v) else it })
            }
        },
        enabled = enabled,
        textStyle = TextStyle(color = TEXT_INK, fontSize = fontSp, textDirection = TextDirection.Content),
        cursorBrush = SolidColor(TEXT_INK),
        modifier = Modifier
            .offset { IntOffset((item.x * wPx).roundToInt(), (item.y * hPx).roundToInt()) }
            .widthIn(min = 44.dp, max = maxW)
            .background(Color(0x44FFEB3B))
            .focusRequester(fr)
            .onFocusChanged { st ->
                if (st.isFocused) {
                    had = true
                } else if (had && item.text.isEmpty()) {
                    model.update(index, pushUndo = false) { n ->
                        n.copy(texts = n.texts.filter { it.id != item.id })
                    }
                }
            }
            .padding(horizontal = 3.dp, vertical = 2.dp)
    )

    val wantFocus = model.focusId == item.id
    LaunchedEffect(wantFocus) {
        if (wantFocus) {
            delay(60)
            try {
                fr.requestFocus()
                keyboard?.show()
            } catch (e: Exception) {
                // ignore
            }
            model.focusId = null
        }
    }
}
