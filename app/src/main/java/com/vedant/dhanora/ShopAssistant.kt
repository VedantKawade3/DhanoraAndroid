package com.vedant.dhanora

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import org.json.JSONObject

internal data class AssistantTurn(val question: String, val reply: JSONObject)

@Composable
internal fun AskEntry(mr: Boolean, connected: Boolean, click: () -> Unit) {
    Surface(onClick = click, color = Glass, shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Hairline),
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WebIcon(R.drawable.nav_chat, Amber, 19)
            Text(if (mr) "धनोराला विचारा" else "Ask Dhanora", fontWeight = FontWeight.SemiBold)
            Text(if (!connected) (if (mr) "कनेक्ट करा" else "Connect to ask")
                else (if (mr) "बजेट व बिले" else "Budget & bills"),
                modifier = Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.bodySmall,
                textAlign = androidx.compose.ui.text.style.TextAlign.End)
            Text("›", color = Ink)
        }
    }
}

@Composable
internal fun ShopAssistant(model: BillsModel, failure: String?, dismiss: () -> Unit) {
    val screen = model.screen
    val mr = model.marathi
    var question by remember { mutableStateOf("") }
    var voice by remember { mutableStateOf(if (mr) "mr" else "en") }
    val turns = screen.conversation
    val list = rememberLazyListState()
    val prompts = if (mr) listOf("किती शिल्लक आहे?", "तपासणीची बिले", "₹5,000 खर्च करू शकतो का?")
        else listOf("What’s left?", "Which bills need review?", "Can I afford ₹5,000?")
    LaunchedEffect(turns) {
        if (turns.isNotEmpty()) {
            list.scrollToItem(turns.size)
            question = ""
        }
    }
    Dialog(onDismissRequest = dismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = Mist, shape = RoundedCornerShape(20.dp), modifier = Modifier.imePadding().padding(horizontal = 16.dp).widthIn(max = 510.dp)) {
            Column(Modifier.fillMaxWidth().heightIn(max = 590.dp)) {
                Row(Modifier.fillMaxWidth().background(Leaf).padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(if (mr) "धनोराला विचारा" else "Ask Dhanora", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = dismiss) { Text(if (mr) "बंद करा" else "Close", color = Ink) }
                }
                LazyColumn(Modifier.weight(1f).padding(horizontal = 14.dp), state = list,
                    verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
                    item {
                        Text(if (mr) "या आठवड्याची माहिती · फक्त वाचन" else "This week’s sandbox ledger · Read only",
                            style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    items(turns) { turn ->
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(turn.question, Modifier.align(Alignment.End).background(Color(0xFFFFF0BD), RoundedCornerShape(12.dp)).padding(12.dp))
                            Text(turn.reply.getString("answer"), Modifier.background(Glass, RoundedCornerShape(12.dp)).padding(12.dp))
                            turn.reply.getJSONArray("bills").objects().forEach { bill ->
                                TextButton(enabled = !screen.busy, onClick = { dismiss(); model.show(bill.getString("id")) }) {
                                    Text(bill.getString("label")+" ↗", color = Amber)
                                }
                            }
                        }
                    }
                    item {
                        if (turns.lastOrNull()?.reply?.getJSONArray("context")?.length() ?: 0 > 0) {
                            val why = if (mr) "कारण काय?" else "Why?"
                            TextButton(enabled = !screen.busy, onClick = { model.ask(why) }) { Text(why) }
                        }
                        prompts.forEach { prompt ->
                            TextButton(enabled = !screen.busy, onClick = { model.ask(prompt, voice) }) { Text(prompt, color = Ink) }
                        }
                    }
                }
                Voice(voice, { voice = it }, turns.lastOrNull()?.reply?.optString("answer")) { question = it }
                if (screen.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (failure != null) FailureBanner(failure)
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = question, onValueChange = { question = it.take(500) },
                        modifier = Modifier.weight(1f), maxLines = 3, enabled = !screen.busy,
                        placeholder = { Text(if (mr) "प्रश्न विचारा…" else "Ask a question…") })
                    Button(onClick = { model.ask(question, voice) }, enabled = !screen.busy && question.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = Leaf, contentColor = Ink),
                        contentPadding = PaddingValues(10.dp)) { Text(if (mr) "पाठवा" else "Send") }
                }
            }
        }
    }
}
