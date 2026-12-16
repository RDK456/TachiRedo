package app.tachiredo.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.net.URLEncoder

internal fun pairLink(token: String) = "tachiredo://pair?t=" + URLEncoder.encode(token, "UTF-8")

/** The bot token as a QR code, for the phone's camera. Drawn only while asked for, saved nowhere. */
@Composable
internal fun PairButton() {
    if (!Telegram.signedIn) return
    var shown by remember { mutableStateOf(false) }
    OutlinedButton({ shown = true }) { Text("Set up the phone with a QR code") }
    if (!shown) return
    val matrix = remember { QRCodeWriter().encode(pairLink(Telegram.token), BarcodeFormat.QR_CODE, 0, 0) }
    AlertDialog(
        onDismissRequest = { shown = false },
        confirmButton = { TextButton({ shown = false }) { Text("Close") } },
        title = { Text("Scan with the phone's camera") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Canvas(Modifier.size(300.dp)) {
                    drawRect(Color.White)
                    val cell = size.width / matrix.width
                    for (x in 0 until matrix.width) for (y in 0 until matrix.height) {
                        if (matrix[x, y]) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
                    }
                }
                Text("This code holds your bot token. Show it only to your own phone.")
            }
        },
    )
}
