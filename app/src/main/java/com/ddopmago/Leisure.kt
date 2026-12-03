@file:OptIn(ExperimentalMaterial3Api::class)

package com.ddopmago

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray
import org.json.JSONObject

/** 休闲：音乐 / 视频 / 游戏 / 文件 */
@Composable
fun LeisureScreen(st: Store) {
    var t by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = t, containerColor = Color.White) {
            listOf("音乐", "视频", "游戏", "文件").forEachIndexed { i, n -> Tab(selected = t == i, onClick = { t = i }, text = { Text(n) }) }
        }
        Box(Modifier.weight(1f)) {
            when (t) {
                0 -> MusicPane()
                1 -> VideoPane()
                2 -> GamePane(st)
                else -> FilesScreen(st)
            }
        }
    }
}

private fun fmt(ms: Int): String { val s = ms / 1000; return "%d:%02d".format(s / 60, s % 60) }

private class Media(val name: String, val uri: String?)

private fun loadMedia(sp: android.content.SharedPreferences, key: String): List<Media> = try {
    val a = JSONArray(sp.getString(key, "[]")); (0 until a.length()).map { val o = a.getJSONObject(it); Media(o.getString("n"), o.getString("u")) }
} catch (_: Throwable) { emptyList() }

private fun saveMedia(sp: android.content.SharedPreferences, key: String, list: List<Media>) {
    sp.edit().putString(key, JSONArray(list.filter { it.uri != null }.map { JSONObject().put("n", it.name).put("u", it.uri) }).toString()).apply()
}

private fun displayName(ctx: Context, uri: Uri): String =
    ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "media"

private fun keep(ctx: Context, uri: Uri) { try { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Throwable) {} }

/** 音乐：内置《欢乐颂》+ 添加本地音乐 */
@Composable
fun MusicPane() {
    val ctx = LocalContext.current
    val sp = remember { ctx.getSharedPreferences("leisure", Context.MODE_PRIVATE) }
    val tracks = remember { mutableStateListOf<Media>().apply { add(Media("欢乐颂 · 贝多芬（美国海军乐队版本）", null)); addAll(loadMedia(sp, "music")) } }
    var cur by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    var pos by remember { mutableIntStateOf(0) }
    var dur by remember { mutableIntStateOf(0) }
    var loop by remember { mutableStateOf(true) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    fun release() { try { player?.stop() } catch (_: Throwable) {}; player?.release(); player = null; playing = false }
    fun prepare(i: Int, autoPlay: Boolean) {
        release(); cur = i
        player = try {
            MediaPlayer().apply {
                val t = tracks[i]
                if (t.uri == null) ctx.assets.openFd("music/ode_to_joy.ogg").use { fd -> setDataSource(fd.fileDescriptor, fd.startOffset, fd.length) }
                else setDataSource(ctx, Uri.parse(t.uri))
                prepare(); isLooping = loop
                if (autoPlay) start()
            }
        } catch (e: Throwable) { null }
        dur = player?.duration ?: 0; pos = 0; playing = autoPlay && player != null
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { keep(ctx, uri); tracks.add(Media(displayName(ctx, uri), uri.toString())); saveMedia(sp, "music", tracks); prepare(tracks.size - 1, true) }
    }
    LaunchedEffect(Unit) { prepare(0, false) }
    DisposableEffect(Unit) {
        val h = Handler(Looper.getMainLooper())
        val r = object : Runnable { override fun run() { if (playing) player?.let { pos = it.currentPosition }; h.postDelayed(this, 400) } }
        h.post(r)
        onDispose { h.removeCallbacks(r); release() }
    }
    LazyColumn(Modifier.fillMaxSize().padding(12.dp)) {
        item {
            AppCard {
                Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("♪", fontSize = 44.sp, color = Red)
                    Text(tracks.getOrNull(cur)?.name ?: "", fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                    val pl = player
                    if (pl == null) Text("无法播放", color = Red, modifier = Modifier.padding(top = 8.dp))
                    else {
                        Slider(value = pos.toFloat(), onValueChange = { pos = it.toInt(); pl.seekTo(pos) }, valueRange = 0f..maxOf(1, dur).toFloat(), modifier = Modifier.padding(top = 8.dp))
                        Row(Modifier.fillMaxWidth()) { Text(fmt(pos), fontSize = 12.sp, modifier = Modifier.weight(1f)); Text(fmt(dur), fontSize = 12.sp) }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                            Button(onClick = { if (playing) { pl.pause(); playing = false } else { pl.start(); playing = true } }) { Text(if (playing) "暂停" else "播放") }
                            Text("循环", fontSize = 13.sp)
                            Switch(checked = loop, onCheckedChange = { loop = it; pl.isLooping = it })
                        }
                    }
                }
            }
            OutlinedButton(onClick = { picker.launch(arrayOf("audio/*")) }, modifier = Modifier.padding(vertical = 6.dp)) { Text("添加本地音乐") }
        }
        items(tracks.indices.toList()) { i ->
            AppCard(Modifier.clickable { prepare(i, true) }) {
                Row(Modifier.padding(start = 14.dp, top = 4.dp, bottom = 4.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (i == cur) "▶ " + tracks[i].name else tracks[i].name, fontSize = 14.sp, maxLines = 1, modifier = Modifier.weight(1f), color = if (i == cur) Red else Color.Unspecified)
                    if (tracks[i].uri != null) TextButton(onClick = { val was = i == cur; tracks.removeAt(i); saveMedia(sp, "music", tracks); if (was) prepare(0, false) else if (cur > i) cur-- }) { Text("删除", color = Red) }
                }
            }
        }
        item { Text("内置的《欢乐颂》是公有领域作品（美国联邦政府作品），可自由使用。", fontSize = 11.sp, color = Color.Gray, modifier = Modifier.padding(8.dp)) }
    }
}

/** 视频：添加本地视频并播放 */
@Composable
fun VideoPane() {
    val ctx = LocalContext.current
    val sp = remember { ctx.getSharedPreferences("leisure", Context.MODE_PRIVATE) }
    val vids = remember { mutableStateListOf<Media>().apply { addAll(loadMedia(sp, "video")) } }
    var cur by remember { mutableIntStateOf(-1) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { keep(ctx, uri); vids.add(Media(displayName(ctx, uri), uri.toString())); saveMedia(sp, "video", vids); cur = vids.size - 1 }
    }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        if (cur in vids.indices) {
            val u = vids[cur].uri
            AndroidView(
                factory = { c -> VideoView(c).apply { val mc = MediaController(c); mc.setAnchorView(this); setMediaController(mc) } },
                update = { v -> if (v.tag != u) { v.tag = u; v.setVideoURI(Uri.parse(u)); v.start() } },
                modifier = Modifier.fillMaxWidth().height(240.dp)
            )
            Text(vids[cur].name, fontSize = 14.sp, maxLines = 1, modifier = Modifier.padding(vertical = 4.dp))
        }
        OutlinedButton(onClick = { picker.launch(arrayOf("video/*")) }) { Text("添加本地视频") }
        if (vids.isEmpty()) Text("还没有视频，点上面的按钮添加本地视频", color = Color.Gray, modifier = Modifier.padding(12.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(vids.indices.toList()) { i ->
                AppCard(Modifier.clickable { cur = i }) {
                    Row(Modifier.padding(start = 14.dp, top = 4.dp, bottom = 4.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (i == cur) "▶ " + vids[i].name else vids[i].name, fontSize = 14.sp, maxLines = 1, modifier = Modifier.weight(1f), color = if (i == cur) Red else Color.Unspecified)
                        TextButton(onClick = { vids.removeAt(i); saveMedia(sp, "video", vids); if (cur == i) cur = -1 else if (cur > i) cur-- }) { Text("删除", color = Red) }
                    }
                }
            }
        }
    }
}

private class ShopItem(val id: String, val name: String, val kind: String, val base: Int)

private val SHOP = listOf(
    ShopItem("c_torch", "火把少年", "角色", 100), ShopItem("c_eagle", "山鹰", "角色", 150), ShopItem("c_bimo", "毕摩", "角色", 220), ShopItem("c_horse", "骏马", "角色", 180),
    ShopItem("i_torch", "火把", "道具", 30), ShopItem("i_bowl", "酒碗", "道具", 40), ShopItem("i_silver", "银饰", "道具", 60), ShopItem("i_felt", "羊毛披毡", "道具", 50), ShopItem("i_shield", "皮盾", "道具", 70)
)

/** 游戏：占位 + 积分商店（积分只有三种来源：游戏里的优秀操作、做对题、看资料；每次 0.1～1 分） */
@Composable
fun GamePane(st: Store) {
    var hanoi by rememberSaveable { mutableStateOf(false) }
    if (hanoi) { HanoiGame(st) { hanoi = false }; return }
    var msg by remember { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize().padding(8.dp)) {
        item {
            AppCard(Modifier.clickable { hanoi = true }) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        YiText("ꉌꆈꄤ", 30.sp, Red)
                        Text("汉诺塔（黑心之塔）", fontSize = 14.sp, color = Color.Gray)
                    }
                    Button(onClick = { hanoi = true }) { Text("开始游戏") }
                }
            }
        }
        item {
            AppCard {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("积分", fontSize = 13.sp, color = Color.Gray)
                    Text(st.pointsText(), fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Red)
                    Text("获取积分只有三种方式：游戏里的优秀操作、做对题、看资料；每次 0.1～1 分。", fontSize = 12.sp, color = Color.Gray)
                    Text("积分可以购买、升级角色和道具。", fontSize = 12.sp, color = Color.Gray)
                    if (msg.isNotEmpty()) Text(msg, fontSize = 13.sp, color = Red, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        listOf("角色", "道具").forEach { kind ->
            item { Text(kind, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Red, modifier = Modifier.padding(8.dp)) }
            items(SHOP.filter { it.kind == kind }) { it2 ->
                val lv = st.owned[it2.id] ?: 0
                val cost = it2.base * (lv + 1)
                AppCard {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(it2.name, fontSize = 16.sp)
                            Text(if (lv == 0) "未拥有" else "Lv $lv" + (if (lv >= 5) "（满级）" else ""), fontSize = 12.sp, color = Color.Gray)
                        }
                        if (lv < 5) Button(onClick = {
                            msg = if (st.spend(cost)) { st.setOwned(it2.id, lv + 1); "购买成功" } else "积分不足"
                        }) { Text((if (lv == 0) "购买 " else "升级 ") + "${cost / 10}.${cost % 10}") }
                    }
                }
            }
        }
        item { Text("积分记录", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Red, modifier = Modifier.padding(8.dp)) }
        items(st.pointLog.take(15)) { r ->
            val p = r.split("|")
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp)) {
                Text(p.getOrElse(0) { "" }, fontSize = 12.sp, color = Color.Gray, modifier = Modifier.weight(1f))
                Text(p.getOrElse(1) { "" }, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text(p.getOrElse(2) { "" }, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
